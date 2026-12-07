// The server builds its Supabase storage client when the module loads. Cloudflare runs that code when a Worker is
// uploaded, before its secrets exist, and supabase-js throws on a missing key. This wrapper builds the real client on
// first use instead, so `createClient(url, key).storage` at module top level is safe.
import { createClient as realCreateClient } from "@supabase/supabase-js";

// deno-lint-ignore no-explicit-any
type Any = any;

export function createClient(...args: Parameters<typeof realCreateClient>): Any {
  let client: Any;
  const real = () => (client ??= realCreateClient(...args));
  return new Proxy({}, {
    get: (_, part) =>
      new Proxy({}, {
        get: (_, name) => {
          const target = real()[part];
          const value = target[name];
          return typeof value === "function" ? value.bind(target) : value;
        },
      }),
  });
}
