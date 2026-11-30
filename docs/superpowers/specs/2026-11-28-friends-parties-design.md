# Friends and parties — design

Approved by the user on 2026-11-28 (option A: friends see your server by default, with a "Hide my server" switch).

## Why

Solar players want to see which of their friends are playing and where, and to jump into the same server
together, the way other PvP clients allow. It is one of the five next features the user picked.

## Goals

- Send, accept, decline, cancel and remove friend requests by Minecraft name.
- Each friend shows whether they're online and where: "on mc.hypixel.net", "in singleplayer", "in the menus",
  "on a private server", "on Realms", or "offline · 2 h ago". A **Join** button connects to a friend's public server.
- Parties: invite a friend, see the members, leave or kick. When the leader joins a public server, the members get a
  prompt to follow.
- In game: a Friends screen reachable from the Solar title screen and the pause menu, in the existing Solar style
  (`SolarButton`, `Icon`, `SolarUi`). Toasts for new requests, accepted requests, party invites and "leader joined".
- Server: Supabase SQL migration plus new actions in the `rclient` edge function.

## Non-goals

- Chat or direct messages, blocking, friend groups, or friends' skins/heads in the list.
- A launcher friends panel. It's optional, and another session edits the launcher UI, so it's left as a follow-up.
- Anything that changes gameplay.

## Anti-goals

- Leaking addresses the player didn't mean to share. LAN, localhost and private IPs never leave the game as
  addresses, and the "Hide my server" switch means the address isn't sent at all.
- Any extra load on the game thread. All network calls are async, as in `SolarApi`.

## Constraints

- The mod is built for 10 versions (1.21.1–26.3) with Stonecutter. The 26.x string replacements apply: never name a
  method `render(`, call `setScreen` on a local variable named `mc`, and call `drawString` on `ctx`.
- The edge function can't push. Everything arrives through polling.
- Auth is the existing `X-MC-Token` header, resolved by Mojang. A player only ever acts as themselves.
- Don't deploy anything. Write the migration and the function code, and list exactly what to deploy.

## Approaches considered

1. **Polling through the existing edge function (picked).** The mod calls `friends_sync` every 20 s, or every 5 s
   while the Friends screen is open. The call reports its presence and returns the whole friends/party state. It
   fits the existing stack, has no new infrastructure, and needs one round trip per tick. The cost is up to 20 s of
   delay for toasts.
2. **Supabase Realtime (websocket).** Instant updates, but the mod would need a websocket client and Realtime auth
   tied to Mojang tokens, which this project doesn't have. Too much new machinery for the gain.
3. **Presence through the launcher's heartbeat.** The launcher doesn't know which server the game is on. Ruled out.

## Design

### Presence (the mod reports it)

- `where` is one of `menu`, `singleplayer`, `multiplayer`, `realms`, `private`. `server` is the address, only for
  `multiplayer`.
- Client-side classification: `mc.hasSingleplayerServer()` means `singleplayer`, and a Realms `ServerData` means
  `realms`. Addresses on localhost, 127/8, 10/8, 172.16/12, 192.168/16, 169.254/16, `*.local`, `*.lan` and IPv6
  loopback/link-local/ULA are `private`, with no address sent. When the player hides their server, `multiplayer`
  becomes `hidden` and no address is sent.
- The address is normalised (lower case, trailing dots stripped, a default `:25565` dropped). The server checks it
  again: at most 255 characters of `[a-z0-9.:-]`, and private ones are re-classified (defence in depth).
- A friend counts as online if their last sync was less than 60 s ago.

### Server (edge function `rclient`, new actions, all authenticated)

Every action returns the same **state** object, so the client has one parser:

```json
{
  "me": {"uuid": "...", "name": "...", "hideServer": false},
  "friends": [{"uuid": "...", "name": "...", "online": true, "where": "multiplayer",
               "server": "mc.hypixel.net", "lastSeen": "2026-11-28T10:00:00Z"}],
  "incoming": [{"uuid": "...", "name": "...", "at": "..."}],
  "outgoing": [{"uuid": "...", "name": "...", "at": "..."}],
  "party": {"id": 12, "leader": "uuid", "server": "mc.hypixel.net", "serverAt": "...",
            "members": [{"uuid": "...", "name": "...", "online": true}],
            "invited": [{"uuid": "...", "name": "..."}]} | null,
  "invites": [{"party": 12, "from": "uuid", "fromName": "...", "at": "..."}]
}
```

| action | body | does |
|---|---|---|
| `friends_sync` | `where`, `server` | stores presence; if you lead a party and your public server changed, sets the party's `server`/`server_at` |
| `friend_add` | `name` | sends a request to a Solar player with that name; if they already asked you, you become friends |
| `friend_accept` | `uuid` | accepts their request |
| `friend_remove` | `uuid` | removes a friend, declines an incoming request, or cancels an outgoing one |
| `friends_privacy` | `hide` | turns "Hide my server" on or off |
| `party_invite` | `uuid` | invites a friend (creates your party, with you as leader, if you have none); leader only |
| `party_accept` | `party` | joins that party (leaves your old one first) |
| `party_decline` | `party` | drops the invite |
| `party_leave` | — | leaves; if the leader leaves, the longest-standing member leads; an empty party is deleted |
| `party_kick` | `uuid` | leader removes a member |

Limits: 200 friends, 50 pending outgoing requests, 8 party members, invites expire after 10 minutes. Errors are
`UserError`s with player-facing text, for example "No Solar player called Steve." or "Only the party leader can
invite."

### Tables (migration `Rclient/server/migrations/2026-11-28-friends-parties.sql`)

- `rclient.players` gains `presence_at timestamptz`, `presence_where text`, `presence_server text` and
  `hide_server boolean not null default false`.
- `rclient.friend_requests(from_uuid, to_uuid, created_at)`, with primary key (from, to).
- `rclient.friendships(a, b, since)`, with `a < b` and primary key (a, b).
- `rclient.parties(id bigserial, leader, server, server_at, created_at)`.
- `rclient.party_members(uuid primary key, party_id, joined_at)`. The unique uuid means one party per player.
- `rclient.party_invites(party_id, uuid, from_uuid, created_at)`, with primary key (party_id, uuid).
- RLS is enabled on all of them, with no policies, as on the existing tables (only the function's DB user reads them).

### Mod

- `dev.rclient.solar.Friends` holds the state and the polling (ticked from `RClient.tick`), diffs each new state
  against the last one and raises toasts. It exposes `join(address)` and `follow()`.
- `dev.rclient.solar.FriendsJson` holds the plain-Java records and parser for the state above, plus
  `Presence.classify(...)`. It has no Minecraft classes, so it can be unit-tested.
- `SolarApi` gets `friends(action, token, extra)`, which returns the parsed state.
- `gui/solar/FriendsScreen` has three tabs: **Friends** (an add-by-name box, the list sorted online first, and Join /
  Invite / Remove per row), **Requests** (Accept / Decline for incoming, Cancel for outgoing) and **Party**
  (members, leader marked, Leave or Kick, your pending invites with Accept / Decline). A "Hide my server" toggle sits
  in the header. Tab labels show counts ("Requests (2)").
- Joining: when you're in a world, a confirm screen asks "Leave this world and join X?". Then the game disconnects
  (version-specific call) and runs `ConnectScreen.startConnecting(new TitleScreen(), …)`.
- Follow prompt: when the party's `serverAt` changes, you're a member (not the leader), and you're not already on
  that server, a toast appears. If you aren't in a world, the confirm screen opens straight away. If you are, the
  toast says to open Friends, and the Party tab shows a **Follow** banner.
- Toasts: `SystemToast.add(<toast manager>, PERIODIC_NOTIFICATION, title, text)`. The manager is `mc.getToasts()` on
  1.21.1, `mc.getToastManager()` on 1.21.3–26.1, and `mc.gui.toastManager()` on 26.2 and later. On the first sync
  after starting there's one summary toast ("2 friend requests"), not one per request.
- Entry points: a Friends button on the Solar title screen (Wardrobe/News row becomes Wardrobe/Friends/News), and a
  Friends icon button on the pause menu's Solar row.
- New icons FRIENDS and PARTY are appended to `textures/gui_icons.png`.

### Tests

- Unit (`src/test/java/dev/rclient/solar/FriendsJsonTest`): state parsing (full, empty, missing fields), presence
  classification (private ranges, ports, Realms, hidden), the toast diff (new request, accept, invite, leader moved,
  first-sync summary), and "can join" / "should follow" rules.
- Game test (1.21.11): open `FriendsScreen` from the title screen with a canned state (no network), screenshot each
  tab, and screenshot the pause menu with the Friends button.

## Left to the builder

The exact pixel layout, colours from `Theme`, and wording of messages, kept short and plain.
