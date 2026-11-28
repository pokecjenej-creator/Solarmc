# In-game Solar partner servers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Gold "★ SOLAR PARTNERS" header + partner server rows at the top of the vanilla Multiplayer list on all 10 mod versions.

**Architecture:** Partner rows are vanilla `ServerSelectionList.OnlineServerEntry` objects built around `ServerData` that is never in
`ServerList`. Mixins insert them when the list rebuilds, fix vanilla's row-index-as-saved-index assumption, and guard partner rows
from swap/save/edit/delete. Data comes from the edge function's public `featured` action via `SolarApi`.

**Tech Stack:** Fabric + Stonecutter (1.21.1–26.3, Mojang mappings), Mixin + MixinExtras, Fabric client gametest.

**Spec:** `docs/superpowers/specs/2026-11-28-featured-servers-design.md`

## Global Constraints
- Never add, remove, reorder or edit entries of the player's `ServerList` because of partner rows.
- Only `kind == "server"` featured items; cache 10 minutes; failures show nothing.
- Dev override: `-Drclient.testFeatured=Name|host|description;...` (gametest only).
- Build quirks: no own methods named `render(` outside version blocks that 26.x may rename; drawString only on a variable named `ctx`;
  `GuiGraphics` is rewritten to `GuiGraphicsExtractor` on 26.x; `mc.setScreen(` rewritten on 26.2+.

## Review Focus
1. Moving a saved server up/down (arrows, Shift+arrow) while partner rows exist must move exactly that saved server — gametest swaps and checks `ServerList` order.
2. Partner row selected → Edit/Delete disabled — gametest asserts.
3. Partner rows never appear in `ServerList` (count unchanged after screen open + refresh) — gametest asserts.
4. Featured call fails / returns no servers → list identical to vanilla (offset 0, vanilla swap path untouched).
5. Ping icon arrives for a partner → `updateServerList` must not save servers.dat — cancelled for partner rows.

---

### Task 1: Featured data
**Files:** Modify `solar/Json.java`, `solar/SolarApi.java`; Create `solar/Partners.java`.
**Produces:** `record Json.FeaturedServer(String title, String address, String description)`;
`Json.parseFeaturedServers(String body) -> List<FeaturedServer>` (kind=="server" only);
`SolarApi.featured() -> CompletableFuture<List<FeaturedServer>>`;
`Partners.current() -> List<FeaturedServer>` (cached, never null), `Partners.refresh(Runnable onChange)` (fetch if older than 10 min or
never fetched; testFeatured property short-circuits; onChange run on the client thread when the list changed).

### Task 2: List insertion, header, guards
**Files:** Create `net/minecraft/client/gui/screens/multiplayer/SolarPartnersHeader.java` (in mod src, same runtime package so it can
implement package-private `matches`), `mixin/ServerSelectionListMixin.java`, `mixin/OnlineServerEntryMixin.java`,
`mixin/OnlineServerEntryInvoker.java`, `mixin/JoinMultiplayerScreenMixin.java`, `solar/PartnerRows.java` (interface: `rclient$offset()`,
`rclient$isPartner(Entry)`); register mixins.
- ServerSelectionList: partner entries built once per list from `Partners.current()` via constructor invoker; `<1.21.9` add header +
  rows after `clearEntries()` in `refreshEntries`; `>=1.21.9` prepend in the `replaceEntries` argument. `removed()` closes them.
  On construction call `Partners.refresh(() -> refreshEntries())`.
- OnlineServerEntry: `List.indexOf` (keyPressed/mouseClicked/renderContent) and the `<1.21.9` render index param → index among saved
  rows (`raw - offset`), partner → 0; `ServerList.size()` there → 1 for partners; `swap` HEAD: partner → cancel, offset>0 → do vanilla's
  work with corrected children indices and cancel; `updateServerList` HEAD cancel for partners; `serverData.motd` read in render →
  description for partners when state is not UNREACHABLE/INCOMPATIBLE and description non-empty. Name = `"§6★§r " + title`.
- JoinMultiplayerScreen: `onSelectedChange` TAIL → edit/delete inactive for partner rows.

### Task 3: Gametest + build
**Files:** Create `src/gametest/java/dev/rclient/gametest/FeaturedServersGameTest.java`; Modify gametest `fabric.mod.json`
(entrypoint), `build.gradle.kts` (vmArg testFeatured).
- Test: put 2 saved servers A,B in a fresh `ServerList`, open `JoinMultiplayerScreen`, wait, assert children = header + partners + A,B…;
  screenshot `multiplayer-featured`; select partner → edit/delete inactive; shift-down on A → ServerList order B,A; ServerList size 2.
- Run `gradlew.bat distAll` (all 10 jars) and `:1.21.11:runClientGameTest`.
- Commit.
