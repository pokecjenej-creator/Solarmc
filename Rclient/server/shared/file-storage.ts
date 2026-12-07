// File storage on the Solar VPS, in place of Supabase Storage. Same calls the server already made
// (storage.from(bucket).upload / copy / remove / createSignedUploadUrl / createSignedUrl / getPublicUrl) and the same
// URL paths, so the launcher, mod and release scripts keep PUTting to an upload URL and downloading public files:
//   public file:   GET <PUBLIC_URL>/storage/v1/object/public/<bucket>/<path>   (Caddy serves these straight from disk)
//   signed upload: PUT <SIGN_URL>/storage/v1/object/upload/sign/<bucket>/<path>?exp=..&token=..   (handleStorage)
//   signed read:   GET <SIGN_URL>/storage/v1/object/sign/<bucket>/<path>?exp=..&token=..          (handleStorage)
// Files live in <FILES_DIR>/<bucket>/<path>. Tokens are an HMAC of (kind, bucket, path, expiry) with STORAGE_SECRET,
// shared by both servers, so either server can sign and either can accept.

const UPLOAD_TTL_SECONDS = 2 * 60 * 60;
const BUCKETS = new Set(["rclient-updates", "screenshots", "clips"]);
const MAX_UPLOAD_BYTES = 300 * 1024 * 1024;

type Result<T> = { data: T | null; error: { message: string } | null };

export interface StorageConfig {
  root: string; // FILES_DIR
  publicUrl: string; // where public files are served, e.g. https://api.solarmc.fun
  signUrl: string; // this server's address, for upload and signed read URLs
  secret: string; // STORAGE_SECRET
  now?: () => number; // seconds; tests
}

export function configFromEnv(): StorageConfig {
  const env = (k: string) => Deno.env.get(k) ?? "";
  const strip = (u: string) => u.replace(/\/+$/, "");
  return {
    root: env("FILES_DIR") || "/srv/solar/storage",
    publicUrl: strip(env("FILES_PUBLIC_URL") || "https://api.solarmc.fun"),
    signUrl: strip(env("FILES_SIGN_URL") || env("FILES_PUBLIC_URL") || "https://api.solarmc.fun"),
    secret: env("STORAGE_SECRET"),
  };
}

/** A bucket and an object path, or null when either is not allowed (unknown bucket, "..", absolute, odd chars). */
export function safePath(bucket: string, path: string): string | null {
  if (!BUCKETS.has(bucket)) return null;
  if (!/^[A-Za-z0-9._()\- /]{1,200}$/.test(path)) return null;
  const parts = path.split("/");
  if (parts.some((p) => p === "" || p === "." || p === "..")) return null;
  return `${bucket}/${path}`;
}

async function hmac(secret: string, text: string): Promise<string> {
  if (!secret) throw new Error("STORAGE_SECRET is not set");
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(text)));
  return btoa(String.fromCharCode(...sig)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function encodePath(p: string) {
  return p.split("/").map(encodeURIComponent).join("/");
}

export async function signUrl(cfg: StorageConfig, kind: "upload" | "read", bucket: string, path: string, ttl: number) {
  const exp = Math.floor((cfg.now?.() ?? Date.now() / 1000) + ttl);
  const token = await hmac(cfg.secret, `${kind}\n${bucket}\n${path}\n${exp}`);
  const route = kind === "upload" ? "upload/sign" : "sign";
  return { url: `${cfg.signUrl}/storage/v1/object/${route}/${bucket}/${encodePath(path)}?exp=${exp}&token=${token}`, token };
}

export async function verify(cfg: StorageConfig, kind: "upload" | "read", bucket: string, path: string, exp: string, token: string) {
  const e = Number(exp);
  if (!Number.isFinite(e) || e < (cfg.now?.() ?? Date.now() / 1000)) return false;
  const want = await hmac(cfg.secret, `${kind}\n${bucket}\n${path}\n${exp}`);
  if (want.length !== token.length) return false;
  let diff = 0;
  for (let i = 0; i < want.length; i++) diff |= want.charCodeAt(i) ^ token.charCodeAt(i);
  return diff === 0;
}

async function writeAtomic(file: string, data: Uint8Array | ReadableStream<Uint8Array>) {
  const dir = file.slice(0, file.lastIndexOf("/"));
  await Deno.mkdir(dir, { recursive: true });
  const tmp = `${file}.part-${crypto.randomUUID()}`;
  try {
    if (data instanceof Uint8Array) {
      await Deno.writeFile(tmp, data);
    } else {
      const f = await Deno.open(tmp, { write: true, create: true, truncate: true });
      let total = 0;
      const limit = new TransformStream<Uint8Array, Uint8Array>({
        transform(chunk, ctl) {
          total += chunk.byteLength;
          if (total > MAX_UPLOAD_BYTES) throw new Error("upload too large");
          ctl.enqueue(chunk);
        },
      });
      await data.pipeThrough(limit).pipeTo(f.writable);
    }
    await Deno.rename(tmp, file);
  } catch (e) {
    await Deno.remove(tmp).catch(() => {});
    throw e;
  }
}

const fail = <T>(e: unknown): Result<T> => ({ data: null, error: { message: e instanceof Error ? e.message : String(e) } });

export function fileStorage(cfg: StorageConfig = configFromEnv()) {
  return {
    from(bucket: string) {
      const file = (path: string) => {
        const rel = safePath(bucket, path);
        if (!rel) throw new Error(`bad path ${bucket}/${path}`);
        return `${cfg.root}/${rel}`;
      };
      return {
        async upload(path: string, body: Blob | Uint8Array | string, _opts?: unknown): Promise<Result<{ path: string }>> {
          try {
            const bytes = body instanceof Uint8Array ? body
              : typeof body === "string" ? new TextEncoder().encode(body)
              : new Uint8Array(await body.arrayBuffer());
            await writeAtomic(file(path), bytes);
            return { data: { path }, error: null };
          } catch (e) { return fail(e); }
        },
        async copy(from: string, to: string): Promise<Result<{ path: string }>> {
          try {
            const target = file(to);
            await Deno.mkdir(target.slice(0, target.lastIndexOf("/")), { recursive: true });
            const tmp = `${target}.part-${crypto.randomUUID()}`;
            await Deno.copyFile(file(from), tmp);
            await Deno.rename(tmp, target);
            return { data: { path: to }, error: null };
          } catch (e) { return fail(e); }
        },
        async remove(paths: string[]): Promise<Result<{ name: string }[]>> {
          try {
            for (const p of paths) await Deno.remove(file(p)).catch((e) => { if (!(e instanceof Deno.errors.NotFound)) throw e; });
            return { data: paths.map((name) => ({ name })), error: null };
          } catch (e) { return fail(e); }
        },
        async createSignedUploadUrl(path: string, _opts?: unknown): Promise<Result<{ signedUrl: string; token: string; path: string }>> {
          try {
            file(path);
            const s = await signUrl(cfg, "upload", bucket, path, UPLOAD_TTL_SECONDS);
            return { data: { signedUrl: s.url, token: s.token, path }, error: null };
          } catch (e) { return fail(e); }
        },
        async createSignedUrl(path: string, seconds: number): Promise<Result<{ signedUrl: string }>> {
          try {
            file(path);
            return { data: { signedUrl: (await signUrl(cfg, "read", bucket, path, seconds)).url }, error: null };
          } catch (e) { return fail(e); }
        },
        getPublicUrl(path: string) {
          return { data: { publicUrl: `${cfg.publicUrl}/storage/v1/object/public/${bucket}/${encodePath(path)}` } };
        },
      };
    },
  };
}

const CONTENT_TYPES: Record<string, string> = {
  png: "image/png", jpg: "image/jpeg", jpeg: "image/jpeg", gif: "image/gif", webp: "image/webp", mp4: "video/mp4",
  json: "application/json", exe: "application/vnd.microsoft.portable-executable", jar: "application/java-archive",
};

/** Answers signed uploads and signed reads; null for every other request (the server's own handler takes it). */
export async function handleStorage(req: Request, cfg: StorageConfig = configFromEnv()): Promise<Response | null> {
  const url = new URL(req.url);
  const m = url.pathname.match(/^\/storage\/v1\/object\/(upload\/sign|sign)\/([^/]+)\/(.+)$/);
  if (!m) return null;
  const kind = m[1] === "sign" ? "read" : "upload";
  const bucket = m[2];
  let path: string;
  try { path = decodeURIComponent(m[3]); } catch { return new Response("bad path", { status: 400 }); }
  const rel = safePath(bucket, path);
  const exp = url.searchParams.get("exp") ?? "";
  const token = url.searchParams.get("token") ?? "";
  if (!rel || !(await verify(cfg, kind, bucket, path, exp, token))) {
    return Response.json({ error: "invalid or expired link" }, { status: 403 });
  }
  const file = `${cfg.root}/${rel}`;
  if (kind === "upload") {
    if (req.method !== "PUT" && req.method !== "POST") return new Response("method not allowed", { status: 405 });
    const length = Number(req.headers.get("content-length") ?? "0");
    if (length > MAX_UPLOAD_BYTES) return new Response("too large", { status: 413 });
    if (!req.body) return new Response("empty body", { status: 400 });
    try {
      await writeAtomic(file, req.body);
    } catch (e) {
      return Response.json({ error: e instanceof Error ? e.message : "upload failed" }, { status: 500 });
    }
    return Response.json({ Key: rel });
  }
  if (req.method !== "GET" && req.method !== "HEAD") return new Response("method not allowed", { status: 405 });
  try {
    const f = await Deno.open(file, { read: true });
    const size = (await f.stat()).size;
    const ext = path.slice(path.lastIndexOf(".") + 1).toLowerCase();
    const headers = { "Content-Type": CONTENT_TYPES[ext] ?? "application/octet-stream", "Content-Length": String(size), "Cache-Control": "private, max-age=3600" };
    if (req.method === "HEAD") { f.close(); return new Response(null, { headers }); }
    return new Response(f.readable, { headers });
  } catch {
    return Response.json({ error: "not found" }, { status: 404 });
  }
}
