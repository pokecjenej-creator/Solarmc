// Solar+ : pay what you want on Ko-fi, once a month. Only looks and coins, no gameplay advantage.
// 1 Kč = 10 coins. 100 / 300 / 500 Kč unlock tier 1 (blue badge) / 2 (+ Solar+ cape) / 3 (+ Solar+ cosmetics and the
// SOLAR+ tag) for 30 days. Ko-fi posts every payment to the rclient function (?kofi=1); the player's personal code
// (SOLAR-XXXXXX, from the launcher's Solar+ page) in the Ko-fi message links it to their account.

const RATES: Record<string, number> = { CZK: 1, EUR: 25, USD: 23 };
const DAY = 24 * 3600 * 1000;
export const PLUS_DAYS = 30;
export const PLUS_TAG = "SOLAR+";
export const PLUS_TAG_COLOR = "#00E5FF";

/** Amount in crowns, or null for a currency Solar+ doesn't take (or a broken amount). */
export function toCzk(amount: number, currency: string): number | null {
  const rate = RATES[String(currency).toUpperCase()];
  if (!rate || !Number.isFinite(amount) || amount < 0) return null;
  return Math.round(amount * rate * 100) / 100;
}

export function coinsFor(czk: number): number {
  return Math.floor(czk * 10);
}

export function tierFor(czk: number): 0 | 1 | 2 | 3 {
  return czk >= 500 ? 3 : czk >= 300 ? 2 : czk >= 100 ? 1 : 0;
}

export type Plus = { tier: number; until: Date | null };

/** The tier that counts now (0 once the end date passed). */
export function activeTier(tier: number, until: Date | null, now: Date): number {
  return until && until.getTime() > now.getTime() ? tier : 0;
}

/** Solar+ after a payment: 30 more days from the later of now and the old end, the higher tier while still active. */
export function applyPayment(prev: Plus, czk: number, now: Date): Plus {
  const tier = tierFor(czk);
  if (tier === 0) return prev;
  const current = activeTier(prev.tier, prev.until, now);
  const from = current > 0 ? prev.until!.getTime() : now.getTime();
  return { tier: Math.max(current, tier), until: new Date(from + PLUS_DAYS * DAY) };
}

const CODE_RE = /SOLAR-[A-Z0-9]{6}/i;
const CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O or 1/I to mix up

export function findCode(message: unknown): string | null {
  const m = CODE_RE.exec(String(message ?? ""));
  return m ? m[0].toUpperCase() : null;
}

export function newCode(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(6));
  return "SOLAR-" + Array.from(bytes, (b) => CODE_CHARS[b % CODE_CHARS.length]).join("");
}

const STAFF = ["owner", "admin", "staff", "mod", "moderator", "developer", "dev"];
const CREATOR = ["creator", "content creator", "youtuber", "streamer"];
const BETA = ["beta tester", "beta", "tester"];

export type Badge = "staff" | "creator" | "beta" | "plus";

/** The colour of a player's Solar badge: the highest role, then Solar+; null = the plain grey badge. */
export function badgeFor(tags: string[], plusTier: number): Badge | null {
  const t = tags.map((x) => String(x).trim().toLowerCase());
  if (t.some((x) => STAFF.includes(x))) return "staff";
  if (t.some((x) => CREATOR.includes(x))) return "creator";
  if (t.some((x) => BETA.includes(x))) return "beta";
  return plusTier > 0 ? "plus" : null;
}

// ---------------- database (sql = the function's postgres.js client) ----------------
// deno-lint-ignore no-explicit-any
type Sql = any;

/** The player's code for the Ko-fi message (made the first time they open the Solar+ page). */
export async function plusCode(sql: Sql, uuid: string): Promise<string> {
  for (let i = 0; i < 5; i++) {
    const [r] = await sql`select plus_code from rclient.players where uuid = ${uuid}`;
    if (r?.plus_code) return r.plus_code;
    try {
      await sql`update rclient.players set plus_code = ${newCode()} where uuid = ${uuid} and plus_code is null`;
    } catch (e) {
      if (!String(e).includes("plus_code")) throw e; // same code twice: try another
    }
  }
  throw new Error("could not allocate a Solar+ code");
}

/** Gives a counted payment to a player: coins now, tier and days. Runs inside the caller's transaction. */
async function grant(tx: Sql, uuid: string, txn: string, czk: number, now: Date) {
  const [p] = await tx`select plus_tier, plus_until from rclient.players where uuid = ${uuid} for update`;
  const next = applyPayment({ tier: Number(p.plus_tier), until: p.plus_until ? new Date(p.plus_until) : null }, czk, now);
  const coins = coinsFor(czk);
  await tx`update rclient.players set plus_tier = ${next.tier}, plus_until = ${next.until}, coin_bonus = coin_bonus + ${coins}
           where uuid = ${uuid}`;
  if (coins > 0) await tx`insert into rclient.coin_log (uuid, amount, reason) values (${uuid}, ${coins}, ${`solar+ ${txn}`})`;
  await tx`update rclient.kofi_payments set uuid = ${uuid}, coins = ${coins}, tier = ${tierFor(czk)}, assigned_at = ${now}
           where txn = ${txn}`;
}

export type PaymentResult = "duplicate" | "credited" | "unassigned" | "refused";

/** A payment from Ko-fi's webhook: stored once, credited to the player whose code is in the message. */
export async function receivePayment(sql: Sql, p: KofiPayment, now = new Date()): Promise<PaymentResult> {
  const czk = toCzk(p.amount, p.currency);
  const code = findCode(p.message);
  return await sql.begin(async (tx: Sql) => {
    const [stored] = await tx`
      insert into rclient.kofi_payments (txn, amount, currency, czk, code, from_name, kind)
      values (${p.txn}, ${Number.isFinite(p.amount) ? p.amount : 0}, ${p.currency}, ${czk}, ${code}, ${p.fromName}, ${p.type})
      on conflict (txn) do nothing returning txn`;
    if (!stored) return "duplicate";
    if (czk === null) return "refused";
    const [owner] = code ? await tx`select uuid from rclient.players where plus_code = ${code}` : [];
    if (!owner) return "unassigned";
    await grant(tx, owner.uuid, p.txn, czk, now);
    return "credited";
  });
}

/** Admin: give a payment that had no (valid) code to a player, by Minecraft name. */
export async function assignPayment(sql: Sql, txn: string, name: string, now = new Date()) {
  const [player] = await sql`select uuid, name from rclient.players where lower(name) = lower(${String(name).trim()})`;
  if (!player) return { error: "No Solar player with that name." };
  const done = await sql.begin(async (tx: Sql) => {
    const [pay] = await tx`select txn, czk from rclient.kofi_payments where txn = ${txn} and uuid is null and czk is not null for update`;
    if (!pay) return false;
    await grant(tx, player.uuid, txn, Number(pay.czk), now);
    return true;
  });
  return done ? { ok: true, name: player.name } : { error: "That payment is already assigned (or unknown)." };
}

/** Admin: payments waiting for a player (no code in the message, or a code nobody has). */
export async function unassignedPayments(sql: Sql) {
  const rows = await sql`select txn, amount, currency, czk, code, from_name, created_at from rclient.kofi_payments
                         where uuid is null and czk is not null order by created_at desc limit 100`;
  return rows.map((r: Record<string, unknown>) => ({
    txn: r.txn, amount: Number(r.amount), currency: r.currency, czk: Number(r.czk), code: r.code ?? null,
    from: r.from_name ?? "", at: r.created_at,
  }));
}

export async function getSetting(sql: Sql, key: string): Promise<string | null> {
  const [r] = await sql`select value from rclient.settings where key = ${key}`;
  return r ? String(r.value) : null;
}

export async function setSetting(sql: Sql, key: string, value: string, by: string) {
  await sql`insert into rclient.settings (key, value, updated_by) values (${key}, ${value}, ${by})
            on conflict (key) do update set value = excluded.value, updated_by = excluded.updated_by, updated_at = now()`;
}

/** Ko-fi page addresses admins may set: https on ko-fi.com only. */
export function cleanKofiUrl(raw: unknown): string | null {
  const s = String(raw ?? "").trim();
  try {
    const u = new URL(s);
    return u.protocol === "https:" && (u.hostname === "ko-fi.com" || u.hostname === "www.ko-fi.com") && u.pathname.length > 1
      ? u.toString() : null;
  } catch {
    return null;
  }
}

export type KofiPayment = { txn: string; amount: number; currency: string; message: string; fromName: string; type: string };

/** Ko-fi's webhook body (form field "data" with JSON), only when its verification token matches ours. */
export function parseKofi(body: string, token: string): KofiPayment | null {
  if (!token) return null;
  try {
    const raw = new URLSearchParams(body).get("data");
    if (!raw) return null;
    const d = JSON.parse(raw);
    if (!d || d.verification_token !== token) return null;
    const txn = String(d.kofi_transaction_id ?? "").trim();
    if (!txn) return null;
    return {
      txn,
      amount: Number(d.amount),
      currency: String(d.currency ?? "").toUpperCase(),
      message: String(d.message ?? ""),
      fromName: String(d.from_name ?? "").slice(0, 64),
      type: String(d.type ?? ""),
    };
  } catch {
    return null;
  }
}
