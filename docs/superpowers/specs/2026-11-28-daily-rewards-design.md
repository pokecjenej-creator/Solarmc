# Daily rewards and quests (Solar Client)

Approved 2026-11-28: the user said "okay approve all of them" through the session that started this one.

## Intent
Give players a reason to come back every day:
- a daily login reward with a streak;
- a few daily quests that pay Solar coins, which they spend in the Cosmetics Store.

The server decides everything, so a client or script can't fake progress.

## Goals
- **Daily login reward.** It pays more for consecutive days, and the streak resets after a missed day.
- **Daily quests.** Each one pays coins once, automatically, when it completes.
- **Rewards screen** in the mod's Solar menu (title screen and pause menu). It has the streak days, a Claim button and the quest list.
- **Toast in game** when a quest completes, and when today's login reward becomes claimable.

## Non-goals / anti-goals
- Nothing that affects gameplay.
- No trust in the client: no client clocks, no client-reported playtime.
- No reporting of servers other than event and partner servers.
- No launcher panel for now. Another session is editing the launcher UI; this can come later.
- The "play with a Solar friend" quest is not included, because friends don't exist yet. It is designed for (see "Later").

## Decisions
- **Days.** A day is a UTC calendar day, and it resets at 00:00 UTC for everyone.
- **What counts as logging in.** The login reward unlocks after 5 minutes of playtime on the current UTC day. Playtime comes from the launcher's heartbeats; the same 150 s gap rule as total playtime adds that minute to the day's counter. This stops scripted claims on alt accounts.
- **Streak.**
  - On a claim, the streak goes up by 1 if the last claim was yesterday; otherwise it restarts at 1.
  - Coins per streak day are 10, 15, 20, 25, 30, 35, then 50 from day 7 on (it stays at 50).
  - For scale, normal play pays 10 coins per hour.
  - The streak shown is 0 when the last claim was before yesterday.
- **Quests.** The same set runs every day for everyone and is paid automatically on completion.

  | id | Quest | Goal | Coins |
  |----|-------|------|-------|
  | `play_30` | Play 30 minutes | 30 min of heartbeats today | 25 |
  | `play_90` | Play 90 minutes | 90 min today | 40 |
  | `partner` | Join a partner server | one accepted partner ping today | 25 |

- **Partner servers.**
  - The partner list is `rclient.featured` rows with `kind = 'server'` and `pinned`, the ones shown on the launcher's Home.
  - The mod fetches that list (the public `featured` action) and only ever reports a host on it. It reports 5 s after joining, through the existing `server_ping` action. That is the same privacy rule as `EventPing`.
  - The server checks the host against the same list. The host matches as itself or as a subdomain, and the port is ignored.
- **Payments.**
  - A payment does `coin_bonus += coins` and writes a `coin_log` row, inside one transaction with a claim row.
  - The claim row's primary key `(uuid, day, kind)` makes a second payment impossible.
- **API.** It uses the existing edge function `rclient` with header `X-MC-Token`.
  - `daily` returns the state for today: day, reset time, minutes played today, coins, login streak/claimable/reward table, and the quests with progress.
  - `daily_claim` claims the login reward and returns the same state plus `claimed`.
  - `heartbeat` also adds to today's playtime and pays any playtime quests that just completed.
  - `server_ping` also accepts partner hosts and pays the partner quest. Event servers work as before; a host that is both counts for both.
- **Toasts.**
  - While in game, the mod polls `daily` every 2 minutes; heartbeats go from the launcher, so the mod can't see their replies.
  - It toasts quests that changed from not done to done since the last poll. The first poll is only a baseline, so a restart doesn't repeat toasts.
  - It toasts once per day when the login reward becomes claimable.
- **Logic location.**
  - Server: pure streak and quest math in `Rclient/server/rclient/daily.ts`, with no Deno or database imports, tested with `node --test`.
  - Mod: parsing in `Json`, and the toast decision in a plain class. Both are tested with JUnit.

## Approaches considered
1. **Server-authoritative counters per day, quests paid on completion (picked).** Progress is written where it's measured (heartbeat, server_ping), and payment happens in the same place. The client only reads it.
2. **Client reports quest events, server validates.** This means more endpoints and more ways to cheat, and it duplicates heartbeat data. Rejected.
3. **Claim-to-collect quests (a button per quest).** This adds clicks and a second claim path, but nothing more is learned. Auto-pay plus a toast feels better. Rejected.

## Later
- **Friend quest.** It goes in as another row in the quest table, with a progress source supplied by the friends feature (e.g. both on the same server hash within 10 min).
- **Launcher panel.** A Rewards card on Home that reads the same `daily` action.

## Left to the builder
Screen layout details, colours (Solar theme), the exact toast wording, and the exact SQL shape.
