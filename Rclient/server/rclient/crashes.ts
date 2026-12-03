// Opt-in crash reports. The mod only sends one after the player says yes (or ticked "always send"), and removes
// the player's name and home folder before sending. Public action (works signed out too), rate-limited per
// player, or per IP when signed out; only a SHA-256 of that key is stored. Reports are deleted after 90 days.

export class CrashError extends Error {}

type Sql = any;

export const CRASH_MAX_BODY = 256 * 1024;
export const CRASH_MAX_MODS = 32 * 1024;
export const CRASH_PER_DAY = 5;
export const CRASH_GLOBAL_PER_HOUR = 300;
export const CRASH_KEEP_DAYS = 90;

/** A short version string, or "unknown". */
export function cleanVersion(v: unknown): string {
  const s = String(v ?? "").trim();
  return /^[A-Za-z0-9.+_-]{1,40}$/.test(s) ? s : "unknown";
}

/** One line for the admin list: the report's Description plus the first exception line. */
export function crashSummary(body: string): string {
  const lines = body.split(/\r?\n/).map((l) => l.trim());
  const desc = lines.find((l) => l.startsWith("Description:"))?.slice("Description:".length).trim() ?? "";
  const ex = lines.find((l) => /^[\w.$]+(Exception|Error|Throwable)\b/.test(l)) ?? "";
  let s = [desc, ex].filter(Boolean).join(" — ");
  if (!s) s = lines.find((l) => l && !l.startsWith("----") && !l.startsWith("//")) ?? "Crash";
  return s.length > 200 ? s.slice(0, 199) + "…" : s;
}

/** Validates what the game sent; throws a player-facing error. */
export function checkCrash(body: any) {
  const text = typeof body?.body === "string" ? body.body : "";
  if (!text.trim()) throw new CrashError("The crash report is empty.");
  if (new TextEncoder().encode(text).length > CRASH_MAX_BODY + 1024) throw new CrashError("The crash report is too big.");
  if (!text.includes("Crash Report")) throw new CrashError("That isn't a Minecraft crash report.");
  const mods = typeof body?.mods === "string" ? body.mods.slice(0, CRASH_MAX_MODS) : "";
  return {
    body: text,
    mods,
    version: cleanVersion(body?.version),
    mcVersion: cleanVersion(body?.mc_version),
    summary: crashSummary(text),
  };
}

async function sha(s: string) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(d)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** The caller's IP from the proxy headers (only hashed, never stored). */
export function clientIp(headers: Headers): string {
  const fwd = headers.get("x-forwarded-for")?.split(",")[0]?.trim();
  return fwd || headers.get("cf-connecting-ip") || headers.get("x-real-ip") || "unknown";
}

async function prune(sql: Sql) {
  await sql`delete from rclient.crash_reports where created_at < now() - make_interval(days => ${CRASH_KEEP_DAYS})`;
}

/** uuid when signed in, else null (then the IP is the rate-limit key). */
export async function crashReport(sql: Sql, uuid: string | null, ip: string, body: any) {
  const c = checkCrash(body);
  const reporter = await sha(uuid ? `uuid:${uuid}` : `ip:${ip}`);
  await prune(sql);
  const [{ mine, total }] = await sql`
    select count(*) filter (where reporter = ${reporter} and created_at > now() - interval '1 day')::int as mine,
           count(*) filter (where created_at > now() - interval '1 hour')::int as total
    from rclient.crash_reports where created_at > now() - interval '1 day'`;
  if (mine >= CRASH_PER_DAY) throw new CrashError("Thanks! We already got your crash reports for today.");
  if (total >= CRASH_GLOBAL_PER_HOUR) throw new CrashError("Too many crash reports right now. Try again later.");
  await sql`insert into rclient.crash_reports (reporter, version, mc_version, summary, mods, body)
    values (${reporter}, ${c.version}, ${c.mcVersion}, ${c.summary}, ${c.mods}, ${c.body})`;
  return { ok: true };
}

/** Admin: the latest 50 reports without their text (open one with adminCrash). */
export async function adminCrashes(sql: Sql) {
  await prune(sql);
  const rows = await sql`select id, created_at, version, mc_version, summary, length(body)::int as size
    from rclient.crash_reports order by created_at desc limit 50`;
  return { crashes: rows.map((r: any) => ({ ...r, id: Number(r.id) })) };
}

/** Admin: one full report. */
export async function adminCrash(sql: Sql, rawId: unknown) {
  const id = Number(rawId);
  if (!Number.isSafeInteger(id) || id <= 0) throw new CrashError("Unknown crash report.");
  const [r] = await sql`select id, created_at, version, mc_version, summary, mods, body from rclient.crash_reports where id = ${id}`;
  if (!r) throw new CrashError("Unknown crash report.");
  return { ...r, id: Number(r.id) };
}
