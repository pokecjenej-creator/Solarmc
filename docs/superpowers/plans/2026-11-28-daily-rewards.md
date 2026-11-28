# Daily Rewards Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a server-decided daily login streak and daily quests, plus an in-game Rewards screen and toasts.

**Architecture:**
- The pure rules live in `daily.ts`: reward table, streak math and quest evaluation.
- `index.ts` writes counters and payments in `heartbeat` and `server_ping`, and serves the `daily` / `daily_claim` actions.
- The mod reads `daily`, draws `RewardsScreen` and polls for toasts.

**Tech Stack:** Supabase Edge (Deno + postgres.js), SQL migrations; Fabric mod (Java 21, Stonecutter, 10 versions), JUnit.

**Spec:** `docs/superpowers/specs/2026-11-28-daily-rewards-design.md`

## Global Constraints
- **Day:** UTC date, reset at 00:00 UTC.
- **Login reward:** unlocks after 300 s of playtime on the current day.
- **Streak rewards:** `[10, 15, 20, 25, 30, 35, 50]`; day 7 and later pays 50.
- **Quests:** `play_30` (1800 s, 25 coins), `play_90` (5400 s, 40 coins), `partner` (1 join, 25 coins).
- **Payments:** `coin_bonus` + `coin_log`, in the same transaction as a claim row with primary key `(uuid, day, kind)`.
- **Partner reports:** the mod only reports hosts on the pinned `featured` server list.
- **Toast polling:** the mod polls `daily` every 2400 ticks (2 min) while connected.
- **Restrictions:** don't deploy, don't release the launcher, and don't touch launcher UI.

## Review Focus
- **Heartbeat across 00:00 UTC.** The delta goes to the new day and is never negative. Tested by `daily.test.ts` "quests evaluate per day" through `questProgress`, using the day's seconds only.
- **Claiming twice, or two claims at once.** The second claim pays nothing. Covered by a row lock plus the claim primary key, and by the `streakAfterClaim` same-day case.
- **Missed day.** The streak shows 0 and the next claim restarts at 1. Tested by `currentStreak` and `streakAfterClaim`.
- **Partner address variants** (`Play.Example.com:25565`, a trailing dot, subdomains) match, and lookalikes (`example.com.evil.net`) don't. Tested in both TS `partnerHost` and Java `PartnerPing.partnerHost`.
- **Mod restart.** No duplicate toasts. Tested by `DailyWatcherTest`, where the first poll is a baseline.

---

### Task 1: Server rules module
**Files:**
- Create: `Rclient/server/rclient/daily.ts`
- Create: `Rclient/server/rclient/daily.test.ts`

**Interfaces (produces):**
- `utcDay(d: Date): string`
- `addDays(day: string, n: number): string`
- `LOGIN_MIN_SECONDS = 300`
- `STREAK_REWARDS`
- `rewardForStreak(n: number): number`
- `currentStreak(streak: number, lastDay: string | null, today: string): number`
- `streakAfterClaim(streak, lastDay, today): number | null` (null = already claimed today)
- `QUESTS: {id, name, description, goal, coins, source: "play" | "partner"}[]`
- `questProgress(q, s: {playSeconds: number; partnerJoins: number}): {progress: number; done: boolean}`
- `newlyCompleted(before, after): string[]`
- `partnerHost(address: string, partners: string[]): string | null`
- `nextResetIso(now: Date): string`

- [ ] Tests (node:test):
  - rewardForStreak(1)=10, (6)=35, (7)=50, (30)=50, (0)=10.
  - currentStreak(4, yesterday, today)=4; (4, today, today)=4; (4, 2 days ago, today)=0; (0, null)=0.
  - streakAfterClaim(4, yesterday)=5; (4, older)=1; (x, today)=null; (0, null)=1.
  - questProgress play_30 at 1799 s is not done, at 1800 s it is done.
  - newlyCompleted(1700 → 1900) = ["play_30"].
  - partnerHost("Play.Example.com:25565.", ["example.com"]) = "example.com"; ("example.com.evil.net") = null.
  - nextResetIso(2026-11-28T23:59Z) = "2026-11-29T00:00:00.000Z".
- [ ] Run `node --test Rclient/server/rclient/daily.test.ts`. It should fail, then pass after implementation.
- [ ] Commit.

### Task 2: Migration + edge function actions
**Files:**
- Create: `Rclient/server/migrations/2026-11-28-1-daily-rewards.sql`
- Modify: `Rclient/server/rclient/index.ts` (heartbeat, serverPing, the new daily functions, the switch)

**Migration:**
- `rclient.daily_play(uuid text, day date, play_seconds bigint default 0, partner_joins int default 0, pk(uuid, day))`
- `rclient.daily_claims(uuid, day, kind text, coins int, claimed_at, pk(uuid, day, kind))`
- `players.login_streak int default 0`, `players.login_last_day date`
- RLS enabled on both new tables, as with the existing ones.

**index.ts:**
- `heartbeat`: compute the delta in SQL and return it, upsert `daily_play` with it, then `payQuests(uuid, day)`.
- `serverPing`:
  - a partner host (from the pinned featured servers, cached 60 s) increments `partner_joins` and calls `payQuests`;
  - an event host keeps the old logic;
  - otherwise the existing "Not an event server." error.
- `payQuests(uuid, day)`: for each completed quest, in a transaction, insert the claim row with `on conflict do nothing`. If a row was inserted, add `coin_bonus` and a `coin_log` reason `daily <id>`.
- `dailyState(uuid)` returns:
  `{day, resetAt, playMinutes, coins, login: {streak, claimable, claimedToday, needMinutes, reward, rewards[]}, quests: [{id, name, description, progress, goal, coins, done}]}`
- `dailyClaim(uuid)`:
  - lock the player row;
  - use `streakAfterClaim`, and when it's null throw "You already claimed today's reward.";
  - when play is under 300 s, throw "Play N more minutes today to unlock it.";
  - insert claim `login`, update streak/last day, `coin_bonus`, `coin_log`;
  - return `{...dailyState, claimed}`.
- [ ] Type-check: `node --check` can't check TS, so rely on review. No Deno is available; note this in the hand-over.
- [ ] Commit.

### Task 3: Mod data + API + watcher
**Files:**
- Modify: `Rclient/mod/src/main/java/dev/rclient/solar/Json.java`
- Modify: `Rclient/mod/src/main/java/dev/rclient/solar/SolarApi.java`
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/DailyWatcher.java`
- Create: `Rclient/mod/src/main/java/dev/rclient/solar/PartnerPing.java` (folded into EventPing's tick)
- Tests: `Rclient/mod/src/test/java/dev/rclient/solar/DailyJsonTest.java`, `DailyWatcherTest.java`, `PartnerPingTest.java`

**Interfaces:**
- `Json.Daily(String day, String resetAt, int playMinutes, long coins, Login login, List<Quest> quests, int claimed)`
- `Json.Login(int streak, boolean claimable, boolean claimedToday, int needMinutes, int reward, List<Integer> rewards)`
- `Json.Quest(String id, String name, String description, int progress, int goal, int coins, boolean done)`
- `Json.parseDaily(String)`
- `Json.parseFeaturedServers(String): List<String>`
- `SolarApi.daily(token)`, `SolarApi.claimDaily(token)`, `SolarApi.featuredServers()`
- `DailyWatcher.diff(Json.Daily prev, Json.Daily next): List<String>`: toast lines. Returns empty when prev is null. One line per quest whose done flipped false → true. Adds "Daily reward ready" when claimable flipped false → true, or when the day changed and it's claimable.
- `PartnerPing.partnerHost(String address, List<String> partners)`

- [ ] Tests:
  - Parsing the full sample reply, with missing fields defaulting to 0/false/empty.
  - The diff cases above.
  - Host matching, the same cases as in TS.
- [ ] Run `gradlew.bat :1.21.11:test`, which should pass.
- [ ] Commit.

### Task 4: UI
**Files:**
- Create: `gui/solar/RewardsScreen.java`
- Create: `compat/Toasts.java` (SystemToast; 1.21.1 `getToasts()`, ≥1.21.2 `getToastManager()`)
- Modify: `SolarScreens.java` (`rewards(parent)`), `SolarTitleScreen.java` (What's new / Rewards / Mods row), `PauseScreenButtonsMixin.java` (icon-only Rewards button), `RClient.java` tick (`DailyWatcher.tick(mc)`), `Icon.java` + `gui_icons.png` (new GIFT icon appended)
- Modify: gametest `RconfigGameTest.java` (open RewardsScreen, wait until settled, screenshot `rewards`)

**RewardsScreen:**
- coin balance at the top right;
- 7 day boxes (streak days, current one highlighted, claimed ones ticked);
- Claim button, enabled only when claimable;
- status line: "Play N more minutes today" / "Come back in Xh Ym";
- quest rows with progress bars and a "+N" coin label;
- Back / Retry buttons.

The game test uses dev overrides: `-Drclient.testDaily=<json>` loads that reply instead of the network, so the screenshot shows real content offline.
- [ ] Run `gradlew.bat distAll`; all 10 jars should build.
- [ ] Run `gradlew.bat :1.21.11:runClientGameTest`; the `rewards` screenshot should exist.
- [ ] Commit; write the hand-over with deploy steps.
