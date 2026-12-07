# Solar Social in the Launcher Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Friends page in the Solar launcher with friends, party, chat (DM / party / club) and club management, on the server actions the game already uses.

**Architecture:** A new `solar_social` module (wire types + calls + pure mapping) feeds an adapter with the old Poly+ client's method surface, so the existing OneClient chat logic (`hooks/chat.rs`, `ChatState`) keeps working. Polling in the event pump replaces the Poly+ websocket. A new full page (`Route::Friends`) renders it; the old slide-out panel is no longer mounted.

**Tech Stack:** Rust, Freya UI, tokio, serde, reqwest (via `rclient_net`), Supabase edge function `rclient` (unchanged).

**Spec:** `docs/superpowers/specs/2026-11-29-solar-social-design.md`

## Global Constraints

- No server change, no migration, no deploy, no release.
- Only these actions: `friends_state`, `friends_sync {where:"menu"}`, `friend_add {name}`, `friend_accept {uuid}`, `friend_remove {uuid}`, `party_invite {uuid}`, `party_accept {party}`, `party_decline {party}`, `party_leave`, `party_kick {uuid}`, `chat_channels`, `chat_history {channel, before?}`, `chat_send {channel, body}`, `chat_read {channel, last_id}`, `chat_unread`, `club_state`, `club_top`, `club_create {name, tag}`, `club_invite {name}`, `club_accept {club}`, `club_decline {club}`, `club_join {club}`, `club_leave`, `club_kick {uuid}`, `club_promote {uuid}`, `club_demote {uuid}`, `club_settings {description?, open?, color?}`.
- Message max 256 chars (server `MAX_BODY`); club name 3–24, tag 2–5, description ≤ 120.
- Polling: `chat_history` of the open conversation every 4 s; `chat_channels` + `friends_state` every 15 s while the page is visible; `chat_unread` every 60 s otherwise; `club_state` every 30 s or when the Club tab is opened; `friends_sync {where:"menu"}` every 20 s only when no Minecraft is running.
- UUIDs on the wire are 32 lower-case hex without dashes; DM channel = `dm:<a>:<b>` with a < b.
- Strings: Solar pages use English literals (the launcher's Czech comes from the remote OneClient translation service, which has no Solar keys). Add keys to `lang/en_us.json` only where the surrounding code already uses `t(...)`; new page texts are English literals like `Stats`/`Referral`.
- Build: `cargo build --profile rclient -p oneclient_app` (run in background, ~13 min). Tests: `cargo test -p oneclient_app --profile rclient <filter>`.
- Commit only own files on `claude/solar-social`, author `LilReaper6 <LilReaper6@users.noreply.github.com>` via `-c` flags, trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Server error text (e.g. "Slow down a little.", "You can only message friends.") must reach the user verbatim, not "Poly+ request failed…" — test in Task 2.
2. Losing access (unfriended, left club/party) must drop the conversation instead of erroring every 4 s — test in Task 2 (`forbidden` mapping).
3. A DM opened with a friend who has no messages yet must survive the next resync — test in Task 2.
4. A game started outside the launcher must stop the menu presence sync — test in Task 3 (`looks_like_minecraft`).
5. Signed-out / offline (non-Microsoft) account: page shows a sign-in note and polling sends nothing — test in Task 3 (`poll_plan` with no account).

---

### Task 1: `solar_social` wire types, calls and pure mapping

**Files:**
- Modify: `src/rclient_net.rs` (make `call` and `parse` `pub(crate)`; change the no-account error text to "Sign in with a Microsoft (Minecraft) account to use Solar features.")
- Create: `src/solar_social.rs` (+ `pub mod solar_social;` in `src/lib.rs`)

**Interfaces:**
- Produces (serde `Deserialize`, `camelCase`, `Clone, Debug, PartialEq`):
  - `FriendsState { me: MeRef, friends: Vec<FriendEntry>, incoming: Vec<RequestEntry>, outgoing: Vec<RequestEntry>, party: Option<PartyState>, invites: Vec<PartyInvite> }`; `FriendEntry { uuid, name, online: bool, r#where: String, server: Option<String>, last_seen: Option<String> }`; `RequestEntry { uuid, name, at: Option<String> }`; `PartyState { id: i64, leader, server: Option<String>, members: Vec<PartyMember{uuid,name,online}>, invited: Vec<RequestEntry> }`; `PartyInvite { party: i64, from, from_name, at }`.
  - `Channel { channel: String, kind: String, title: String, with: Option<String>, unread: u32, last: Option<ChatLine> }`; `ChatLine { id: i64, sender: String, name: String, body: String, at: Option<String> }`; `History { channel: String, more: bool, messages: Vec<ChatLine> }`; `ChatUnread { unread: u32, recent: Vec<ChatLine + channel: String> }` (`RecentLine`).
  - `ClubState { me: MeRef, club: Option<Club>, invites: Vec<ClubInvite> }`; `Club { id, name, tag, color, owner, description, open, role, members: Vec<ClubMember{uuid,name,role,online,hours: f64}>, invited: Vec<RequestEntry> }`; `ClubInvite { club: i64, name, tag, color, from, from_name }`; `OpenClub { id, name, tag, color, open, description, members: u32 }`; `ClubTop { #[serde(flatten)] state: ClubState, open: Vec<OpenClub> }` (check the exact key name of the open-clubs list in `clubs.ts` `top()` and use it).
  - async fns, one per action, each `-> Result<T, String>` through `rclient_net::call` wrapped in `launcher::off_ui`: `friends_state()`, `friends_sync_menu()`, `friend_add(name)`, `friend_accept(uuid)`, `friend_remove(uuid)`, `party_invite(uuid)`, `party_accept(id)`, `party_decline(id)`, `party_leave()`, `party_kick(uuid)` → `FriendsState`; `chat_channels() -> Vec<Channel>`, `chat_history(channel, before: Option<i64>) -> History`, `chat_send(channel, body) -> History`, `chat_read(channel, last_id) -> ChatUnread`, `chat_unread() -> ChatUnread`; `club_state()`, `club_create(name, tag)`, `club_invite(name)`, `club_accept(id)`, `club_decline(id)`, `club_join(id)`, `club_leave()`, `club_kick(uuid)`, `club_promote(uuid)`, `club_demote(uuid)`, `club_settings(ClubSettings{description: Option<String>, open: Option<bool>, color: Option<String>})` → `ClubState`; `club_top() -> ClubTop`.
  - pure: `pub fn undashed(u: Uuid) -> String`, `pub fn parse_uuid(s: &str) -> Option<Uuid>`, `pub fn dm_channel(x: Uuid, y: Uuid) -> String`, `pub struct Interner` with `id(&mut self, key: &str) -> i32` (stable, starts at 1) and `key(&self, id: i32) -> Option<&str>`.

- [ ] **Step 1: Write failing tests** in `solar_social.rs` `#[cfg(test)] mod tests`:
  - `dm_channel_sorts_and_undashes`: `dm_channel(b, a) == dm_channel(a, b) == format!("dm:{}:{}", lo, hi)` with 32-hex lower-case parts.
  - `parses_friends_state`: a JSON literal shaped like `friends.ts state()` (one online friend with `where:"multiplayer", server:"mc.hypixel.net"`, one incoming, a party with 2 members) deserializes; `friends[0].r#where == "multiplayer"`.
  - `parses_channels_and_history`: `chat_channels` JSON with a party channel (`with:null, last:null, unread:0`) and a DM with `unread:3`; history with `more:true`.
  - `parses_club_state_without_club`: `{"me":{…},"club":null,"invites":[]}`.
  - `interner_round_trips`: `id("party:4") == id("party:4")`, different keys differ, `key(id)` returns the key, `key(999) == None`.
- [ ] **Step 2: Run** `cargo test -p oneclient_app --profile rclient solar_social` — expect compile failure (module missing).
- [ ] **Step 3: Implement** the types, calls and pure fns above.
- [ ] **Step 4: Run** the same command — all PASS.
- [ ] **Step 5: Commit** `feat(launcher): solar_social wire types and calls for friends, chat and clubs`.

### Task 2: Solar chat adapter and retyped chat hooks

**Files:**
- Create: `src/solar_social/adapter.rs` (turn `solar_social.rs` into `src/solar_social/mod.rs`)
- Modify: `src/hooks/chat.rs` (client type, error type, Poly+-only paths), `src/chat.rs` (`chat_allowed`, its test), `src/hooks/mod.rs` (`use_chat_allowed`)

**Interfaces:**
- Consumes: Task 1 calls, `Interner`, `dm_channel`.
- Produces:
  - `pub struct SocialError { pub status: u16, pub message: String }` with `Display` = message, `status() -> Option<u16>`, `is_forbidden()`, `is_not_found()`, `is_unauthorized()`; `fn from_server(message: String) -> SocialError` gives 403 for "Unknown chat.", "You can only message friends.", "You're not in that party any more.", "You're not in that club any more.", else 400.
  - `pub struct SolarChatClient` (global via `pub fn client() -> Option<Arc<SolarChatClient>>`, `None` when no Microsoft account) with the methods `hooks/chat.rs` calls today, same names and polyplus return types: `friends`, `incoming_requests`, `outgoing_requests`, `blocked` (→ empty), `groups_page(cursor, n) -> CursorPage<GroupSummary>` (one page, `cursor: None`), `messages(group, before: Option<i64>, limit) -> Vec<GroupMessage>`, `send_message(group, content, key) -> GroupMessage`, `mark_read(group, message_id)`, `open_direct_message(player) -> GroupSummary`, `accept_request(id)`, `decline_request(id)`, `cancel_request(id)`, `remove_friend(player)`, `lookup_username(name)` + `send_friend_request(player)` replaced by `add_friend(name) -> Result<(), SocialError>`, `resolve_players(ids)` (names from the last friends/club state; unknown → none). Unsupported (`edit_message`, `delete_message`, `block`, `unblock`, `create_group`, `add_member`, `remove_member`, `rename_group`, `incoming_session_invites`, `decline_session_invite`, `is_special_chat_target` → `Ok(false)`, `status`/`set_status` → `Online`/no-op) return `SocialError{status: 400, message: "Not available in Solar Client."}` except where noted.
  - Adapter caches (inside a `Mutex`): `Interner` for channels and for request uuids, last `FriendsState`, unread counts `HashMap<i32, u32>` (`pub fn unread_count(&self, group: i32) -> u32`), presence (`pub fn presence(&self, player: Uuid) -> Option<FriendEntry>`), local DMs opened without messages (`HashSet<i32>`).
  - pure mapping fns (tested): `fn channel_to_group(c: &Channel, me: Uuid, ids: &mut Interner) -> GroupSummary` (kind: `dm`→`Dm`, `party`→`Party`, `club`→`Group`; `members = [me, with]` for DMs; `unread = c.unread > 0`; `last_message` from `last`), `fn line_to_message(l: &ChatLine) -> GroupMessage` (newest-first order expected by `ChatState` — check `set_messages` and reverse the oldest-first server page if needed), `fn pick_sent(h: &History, me: Uuid, body: &str) -> Option<ChatLine>` (newest line where sender == me and body == trimmed body), `fn friend_of(e: &FriendEntry) -> Friend` (`kind: Friend`, `since`: parse `last_seen` or Unix epoch, `online`).

- [ ] **Step 1: Write failing tests** in `adapter.rs`:
  - `server_errors_keep_their_text`: `from_server("Slow down a little.".into()).to_string() == "Slow down a little."`, status 400.
  - `lost_access_is_forbidden`: each of the four access messages → `is_forbidden()`.
  - `club_channel_maps_to_group`: club channel with `unread: 2` → `GroupKind::Group`, `unread == true`, `name == Some(title)`; DM → `GroupKind::Dm` with both members.
  - `history_maps_in_chat_state_order`: two lines id 5, 6 → messages ordered as `ChatState::set_messages` expects.
  - `pick_sent_finds_own_newest`: page with an older identical line and a newer one → returns the newer id.
  - `local_dm_survives_resync`: after `open_direct_message(friend)`, a `groups_page` built from channels that don't contain that DM still lists it; once channels contain it, it isn't listed twice.
- [ ] **Step 2: Run** `cargo test -p oneclient_app --profile rclient adapter` — FAIL (missing).
- [ ] **Step 3: Implement** the adapter; retype `hooks/chat.rs` (`fn client() -> Option<Arc<SolarChatClient>>`, `PlusError` → `SocialError` in `report` and the match arms, `AddFriend` job calls `add_friend(name)`, websocket `restart_session`/`watch_players` calls removed, session-invite paths return early). `chat_allowed` = signed-in Microsoft account (drop the `RCLIENT_POLYPLUS` const; update its test in `src/chat.rs` to expect `true` with accepted settings).
- [ ] **Step 4: Run** `cargo test -p oneclient_app --profile rclient chat` — new and existing chat tests PASS.
- [ ] **Step 5: Commit** `feat(launcher): Solar chat adapter replaces Poly+ under the chat logic`.

### Task 3: Polling, toasts and launcher presence

**Files:**
- Create: `src/solar_social/poll.rs`
- Modify: `src/events.rs` (pump select gets a 1 s `tokio::time::interval` arm calling the poller), `src/state.rs` (`pub friends_page_open: bool`)

**Interfaces:**
- Consumes: Task 2 `client()`, `ChatJob::{Resync, Roster, OpenGroup}`, `Actions::chat_job`, existing `ChatToast` / `notify_chat`.
- Produces:
  - `pub struct PollClock { last: HashMap<PollKind, Instant> }`, `enum PollKind { History, Lists, Unread, Club, Presence }`, `pub fn poll_plan(now: Instant, clock: &PollClock, page_open: bool, conversation_open: bool, signed_in: bool, game_running: bool) -> Vec<PollKind>` with the Global Constraints intervals (History 4 s only if page_open && conversation_open; Lists 15 s only if page_open; Unread 60 s only if !page_open; Club 30 s only if page_open; Presence 20 s only if !game_running) and nothing when !signed_in.
  - `pub fn looks_like_minecraft(cmdline: &[String]) -> bool` — true when any argument contains `net.minecraft.client.main.Main`, `net.fabricmc.loader`, `cpw.mods`, or `--accessToken`.
  - `pub fn game_running(state) -> bool` = `!state.games.running_ids().is_empty()` || any `sysinfo` process named `java*`/`javaw*` with `looks_like_minecraft`.
  - `pub fn new_messages(before: &HashMap<String, i64>, now: &[Channel], on_screen: Option<&str>, me: Uuid) -> Vec<Channel>` — channels whose `last.id` grew, sender ≠ me, not the on-screen channel (toast source); same idea from `ChatUnread.recent` in the background.
  - `pub fn new_requests(before: &[RequestEntry], now: &[RequestEntry]) -> Vec<RequestEntry>`.
- [ ] **Step 1: Write failing tests** in `poll.rs`: `no_calls_when_signed_out` (empty plan, Review Focus 5); `page_closed_only_unread_and_presence`; `page_open_with_conversation_polls_history_every_4s` (History at t=0 and t=4 s, not at 2 s); `presence_paused_while_game_runs`; `detects_minecraft_started_elsewhere` (`["javaw","-cp","x","net.minecraft.client.main.Main"]` → true, `["javaw","-jar","idea.jar"]` → false, Review Focus 4); `toast_only_for_new_foreign_messages` (own message, on-screen channel and unchanged id give nothing; a grown id from a friend gives one).
- [ ] **Step 2: Run** `cargo test -p oneclient_app --profile rclient poll` — FAIL.
- [ ] **Step 3: Implement** and wire into the pump: History → `ChatJob::OpenGroup(active)` is too heavy; add `ChatJob::Refresh(group)` that runs `load_messages` + `mark_read` when in view; Lists → `Resync{floored:false}` + `Roster{floored:false}`; Unread → `chat_unread` updating the navbar flag via the adapter's counts and raising DM toasts; Club → refresh the club state signal (Task 5 consumes `ClubStore`, define it here as `pub static CLUB: RwLock<Option<ClubState>>` + `AppChannel::Chat` write to re-render); Presence → `friends_sync_menu()`. Only one call of each kind in flight.
- [ ] **Step 4: Run** the poll tests and `cargo test -p oneclient_app --profile rclient chat` — PASS.
- [ ] **Step 5: Commit** `feat(launcher): poll Solar chat, friends and clubs; menu presence when no game runs`.

### Task 4: Friends page — Friends tab and conversation

**Files:**
- Create: `src/view/app/friends/mod.rs` (page + tabs), `src/view/app/friends/friends_tab.rs`, `src/view/app/friends/conversation.rs`
- Modify: `src/routes.rs` (`#[route("/app/friends")] Friends {}`, title "Friends"), `src/view/app/mod.rs`, `src/components/navbar/app_navbar.rs` (NavLink "Friends" after Referral, with unread dot from `use_chat_unread`; remove the hidden social toggle button), `src/layout/root_layout.rs` (stop mounting `SocialOverlay`)

**Interfaces:**
- Consumes: `ChatState` via existing hooks (`use_radio(AppChannel::Chat)`), `Actions` methods (`open_conversation`, `send_chat_message`, `load_older_messages`, `add_friend`, `accept_friend_request`, `decline_friend_request`, `cancel_friend_request`, `remove_friend`, `start_direct_message`), adapter `presence()` / `unread_count()`, Task 1 party calls.
- Produces: `pub struct FriendsPage;` (Component), `pub enum FriendsTab { Friends, Club }`; page sets `social_open = true` + `social_tab = Chat` and `friends_page_open = true` on mount, false on unmount (so `chat_on_screen` and mark-read keep working).

- [ ] **Step 1: Implement the page shell** per the spec sketch: left column 300 px (tab switch, add-by-name field with inline error from `chat.friend_request`, Requests, Party, Chats (party + club channels with unread count), Online, Offline with `where`/server text: menu → "In menu", singleplayer → "Singleplayer", multiplayer → server, realms → "Realms", private → "Private server", hidden → "Playing", offline → "Offline"); right side `conversation.rs`.
- [ ] **Step 2: Implement the conversation pane**: header (title; for DMs online + where), messages oldest at top with sender name + local time, "Load older" when history incomplete, composer with `0/256` counter that blocks > 256, Enter sends, pending/failed states with Retry/Discard from `ChatState`, error line from `chat.error`.
- [ ] **Step 3: Friend menu** (`⋯` button): Message, Invite to party, Invite to club (shown if my club role is owner/officer), Remove (confirm).
- [ ] **Step 4: Signed-out state**: centered note "Sign in with a Microsoft account to see your friends." when `client()` is `None`.
- [ ] **Step 5: Build** `cargo build --profile rclient -p oneclient_app` (background) — compiles without new warnings in touched files.
- [ ] **Step 6: Commit** `feat(launcher): Friends page with friends, party and chat`.

### Task 5: Club tab

**Files:**
- Create: `src/view/app/friends/club_tab.rs`

**Interfaces:**
- Consumes: Task 1 club calls, Task 3 club store, `Actions::open_conversation` with the club channel's group id (adapter `group_for_channel(&str) -> i32`, add to the adapter if Task 2 didn't expose it).
- [ ] **Step 1: No club view**: pending invites (Accept / Decline), "Create club" form (name 3–24, tag 2–5, client-side check mirrors `cleanName`/`cleanTag` before sending), open clubs from `club_top` with member count and Join.
- [ ] **Step 2: In-club view**: header with `[TAG]` in club colour, name, description, Open/Closed; "Open club chat"; members (role, online, hours); Leave (confirm). Role buttons exactly as the server allows: officer → Invite by name, Kick on plain members; owner → also Kick officers, Promote/Demote, Settings (description ≤ 120, open toggle, colour `#RRGGBB`).
- [ ] **Step 3: Pure helper + test**: `pub fn can_kick(actor: &str, target: &str) -> bool` and `pub fn can_manage(role: &str) -> bool` mirroring `clubs.ts canKick` and owner-only settings; tests `officer_kicks_members_only`, `only_owner_manages`. Run `cargo test -p oneclient_app --profile rclient club_tab` — PASS.
- [ ] **Step 4: Build** (background) — compiles.
- [ ] **Step 5: Commit** `feat(launcher): Club tab on the Friends page`.

### Task 6: Verify, screenshots, hand-over

- [ ] **Step 1:** `cargo test -p oneclient_app --profile rclient` — all PASS (report any pre-existing failures separately).
- [ ] **Step 2:** `cargo build --profile rclient -p oneclient_app` — success.
- [ ] **Step 3:** Run the built `SolarClient.exe` (not the user's own game), open Friends: screenshot Friends tab with a conversation open, and the Club tab. Read-only use of the user's account; send no message without the user's OK.
- [ ] **Step 4:** Hand-over note `solar-social-launcher.md` in the shared notes folder `C:\Users\PC\AppData\Local\Claude-Data\claude_pzs8sxrjxfjjc\side-session-notes\local_fb3865a8-0a5e-490c-a539-447f276ac9e2` (branch, commits, what's not done: block/report/delete need server work).
- [ ] **Step 5:** Commit any remaining own files.
