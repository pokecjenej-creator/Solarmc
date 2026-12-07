# Solar+ , role icons, Right Shift screen, OneClient logos — design

Date: 2026-12-06. Owner: LilReaper6. Status: waiting for approval.

## Why
Solar+ is a way for players to support Solar Client. It gives no gameplay advantage, only looks (icon, cape,
cosmetics, tag) and coins. The coloured icons show who is who in the tab list. The Right Shift screen should feel
like Solar's own, not OneConfig's.

## 1. Role icons (tab list and name tags)
- The sun before a Solar player's name gets a colour by role. Highest role wins:
  1. staff — owner, admin, staff, mod, moderator, developer: purple `#B03CE0`
  2. content creator — creator, content creator, youtuber, streamer: pink `#E83CE0`
  3. beta tester — beta tester, tester: red `#FF3A1A`
  4. Solar+ (any paid tier, active): blue `#00E5FF`
  5. everyone else on Solar: grey `#9A9A9A`
- The server works out the role (from tags and Solar+) and sends it with the player's cosmetics as `badge`; the mod
  only colours. The badge glyph becomes a white shape so text colour tints it. Older mods ignore `badge`.
- Admins keep giving roles with the existing tags.

## 2. Solar+ through Ko-fi
- Pay what you want, once a month (a Ko-fi one-off donation or a Ko-fi membership payment; both count the same).
- 1 Kč = 10 coins, always. What the payment unlocks for 30 days:

  | payment | unlocks |
  |---|---|
  | under 100 Kč | coins only |
  | 100 Kč+ | blue icon |
  | 300 Kč+ | blue icon + Solar+ cape |
  | 500 Kč+ | blue icon + Solar+ cape + Solar+ cosmetics + "SOLAR+" tag |

  Another payment while Solar+ is active adds 30 days; the tier is the higher of the two.
- Linking a payment to a Minecraft account: the launcher shows each player a personal code (`SOLAR-XXXXXX`) and an
  "Open Ko-fi" button. The player puts the code in the Ko-fi message.
- Ko-fi sends every payment to a new edge function `rclient-kofi` (Ko-fi → Settings → API → webhook URL). It checks
  Ko-fi's verification token (a Supabase secret `KOFI_VERIFICATION_TOKEN` the owner sets; Claude never sees it),
  ignores repeats (Ko-fi transaction id), finds the code, credits the coins (coin_log reason "solar+") and sets the
  tier and end date.
- Payments without a valid code are kept; an admin can assign them to a player in Admin.
- Other currencies than CZK are converted at fixed rates in the code (EUR 25, USD 23 Kč) — Claude's call.
- Launcher: a "Solar+" page (sidebar) with the tiers, your code, Open Ko-fi, and your status (tier, active until).
  The Ko-fi page address is set by an admin.
- Not covered: refunds (Ko-fi doesn't report them; an admin removes Solar+ by hand).

## 3. Right Shift
- Right Shift opens a new screen: the game blurred, Solar logo in the middle and a **Solar Settings** button under
  it. Every Solar HUD widget is shown and can be dragged/resized right here (today's Edit HUD Layout logic).
- **Solar Settings** opens a new panel in Solar's look (as drawn): title "Solar Settings" with the logo, tabs on
  the left — Mods, Settings, Cosmetics, Profiles — and a grid of mod cards with an Enabled/Disabled switch. The
  Polyfrost mods (VanillaHUD, PolySprint, ...) are cards there too; their options open in the existing SolarConfig
  pages. Every visible "Config" text becomes "Solar Settings".
- All versions 1.8.9 – 26.3.

## 4. OneClient logos
- Every OneClient / OneConfig / Polyfrost logo still visible in game is replaced with the Solar sun.

## Left to the builder
- Art for the Solar+ cape and Solar+ cosmetics (original pixel art, cyan sun theme).
- Exact layout sizes of the new screens.
