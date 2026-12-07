// Runs one Solar server entry on the VPS: listens on 127.0.0.1:$PORT behind Caddy, answers signed file uploads and
// signed file links itself (shared/file-storage.ts), and passes every other request to the entry's own handler.
// Usage: deno run ... main.ts ../rclient/index.ts
import { handleStorage } from "../shared/file-storage.ts";

const port = Number(Deno.env.get("PORT") ?? "8001");
const serve = Deno.serve.bind(Deno);
type Handler = (req: Request) => Response | Promise<Response>;
const withStorage = (handler: Handler): Handler => async (req) => (await handleStorage(req)) ?? handler(req);

// deno-lint-ignore no-explicit-any
(Deno as any).serve = (a: any, b?: any) =>
  typeof a === "function"
    ? serve({ port, hostname: "127.0.0.1" }, withStorage(a))
    : serve({ ...a, port, hostname: "127.0.0.1" }, withStorage(b));

await import(new URL(Deno.args[0], import.meta.url).href);
