import { assert, assertEquals } from "jsr:@std/assert@1";
import { fileStorage, handleStorage, safePath, type StorageConfig, verify } from "./file-storage.ts";

const config = async (now?: () => number): Promise<StorageConfig> => ({
  root: await Deno.makeTempDir(),
  publicUrl: "https://api.solarmc.fun",
  signUrl: "https://release.solarmc.fun",
  secret: "test-secret",
  now,
});

Deno.test("paths outside a known bucket or with .. are refused", () => {
  assertEquals(safePath("rclient-updates", "capes/gold.png"), "rclient-updates/capes/gold.png");
  assertEquals(safePath("clips", "abc/x.mp4"), "clips/abc/x.mp4");
  assertEquals(safePath("rclient-updates", "../etc/passwd"), null);
  assertEquals(safePath("rclient-updates", "a/../../b"), null);
  assertEquals(safePath("rclient-updates", "/abs"), null);
  assertEquals(safePath("secret", "x.png"), null);
  assertEquals(safePath("rclient-updates", "a\\b"), null);
});

Deno.test("a signed upload URL takes a PUT and the file lands in the bucket", async () => {
  const cfg = await config();
  const s = fileStorage(cfg).from("rclient-updates");
  const { data } = await s.createSignedUploadUrl("capes/gold.png");
  assert(data!.signedUrl.startsWith("https://release.solarmc.fun/storage/v1/object/upload/sign/rclient-updates/capes/gold.png?"));
  const res = await handleStorage(new Request(data!.signedUrl, { method: "PUT", body: "PNGDATA" }), cfg);
  assertEquals(res!.status, 200);
  assertEquals(await Deno.readTextFile(`${cfg.root}/rclient-updates/capes/gold.png`), "PNGDATA");
});

Deno.test("an upload URL for one file can't write another", async () => {
  const cfg = await config();
  const { data } = await fileStorage(cfg).from("rclient-updates").createSignedUploadUrl("capes/gold.png");
  const other = data!.signedUrl.replace("capes/gold.png", "latest.json");
  const res = await handleStorage(new Request(other, { method: "PUT", body: "x" }), cfg);
  assertEquals(res!.status, 403);
});

Deno.test("signed links stop working after they expire", async () => {
  let t = 1_000;
  const cfg = await config(() => t);
  const { data } = await fileStorage(cfg).from("clips").createSignedUrl("u/c.mp4", 60);
  const u = new URL(data!.signedUrl);
  const exp = u.searchParams.get("exp")!, token = u.searchParams.get("token")!;
  assert(await verify(cfg, "read", "clips", "u/c.mp4", exp, token));
  t = 1_061;
  assert(!(await verify(cfg, "read", "clips", "u/c.mp4", exp, token)));
  // an upload token is not a read token
  t = 1_000;
  assert(!(await verify(cfg, "upload", "clips", "u/c.mp4", exp, token)));
});

Deno.test("a signed read link streams the file; other requests are not storage's", async () => {
  const cfg = await config();
  const s = fileStorage(cfg).from("clips");
  await s.upload("u/c.mp4", new Blob(["VIDEO"]));
  const { data } = await s.createSignedUrl("u/c.mp4", 3600);
  const res = await handleStorage(new Request(data!.signedUrl), cfg);
  assertEquals(res!.status, 200);
  assertEquals(res!.headers.get("content-type"), "video/mp4");
  assertEquals(await res!.text(), "VIDEO");
  assertEquals(await handleStorage(new Request("https://api.solarmc.fun/"), cfg), null);
});

Deno.test("copy, remove and public URLs", async () => {
  const cfg = await config();
  const s = fileStorage(cfg).from("rclient-updates");
  await s.upload("SolarClient-1.0.41-setup.exe", new Uint8Array([1, 2, 3]));
  assertEquals((await s.copy("SolarClient-1.0.41-setup.exe", "SolarClient-Setup.exe")).error, null);
  assertEquals(await Deno.readFile(`${cfg.root}/rclient-updates/SolarClient-Setup.exe`), new Uint8Array([1, 2, 3]));
  assertEquals((await s.remove(["SolarClient-Setup.exe", "missing.exe"])).error, null);
  assertEquals(s.getPublicUrl("capes/gold.png").data.publicUrl, "https://api.solarmc.fun/storage/v1/object/public/rclient-updates/capes/gold.png");
});
