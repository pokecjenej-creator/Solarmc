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
