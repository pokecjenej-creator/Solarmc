# In-game Solar partner servers (Featured rows) — design

## Why
Partner servers are part of the partner program: Solar sends players to them. The launcher already shows them on
Home; players who never look at Home, or who open Multiplayer after launch, should see them too, in the place they
pick a server.

## What the player sees
At the top of the vanilla Multiplayer screen (also reached from the Solar title screen's Multiplayer button):

```
  ★ SOLAR PARTNERS                                   (gold header row)
  [favicon] ★ PartnerMC                    42/500 ▮▮▮
            Survival with weekly events               (admin description; live MOTD if empty)
  ─────────────────────────────────────────────────
  [favicon] My saved server                 3/20 ▮▮▮   (player's own list, unchanged)
  Scanning for games on your local network
```

- Partner rows are real vanilla server rows: server favicon, live player count + tooltip, ping bars, version
  warnings, join arrow on hover, double-click / Enter / "Join Server" connects.
- The header and rows only appear when the server returns at least one partner of kind `server`.

## Data
- `SolarApi.featured()` calls the public edge-function action `featured` (same list the launcher shows, managed
  in the launcher admin page). Only `kind == "server"` items are used: title, value (address), description.
- Fetched asynchronously when the Multiplayer screen opens; cached in memory for 10 minutes. A failed or slow
  call shows no partner rows and no error. No backend change.
- Dev/test only: `-Drclient.testFeatured=Name|host|description;...` replaces the server reply.

## Never touching the player's saved list
- Partner rows are `ServerData` objects that are never added to `ServerList`; nothing writes them to servers.dat.
- Vanilla uses `children().indexOf(row)` as the saved-list index for move up/down. Rows inserted above the saved
  servers would shift that index and reorder the wrong servers. Fix: inside `OnlineServerEntry`, that index is
  mapped to the row's position among the saved servers only.
- For partner rows: no move arrows, `swap` and `updateServerList` (which saves the list) are cancelled, and
  Edit / Delete are disabled when one is selected.

## How (builder notes)
- Mixins on `ServerSelectionList` (prepend header + partner rows when entries are rebuilt, keep the partner rows
  for the list's lifetime, close them in `removed`), `ServerSelectionList$OnlineServerEntry` (index fix, partner
  guards, gold name + description line), `JoinMultiplayerScreen` (start the fetch, disable Edit/Delete).
- Partner rows are vanilla `OnlineServerEntry` instances (constructor invoker), so ping, icon and join come from
  vanilla on every version.
- The header row is a small `ServerSelectionList.Entry` subclass. From 1.21.9 its abstract `matches` is
  package-private, so the class lives in package `net.minecraft.client.gui.screens.multiplayer` (same class
  loader at runtime under Fabric).
- Version differences (render vs renderContent vs extractContent, input event types) via Stonecutter.

## Approaches considered
- **Featured rows in the vanilla list (picked by the user):** most visible, feels native; needs the index fix.
- Separate Solar tab with partner cards: zero risk to the saved list and reuses the Solar UI kit, but players
  must click to find it.

## Non-goals
- Partner modpacks in game (launcher only). Click tracking / analytics. Any change to the admin page or backend.

## Done
- `gradlew.bat distAll` builds all 10 versions.
- 1.21.11 client game test screenshots the Multiplayer screen with test partner rows.
