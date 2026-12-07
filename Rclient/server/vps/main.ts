// Runs one Solar server entry (the same code that ran as a Supabase function) on the VPS.
// The entry calls Deno.serve(handler); this makes it listen on 127.0.0.1:$PORT, behind Caddy.
// Usage: deno run -A main.ts ../rclient/index.ts
const port = Number(Deno.env.get("PORT") ?? "8001");
const serve = Deno.serve.bind(Deno);
// deno-lint-ignore no-explicit-any
(Deno as any).serve = (a: any, b?: any) =>
  typeof a === "function"
    ? serve({ port, hostname: "127.0.0.1" }, a)
    : serve({ ...a, port, hostname: "127.0.0.1" }, b);

await import(new URL(Deno.args[0], import.meta.url).href);
