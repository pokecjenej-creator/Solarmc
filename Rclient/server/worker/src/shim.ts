// The server source (../../rclient) is written for Supabase's Deno runtime: it reads settings with Deno.env.get and
// starts with Deno.serve(handler). This gives it both on Cloudflare: env comes from the Worker's vars and secrets,
// and Deno.serve only remembers the handler for worker.ts to call.
import { env } from "cloudflare:workers";

type Handler = (req: Request) => Response | Promise<Response>;
let handler: Handler | null = null;

(globalThis as any).Deno = {
  env: { get: (key: string) => { const v = (env as Record<string, unknown>)[key]; return typeof v === "string" ? v : undefined; } },
  serve: (h: Handler) => { handler = h; },
};

export function serverHandler(): Handler {
  if (!handler) throw new Error("the server did not call Deno.serve");
  return handler;
}
