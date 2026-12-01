// Shared screenshots (mod: Solar › Screenshots › Share link). The game asks for a one-time upload URL (size and
// quota checked here), PUTs the PNG into the public "screenshots" bucket at <id>.png and copies the public URL.
// Rows stay after a delete (deleted_at) so deleting doesn't give back today's uploads.

export class ScreenshotError extends Error {}

type Sql = any;
type Storage = any;

export const SHOT_BUCKET = "screenshots";
export const SHOT_MAX_BYTES = 8 * 1024 * 1024;
export const SHOT_MAX_PER_DAY = 20;
export const SHOT_MAX_ACTIVE = 200;
const ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
export const SHOT_ID = /^[A-Za-z0-9]{12}$/;

export function shotId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(12));
  return Array.from(bytes, (b) => ID_ALPHABET[b % ID_ALPHABET.length]).join("");
}

/** The size the game says it will upload, or a player-facing error. */
export function checkShotSize(raw: unknown): number {
  const size = Number(raw);
  if (!Number.isFinite(size) || size <= 0 || !Number.isInteger(size)) throw new ScreenshotError("That screenshot is empty.");
  if (size > SHOT_MAX_BYTES) throw new ScreenshotError("Screenshots over 8 MB can't be shared.");
  return size;
}

export async function screenshotUpload(sql: Sql, storage: Storage, uuid: string, body: any) {
  const size = checkShotSize(body?.size);
  const [{ today, active }] = await sql`
    select count(*) filter (where created_at > now() - interval '1 day')::int as today,
           count(*) filter (where deleted_at is null)::int as active
    from rclient.screenshots where uuid = ${uuid}`;
  if (today >= SHOT_MAX_PER_DAY) {
    throw new ScreenshotError(`You can share up to ${SHOT_MAX_PER_DAY} screenshots a day. Try again tomorrow.`);
  }
  if (active >= SHOT_MAX_ACTIVE) {
    throw new ScreenshotError(`You have ${SHOT_MAX_ACTIVE} shared screenshots. Delete an old one first.`);
  }
  const id = shotId();
  const path = `${id}.png`;
  const { data, error } = await storage.from(SHOT_BUCKET).createSignedUploadUrl(path);
  if (error || !data) throw new Error(`screenshot upload url: ${error?.message}`);
  await sql`insert into rclient.screenshots (id, uuid, path, size) values (${id}, ${uuid}, ${path}, ${size})`;
  const url = storage.from(SHOT_BUCKET).getPublicUrl(path).data.publicUrl;
  return { id, uploadUrl: data.signedUrl, url };
}

export async function screenshotDelete(sql: Sql, storage: Storage, uuid: string, rawId: unknown) {
  const id = String(rawId ?? "");
  if (!SHOT_ID.test(id)) throw new ScreenshotError("That screenshot isn't shared any more.");
  const [row] = await sql`select path from rclient.screenshots where id = ${id} and uuid = ${uuid} and deleted_at is null`;
  if (!row) throw new ScreenshotError("That screenshot isn't shared any more.");
  await storage.from(SHOT_BUCKET).remove([row.path]);
  await sql`update rclient.screenshots set deleted_at = now() where id = ${id}`;
  return { ok: true };
}
