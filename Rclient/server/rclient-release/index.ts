// Release uploads for the public "rclient-updates" bucket, only for callers with the release token
// (its SHA-256 is stored in rclient.release_secrets):
//   { files: [...] }                          -> one-time signed upload URLs
//   { register: { version, notes, platforms } } -> records an uploaded build as a *staged* release;
//                                                an admin releases it from the launcher's Admin page.
import postgres from "npm:postgres@3.4.5";
import { fileStorage } from "../shared/file-storage.ts";

const sql = postgres(Deno.env.get("DATABASE_URL")!, { max: 2 });
const storage = fileStorage();
const BUCKET = "rclient-updates";
// latest.json, the Windows installers (SolarClient-* and old Rclient-* names), the Linux AppImages
// the macOS builds (dmg for people, .app.tar.gz for the updater), the cape textures (capes/<id>.png) and
// the Solar mod hot-fixes (mods/mods.json, signed with the updater key, + mods/rclient-<mc>-<sha256 prefix>.jar)
const ALLOWED = /^(latest\.json|mods\/mods\.json|mods\/rclient-\d+(\.\d+){1,2}-[0-9a-f]{12}\.jar|SolarClient(-\d+\.\d+\.\d+)?-(aarch64|x86_64|universal)\.(dmg|app\.tar\.gz)|(SolarClient|Rclient)-Setup\.exe|(SolarClient|Rclient)-\d+\.\d+\.\d+-setup\.exe|SolarClient(-\d+\.\d+\.\d+)?-x86_64\.AppImage|capes\/[a-z_]{1,20}\.png|news\/update-\d+\.\d+\.\d+\.png)$/;
// versioned files the updater downloads; once their version is released they must not be replaced,
// because the stored signature would no longer match
const UPDATER_FILE = /^(?:SolarClient|Rclient)-(\d+\.\d+\.\d+)-.*(?:setup\.exe|\.AppImage|\.app\.tar\.gz)$/;
// the updater asks for "<os>-<arch>" with os = windows / linux / macos (cargo-packager-updater); darwin-* kept for old scripts
const PLATFORMS = new Set(["windows-x86_64", "linux-x86_64", "macos-aarch64", "macos-x86_64", "darwin-aarch64", "darwin-x86_64"]);
// OFF by default. When "true", a new version that lacks a platform reuses that platform's last public build.
// The reused binary still reports its old version, so the launcher will offer the same update again and again.
const CARRY_OVER = Deno.env.get("CARRY_OVER_PLATFORMS") === "true";

async function sha256(s: string) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(d)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function same(a: string, b: string) {
  if (a.length !== b.length) return false;
  let r = 0;
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

/** Same news post as the rclient function makes when an admin releases to everyone (once per version). */
async function postReleaseNews(version: string) {
  const [r] = await sql`select notes, banner, news_posted from rclient.releases where version = ${version}`;
  if (!r || r.news_posted) return;
  const image = r.banner ? `![Solar Client ${version}](${r.banner})\n\n` : "";
  const notes = String(r.notes ?? "").trim();
  const body = `${image}${notes || "Bug fixes and improvements."}\n\nThe launcher updates itself, or press Restart when it asks.`;
  await sql`insert into rclient.news (title, body, author) values (${`Solar Client ${version} is out`}, ${body}, ${"Solar Client"})`;
  await sql`update rclient.releases set news_posted = true where version = ${version}`;
}

/** The newest older public build of every platform that this upload does not include. */
async function carriedPlatforms(version: string, uploaded: Record<string, unknown>) {
  const carried: Record<string, unknown> = {};
  if (!CARRY_OVER) return carried;
  for (const key of PLATFORMS) {
    if (key in uploaded) continue;
    const [row] = await sql`
      select platforms -> ${key}::text as p from rclient.releases
      where status = 'released' and audience = 'everyone' and platforms ? ${key}::text
        and string_to_array(version, '.')::int[] < string_to_array(${version}, '.')::int[]
      order by string_to_array(version, '.')::int[] desc limit 1`;
    if (row) carried[key] = row.p;
  }
  return carried;
}

async function register(reg: any) {
  const version = String(reg?.version ?? "");
  if (!/^\d+\.\d+\.\d+$/.test(version)) return json({ error: "bad version" }, 400);
  const notes = String(reg?.notes ?? "").slice(0, 2000);
  // update banner (uploaded to news/update-<version>.png), shown in the news post when it goes out to everyone
  const bannerOk = typeof reg?.banner === "string" && reg.banner.endsWith(`/news/update-${version}.png`);
  const banner = bannerOk ? String(reg.banner) : null;
  const platforms: Record<string, any> = {};
  for (const [key, p] of Object.entries(reg?.platforms ?? {})) {
    const v = p as any;
    if (!PLATFORMS.has(key) || typeof v?.url !== "string" || typeof v?.signature !== "string") {
      return json({ error: `bad platform ${key}` }, 400);
    }
    platforms[key] = { url: v.url, signature: v.signature, format: String(v.format ?? "") };
  }
  if (Object.keys(platforms).length === 0) return json({ error: "no platforms" }, 400);
  const [existing] = await sql`select status from rclient.releases where version = ${version}`;
  if (existing?.status === "released") return json({ error: `${version} is already released; use a new version number` }, 409);
  const carried = await carriedPlatforms(version, platforms);
  const all = { ...carried, ...platforms };
  // merge order: carried-over builds < what this version already has < this upload
  const merged = sql`${sql.json(carried as any)}::jsonb || rclient.releases.platforms || ${sql.json(platforms)}::jsonb`;
  // an empty note from the second platform must not wipe the first one's
  const keptNotes = sql`coalesce(nullif(excluded.notes, ''), rclient.releases.notes)`;
  if (reg?.everyone === true) {
    await sql`
      insert into rclient.releases (version, notes, platforms, pub_date, status, audience, released_by, released_at, banner)
      values (${version}, ${notes}, ${sql.json(all)}, now(), 'released', 'everyone', 'release script', now(), ${banner})
      on conflict (version) do update set notes = ${keptNotes}, banner = coalesce(excluded.banner, rclient.releases.banner), platforms = ${merged},
        pub_date = now(), status = 'released', audience = 'everyone', audience_value = null,
        released_by = 'release script', released_at = now()`;
    await postReleaseNews(version);
    return json({ ok: true, version, status: "released" });
  }
  await sql`
    insert into rclient.releases (version, notes, platforms, pub_date, status, banner)
    values (${version}, ${notes}, ${sql.json(all)}, now(), 'staged', ${banner})
    on conflict (version) do update set notes = ${keptNotes}, banner = coalesce(excluded.banner, rclient.releases.banner),
      platforms = ${merged}, pub_date = now()`;
  return json({ ok: true, version, status: "staged" });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  const token = req.headers.get("X-Release-Token") ?? "";
  const rows = await sql`select token_sha256 from rclient.release_secrets`;
  const hash = await sha256(token);
  if (token.length < 32 || !rows.some((r) => same(hash, r.token_sha256))) {
    return json({ error: "forbidden" }, 403);
  }
  let body: any = {};
  try { body = await req.json(); } catch { /* empty */ }
  if (body.register) return register(body.register);

  const names: string[] = Array.isArray(body.files) ? body.files.map(String) : [];
  if (names.length === 0 || names.length > 12 || !names.every((n) => ALLOWED.test(n))) {
    return json({ error: "bad file list" }, 400);
  }
  const urls: Record<string, string> = {};
  for (const name of names) {
    const version = UPDATER_FILE.exec(name)?.[1];
    if (version) {
      const [r] = await sql`select status from rclient.releases where version = ${version}`;
      if (r?.status === "released") return json({ error: `${version} is already released; use a new version number` }, 409);
    }
    const { data, error } = await storage.from(BUCKET).createSignedUploadUrl(name, { upsert: true });
    if (error || !data) return json({ error: `could not sign ${name}: ${error?.message}` }, 500);
    urls[name] = data.signedUrl;
  }
  return json({ urls });
});
