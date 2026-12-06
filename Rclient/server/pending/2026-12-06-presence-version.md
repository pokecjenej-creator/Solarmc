# Pending (not deployed): game version in friend presence

For the launcher's **Join friend** (1.0.35). The launcher starts the Solar Client instance that matches the friend's
Minecraft version, but presence (`friends_sync` → `state().friends`) has no version today. Without it the launcher
uses the player's own Home pick (the server then decides whether it lets that version in). The launcher already reads
an optional `version` field on each friend, so nothing else has to change in the launcher once this goes live.

Nothing here is applied. Order: 1. migration, 2. edge function, 3. mod. Each step is safe on its own: the server
ignores a missing `version`, and old launchers ignore the new field.

## 1. Migration (`server/migrations/2026-12-06-1-presence-version.sql`)

```sql
-- 1.0.35: the Minecraft version a player is on (from friends_sync), so the launcher's Join friend starts that version.
alter table rclient.players add column if not exists presence_version text;
```

## 2. `server/rclient/friends.ts`

In `sync()`, store the version the mod sends (only short version strings such as `1.8.9`, `1.21.11`, `26.2`):

```ts
const version = /^[0-9][0-9a-z.\-]{0,23}$/i.test(String(body.version ?? "")) ? String(body.version) : null;
await sql`update rclient.players set presence_at = now(), presence_where = ${where}, presence_server = ${server},
  presence_version = ${version}
  where uuid = ${me}`;
```

In `state()`, select `p.presence_version` with the friends and return it next to `server`, under the same rule
(only while online on a public multiplayer server):

```ts
version: f.online && f.presence_where === "multiplayer" ? f.presence_version : null,
```

## 3. Mod (`Rclient/mod`, `dev/rclient/solar/Friends.java`, the `friends_sync` call)

```java
extra.addProperty("version", SharedConstants.getCurrentVersion().getName()); // per-version source sets differ
```

(The 1.8.9 / Ornithe mod sends its own fixed version string.)
