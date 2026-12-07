// Stands in for "npm:postgres" (wrangler.toml [alias]). The server makes one `sql` client when it loads and uses it for
// every request, but a Worker can't reuse a database socket across requests. So `sql` here is a stand-in that opens a
// real postgres.js client the first time a request uses it, and worker.ts closes it when the request is done.
import realPostgres from "postgres";
import { AsyncLocalStorage } from "node:async_hooks";

export type RequestDb = { clients: Map<object, ReturnType<typeof realPostgres>> };
export const requestDb = new AsyncLocalStorage<RequestDb>();

export default function postgres(url: string, options: Record<string, unknown> = {}) {
  const key = {};
  const client = () => {
    const store = requestDb.getStore();
    if (!store) throw new Error("database used outside a request");
    let c = store.clients.get(key);
    if (!c) {
      // one connection per request through Supabase's transaction pooler (no prepared statements there)
      c = realPostgres(url, { ...options, max: 1, prepare: false, fetch_types: false, idle_timeout: 5, connect_timeout: 10 });
      store.clients.set(key, c);
    }
    return c;
  };
  return new Proxy(function () {}, {
    apply: (_t, _this, args) => (client() as any)(...args),
    get: (_t, prop) => {
      const c = client() as any;
      const v = c[prop];
      return typeof v === "function" ? v.bind(c) : v;
    },
  }) as unknown as ReturnType<typeof realPostgres>;
}
