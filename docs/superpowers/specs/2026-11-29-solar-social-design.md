# Solar Social in the launcher: friends, chat and clubs without starting the game (design)

Branch `claude/solar-social` (based on main 557d6ab). First written 2026-11-29, rewritten 2026-12-04.

## Intent

Players want to see friends, message them and talk in their club from the Solar Client launcher, without starting
Minecraft. Since the first draft, friends, parties, Solar Chat (DMs, party chat, club chat) and Clubs were built
inside the game (mod releases 1.0.27–1.0.28) with their server actions in `Rclient/server/rclient`
(`friends.ts`, `chat.ts`, `clubs.ts`). The launcher still has no social UI. This design covers **only the launcher
side** and reuses those server actions as they are.

## Goals

1. **Friends** (Friends tab): list with online state and where (menu / singleplayer / multiplayer + public server /
   realms / private / hidden), add by Minecraft name, accept / decline / cancel requests, remove friend.
   Solar party: invite a friend, accept / decline an invite, leave, kick (leader).
2. **Chat**: the same channels the game shows (`chat_channels`): DMs with friends, my party, my club. Read history
   (paged), send, unread counts, mark read; start a DM from a friend.
3. **Clubs** (Clubs tab): my club (name, tag, colour, description, members with roles and online state), create
   club, invite by name, accept / decline club invites, join an open club, leave, and for owner/officers kick,
   promote / demote, settings (description, open, colour). Browse open clubs (`club_top`).

## Non-goals

- **Any server change.** No new actions, tables or migration; nothing to deploy. The launcher only calls actions
  that already exist and that the mod already uses.
- Things the server doesn't have: blocking, reporting, deleting or editing messages, more than one club per player,
  group chats other than party/club. (See "Gaps" below.)
- The old OneClient slide-out social panel and the Poly+ lobby/party (`components/lobby`) stay off.
- Realtime push. Polling only.

## Anti-goals

- Breaking the game: the launcher must not change what the mod sees, beyond what the user does on purpose
  (sending a message, accepting a request…).
- Overwriting the mod's presence while a game is running.
- Deploying, migrating or releasing without the user's OK.

## Decisions made with the user (2026-11-29, still valid)

- **Layout:** a new full page in the app navigation ("Friends"), not the old slide-out social panel.
- **Code approach (B):** the new page sits on the existing OneClient chat logic (`hooks/chat.rs`, `ChatState` in
  `chat.rs`: conversations, messages, pending sends with retry, drafts, unread, names, toasts). Only the backend
  under it changes: the Poly+ client is replaced with a Solar client that calls the `rclient` edge function.
- Polling (2026-11-29: 4 s on the page, 30 s otherwise; lightened 2026-12-04 because every call is an edge
  invocation + player upsert, builder's call): open conversation's `chat_history` every 4 s; `chat_channels` +
  `friends_state` every 15 s while the page is visible; only `chat_unread` every 60 s in the background.

Superseded by what was built in game since: club size/limits (server: one club per player, 50 members, roles
owner > officer > member, tag + colour; officers may only invite and kick plain members, promote / demote /
settings are owner-only), message length (server: 256 chars, 5 per 10 s, 300 per day, kept 30
days), DMs friends-only (server already enforces), public clubs (server: `open` clubs, joinable from `club_top`).

## Server actions used (all exist; POST with `X-MC-Token`)

| Area | Actions | Returns |
|---|---|---|
| Friends | `friends_state`, `friend_add {name}`, `friend_accept {uuid}`, `friend_remove {uuid}` (also declines / cancels a request), `party_invite {uuid}`, `party_accept {party}`, `party_decline {party}`, `party_leave`, `party_kick {uuid}` | full friends state (me, friends[uuid,name,online,where,server,lastSeen], incoming, outgoing, party, invites) |
| Presence | `friends_sync {where:"menu"}` | friends state (+ chat summary) |
| Chat | `chat_channels`, `chat_history {channel, before?}`, `chat_send {channel, body}`, `chat_read {channel, last_id}`, `chat_unread` | channels[channel,kind,title,with,unread,last]; history {messages oldest-first, more}; send returns the newest page |
| Clubs | `club_state`, `club_top`, `club_create {name, tag}`, `club_invite {name}`, `club_accept {club}`, `club_decline {club}`, `club_join {club}`, `club_leave`, `club_kick {uuid}`, `club_promote {uuid}`, `club_demote {uuid}`, `club_settings {description?, open?, color?}` | full club state (me, club{…members, invited}, invites); club_top adds leaderboards incl. open clubs |

Errors come back as HTTP 400 with a readable message (FriendsError / ChatError / ClubsError); the launcher shows
that text.

## Launcher design

### Solar backend (`src/solar_social.rs`)

- Typed calls for the actions above on the existing request helper in `rclient_net.rs` (X-MC-Token from the
  signed-in account), with serde structs mirroring the JSON.
- `SolarChatClient`, an adapter with the method surface the chat hooks use today, returning the
  `oneclient_polyplus` model types so `ChatState` and the hooks stay as they are:
  - `groups_page` → `chat_channels`, mapped to `GroupSummary` (kind `Dm` / `Party` / `Group` for club; `name` =
    title; `members` = [me, with] for DMs; `unread` = unread > 0; `last_message` from `last`).
  - `messages(group, before, limit)` → `chat_history` (server page is fixed at 50; `before` = oldest id).
  - `send_message` → `chat_send`; the stored message is the newest one from the returned page sent by me with that
    body (the server has no idempotency key; a retry after a lost response may duplicate, accepted).
  - `mark_read` → `chat_read`. `open_direct_message(uuid)` → the DM channel id `dm:<a>:<b>` (undashed lower-case uuids, sorted, no call). The
    server leaves empty DMs out of `chat_channels`, so the adapter keeps such a local DM in the list until it has
    a first message (builder's call).
  - Friends: `friends` / `incoming_requests` / `outgoing_requests` from one `friends_state`;
    `accept_request` → `friend_accept`; `decline_request` / `cancel_request` / `remove_friend` → `friend_remove`;
    `send_friend_request` + `lookup_username` collapse into `friend_add {name}`.
  - Ids: the server uses channel strings and uuids, `ChatState` uses `i32` group ids and request ids. The adapter
    keeps a per-session interner (channel string ↔ i32, request uuid ↔ i32).
  - Not supported → hidden in the new page and returning a clear error if reached: edit, delete, block, unblock,
    create group with members, add/remove members, rename group, session invites, self status, special target.
- `hooks/chat.rs` is typed on `Arc<PlusClient>` / `PlusError` (~30 call sites); they are retyped to the Solar
  adapter and its error type (no trait, no switch back: Poly+ chat is dropped for good, it was already off; the
  Poly+ lobby keeps its own `oneclient_polyplus::client()` and stays off). `client()` returns the Solar adapter; Poly+-only paths (websocket restart, session invites,
  special target, self status) become no-ops. `chat_allowed` is on for a signed-in account (no Poly+ consent).
- **Polling** replaces the websocket, at the intervals above (`ChatJob::Resync` / `ChatJob::Roster` on the page,
  `chat_unread` in the background for the navbar dot and DM toasts from its `recent` list). When a channel's last message id grows and the conversation isn't on screen, it
  raises the existing message toast; a new incoming friend request raises the friend-request toast.
- **Presence (builder's call):** while no game instance is running, the launcher sends `friends_sync
  {where:"menu"}` every 20 s, so launcher users show online. "No game running" = no game the launcher started AND
  no Java process whose command line looks like Minecraft (sysinfo, so a game started another way counts too). It
  stops while a game runs, so the mod's presence and
  the party "follow the leader" prompt are untouched. No server change ("menu" already exists).
- Unread **counts** (the server gives numbers, `ChatState` keeps a bool) live in a channel → count map in the Solar
  module, written by the same poll that sets the bool; `ChatState` is unchanged (builder's call).
- Presence fields (`where`, `server`) are kept beside the roster in the Solar module (a uuid → presence map) rather
  than changing `oneclient_polyplus::Friend`.
- Clubs and the Solar party don't fit `ChatState`; they get a small own state (last `club_state` / friends-state
  party) in the Solar module, refreshed by the same poll (club_state every 30 s or when the Clubs tab is open).

### Friends page (`Route::Friends`, `/app/friends`, navbar icon with unread dot)

```
┌──────┬────────────────────┬──────────────────────────────────────┐
│ nav  │ [Přátelé | Klub]   │  Pepa · online · Hypixel             │
│      │ [+ přidat jméno  ] │  ────────────────────────────────    │
│ 👥•  │ ŽÁDOSTI (1)        │  ahoj                                │
│      │  Karel     ✓  ✕    │                   čau, jdeš? ▸       │
│      │ PARTY              │                                      │
│      │  ★ ty, Pepa  [Opustit]                                    │
│      │ CHATY              │                                      │
│      │  # Party   2       │                                      │
│      │  # [SUN] Klub      │                                      │
│      │ ONLINE             │                                      │
│      │  ● Pepa   Hypixel 1│                                      │
│      │ OFFLINE            │                                      │
│      │  ○ Jirka           │  [Napiš zprávu…   0/256]  [Odeslat]  │
└──────┴────────────────────┴──────────────────────────────────────┘
```

- **Friends tab:** add-by-name field, requests (incoming accept/decline, outgoing cancel), party block (members,
  leader star, leave, kick, pending party invites with accept/decline), chats (party + club channel with unread),
  friends online/offline with where/server and DM unread count. Friend menu: Message, Invite to party, Invite to
  club (if I can invite), Remove.
- **Club tab:** no club → pending club invites (accept/decline), "Create club" (name 3–24, tag 2–5), list of open
  clubs from `club_top` with Join. In a club → header (tag in club colour, name, description, open/closed), Open
  club chat, members with role and online, Leave. Buttons follow the server: officers invite by name and kick
  plain members; the owner also kicks officers, promotes / demotes and edits settings.
- **Right side:** the open conversation (DM, party or club): messages oldest-first with sender name and time,
  "load older" when `more`, composer with 256-char counter and Enter to send, error line for server errors
  ("Slow down a little.").
- Empty / signed-out states. Strings through the existing i18n (`t(...)`), English + Czech.

## Gaps (not in this work; would need server changes and the user's OK)

- Block and report players/messages (asked for in the original task; the in-game chat doesn't have them either).
- Deleting own messages.
Both would be one future server change shared by game and launcher.

## Testing

- Unit tests (Rust) for the adapter mapping: channel → `GroupSummary`, history → `GroupMessage`, interner
  round-trip, DM channel id, friends-state → roster/presence, send result pick.
- Launcher builds with `cargo build --profile rclient -p oneclient_app`; existing chat/state tests still pass.
- Screenshots of the Friends page (Friends tab with a conversation, Club tab) against the live server with the
  user's signed-in account (read-only use unless the user agrees to send a test message).

## Left to the builder

- Freya component split and styling (Solar theme, existing components, message rendering from `view/chat/thread.rs`).
- Where exactly the poll diff for toasts lives.
- Exact texts.

## Rollout

Nothing server-side. The launcher change ships with the next launcher release, which needs the user's OK.
