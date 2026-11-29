# Friends and Parties Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Solar players can add friends by Minecraft name, see where they play, join them, and form parties that follow the leader.

**Architecture:** New authenticated actions in the `rclient` edge function plus a SQL migration. The mod polls `friends_sync` (20 s, or 5 s while the screen is open), which returns one state object. A plain-Java parser and diff (unit-tested) feed a `Friends` client controller, a `FriendsScreen` and toasts.

**Tech Stack:** Deno + postgres.js (edge function), Postgres, Java 21 / Fabric / Stonecutter (10 versions), Gson, JUnit 5, Fabric client game test.

**Spec:** `docs/superpowers/specs/2026-11-28-friends-parties-design.md`

## Global Constraints

- 26.x string replacements: no own methods named `render(`; `setScreen` only as `mc.setScreen(` on a local `Minecraft mc`; `drawString` only on `ctx`.
- Online means the last sync was less than 60 s ago. Limits: 200 friends, 50 pending outgoing, 8 party members, invites expire after 10 min.
- Private addresses (localhost, 127/8, 10/8, 172.16/12, 192.168/16, 169.254/16, `*.local`, `*.lan`, IPv6 ::1/fe80::/fc00::/7) never leave the game. Hidden means no address is sent.
- Don't deploy. Server changes go in `Rclient/server/`.

## Review Focus

- A friend renamed on Mojang: friend_add looks names up case-insensitively in `rclient.players.name`, which `ensurePlayer` keeps current. Test: server SQL uses `lower(name) = lower(${name})`.
- Adding yourself, or adding someone who's already a friend: a clear UserError, not a duplicate row.
- Address with a port, upper case or a trailing dot ("MC.Hypixel.NET.:25565"): normalised to "mc.hypixel.net". Test in `PresenceTest`.
- Leader leaves the party: leadership passes and the party isn't orphaned. Server code path in `party_leave`.
- Malformed or partial server JSON (missing `party`, null fields): the parser returns empty lists, not an NPE. Test `parsesMinimalState`.

---

### Task 1: Server migration and edge-function actions

**Files:**
- Create: `Rclient/server/migrations/2026-11-28-friends-parties.sql`
- Create: `Rclient/server/rclient/friends.ts` (all friends/party logic; `export async function friendsAction(sql, uuid, action, body)`)
- Modify: `Rclient/server/rclient/index.ts` (route `friend_*`, `friends_*` and `party_*` to `friendsAction`)

Tables and actions exactly as in the spec. Every action returns `state(uuid)`. `friends_sync` validates `where` ∈ {menu, singleplayer, multiplayer, realms, private, hidden} and the server against `^[a-z0-9.:-]{1,255}$`, re-classifies private addresses, and updates the leader's party `server`/`server_at` only when the public server changes.

- [ ] Write the migration and `friends.ts`, and wire up `index.ts`.
- [ ] Type-check with `deno check Rclient/server/rclient/index.ts` if deno is installed; otherwise review by reading.
- [ ] Commit `feat(server): friends and party actions`.

### Task 2: Plain-Java state, presence and diff (TDD)

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/FriendsJson.java`: records `State(Me me, List<Friend> friends, List<Request> incoming, List<Request> outgoing, Party party, List<Invite> invites)`, `Me(uuid,name,hideServer)`, `Friend(uuid,name,online,where,server,lastSeen)` with `canJoin()` and `status(long nowMillis)`, `Request(uuid,name,at)`, `Party(id,leader,server,serverAt,List<Member> members,List<Request> invited)`, `Member(uuid,name,online)`, `Invite(party,from,fromName,at)`; `static State parse(String body)`; `static State EMPTY`.
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/Presence.java`: `record Report(String where, String server)`; `static Report classify(boolean singleplayer, boolean realms, String address, boolean hide)`; `static String normalize(String address)`; `static boolean isPrivate(String host)`.
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/FriendsDiff.java`: `record Notice(String title, String text, boolean followPrompt)`; `static List<Notice> diff(State before, State after, String myUuid, String currentServer)`. `before == null` gives one summary notice, and only when there are pending requests or invites.
- Test: `Rclient/mod/src/test/java/dev/rclient/solar/FriendsJsonTest.java`, `PresenceTest.java`, `FriendsDiffTest.java`

Tests:
- `parsesFullState`, `parsesMinimalState` ("{}" gives empty lists and a null party), `friendStatusText` ("on mc.hypixel.net", "in singleplayer", "in the menus", "on a private server", "on Realms", "offline").
- `normalizesAddress`: "MC.Hypixel.NET.:25565" gives "mc.hypixel.net", and "play.x.net:25566" stays as is. `privateRanges`: 192.168.1.4, 10.0.0.1, 172.20.1.1, localhost, foo.local, [::1] are private; 172.32.0.1 and 8.8.8.8 aren't. `hiddenSendsNoAddress`. `realmsAndSingleplayer`.
- `newIncomingRequestToasts`, `acceptedRequestToasts` (outgoing becomes a friend), `newInviteToasts`, `leaderMovedPromptsFollow` (a member gets `followPrompt=true`; the leader and a member already on that server get nothing), `firstSyncSummary` ("2 friend requests · 1 party invite").

- [ ] Write the tests and see them fail (`gradlew.bat :1.21.11:test --tests "dev.rclient.solar.*"`).
- [ ] Implement them and see them pass.
- [ ] Commit `feat(mod): friends state, presence and notices`.

### Task 3: Client controller, API, screen, toasts, entry points

**Files:**
- Modify: `SolarApi.java`: `public static CompletableFuture<FriendsJson.State> friends(String action, String mcToken, JsonObject extra)`.
- Create: `solar/Friends.java`: `tick(Minecraft mc)` polls (20 s; 5 s while `FriendsScreen` is open; one call in flight); `state()`, `error()`, `act(String action, JsonObject extra)` (runs an action, then replaces the state); `join(Screen parent, String address)` (confirms first when in a world, disconnects with version branches `<1.21.6`: `mc.level.disconnect(); mc.disconnect(new TitleScreen(), false)`, `>=1.21.6`: `mc.disconnectWithProgressScreen()`, then `ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(a), new ServerData(a, a, ServerData.Type.OTHER), false, null)`); `toast(Notice)` (version branches for the toast manager); `testState(State)` for the game test (stops polling).
- Create: `gui/solar/FriendsScreen.java` with the Friends / Requests / Party tabs, as in the spec.
- Modify: `Icon.java` + `textures/gui_icons.png` (append FRIENDS, PARTY); `SolarScreens.friends(parent)`; `SolarTitleScreen` (Wardrobe / Friends / News row); `PauseScreenButtonsMixin` (Friends icon button); `RClient.tick` (calls `Friends.tick`).

- [ ] Implement them and build 1.21.11 (`gradlew.bat :1.21.11:build`).
- [ ] Commit `feat(mod): Friends screen, party follow and toasts`.

### Task 4: Game test and all versions

- [ ] Add `friendsScreens(ctx)` to `RconfigGameTest`: `Friends.testState(canned)`, open `FriendsScreen` from `SolarTitleScreen`, screenshot `friends`, `friends-requests` and `friends-party`. Include the Friends button in the existing `pause-buttons` screenshot.
- [ ] Run `gradlew.bat :1.21.11:runClientGameTest` in the background, then check the screenshots.
- [ ] Run `gradlew.bat distAll` (all 10 jars).
- [ ] Commit, and write the deploy notes to the notes folder and the final report.
