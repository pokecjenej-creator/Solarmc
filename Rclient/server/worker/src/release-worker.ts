// Cloudflare Worker entry: loads the release uploads server (../../rclient-release/index.ts, the same code Supabase ran) and
// answers each request with it. Each request gets its own database connection (pg-per-request.ts), closed afterwards.
import { serverHandler } from "./shim.ts";
import "../../rclient-release/index.ts";
import { requestDb, type RequestDb } from "./pg-per-request.ts";

export default {
  async fetch(req: Request, _env: unknown, ctx: ExecutionContext): Promise<Response> {
    const store: RequestDb = { clients: new Map() };
    return requestDb.run(store, async () => {
      try {
        return await serverHandler()(req);
      } finally {
        ctx.waitUntil(Promise.all([...store.clients.values()].map((c) => c.end({ timeout: 2 }).catch(() => {}))));
      }
    });
  },
};
