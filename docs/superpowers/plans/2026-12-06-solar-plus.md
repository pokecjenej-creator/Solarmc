# Solar+, role icons, Right Shift screen — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Coloured role badges, Solar+ (pay what you want through Ko-fi), a new Right Shift screen with Solar Settings, no OneClient logos.

**Architecture:** The server (edge function `rclient`) owns all rules: role per player, Solar+ tier and end date, Ko-fi webhook
(form POST to the same function, `?kofi=1`). The mod only renders what lookup sends. The launcher gets a Solar+ page.

**Tech Stack:** Deno/TypeScript edge function + Postgres (schema rclient), Java Fabric mod (Stonecutter 1.21.1–26.3), Rust/Freya launcher.

**Spec:** docs/superpowers/specs/2026-12-06-solar-plus-icons-settings-design.md

## Global Constraints
- Badge colours: staff `#B03CE0`, creator `#E83CE0`, beta `#FF3A1A`, plus `#00E5FF`, default grey `#9A9A9A`.
- 1 Kč = 10 coins; tiers 100/300/500 Kč → 1/2/3; 30 days per payment, extend from max(now, until); tier = max while active.
- EUR = 25 Kč, USD = 23 Kč, other currencies rejected (stored, not credited).
- Ko-fi token only from env `KOFI_VERIFICATION_TOKEN`; never logged.
- Older mods/launchers must keep working (new JSON fields are optional).
- Deploys, migrations, uploads and releases need the owner's explicit OK.

## Review Focus
- Ko-fi retries the same transaction → credited once (primary key on transaction id).
- Wrong/missing verification token → 401, nothing stored.
- Message with no code / a lower-case code / code inside other text → matched case-insensitively or kept unassigned.
- Solar+ expired → badge falls back to role/grey, SOLAR+ tag and plus cape/cosmetics stop showing.
- Right Shift while a screen is already open, or from our own panel → OneConfig opens normally (no loop).

---

### Task 1: Server — Solar+ rules (pure)
**Files:** Create `Rclient/server/rclient/solar-plus.ts`, `solar-plus.test.ts`.
**Produces:** `toCzk(amount: number, currency: string): number | null`, `tierFor(czk): 0|1|2|3`, `coinsFor(czk): number`,
`applyPayment(prev: {tier, until: Date|null}, czk, now): {tier, until}`, `activeTier(tier, until, now): number`,
`findCode(message): string | null` (`/SOLAR-[A-Z0-9]{6}/i`, upper-cased), `newCode(): string`,
`badgeFor(tags: string[], plusTier: number): "staff"|"creator"|"beta"|"plus"|null`, `parseKofi(body: string): KofiPayment | null`.
- [ ] Tests first (boundaries 99/100/299/300/499/500, EUR/USD/GBP, extend while active vs expired, tier max, badge priority, code in text), watch fail, implement, pass. Commit.

### Task 2: Server — storage, lookup, webhook, actions
**Files:** migration `Rclient/server/migrations/2026-12-06-3-solar-plus.sql`; modify `index.ts`, `special-capes.ts`.
- players: `plus_tier int default 0`, `plus_until timestamptz`, `plus_code text unique`. Table `kofi_payments(txn text pk, uuid text null, amount numeric, currency text, czk numeric, coins int, tier int, code text, from_name text, created_at timestamptz default now())`. Setting `kofi_url` in an existing settings table or new `rclient.settings(key pk, value)`.
- Webhook: request with `?kofi=1` → parse form, check token, insert payment (on conflict do nothing → stop), match code → credit coin_bonus + coin_log("solar+ <txn>"), update tier/until.
- lookup: `badges: {uuid: badge}`; tier 3 adds tag "SOLAR+" (colour `#00E5FF`); plus cape only while tier ≥ 2.
- special capes: entry `cape_solar_plus` with `plus: 2`; `mayWear` gets `plus` in `who`.
- Plus-only cosmetics (tier 3): items with `plus: 3`, owned while tier 3 active, hidden from the store for others.
- Actions: `plus_status` → {code, tier, until, kofiUrl}; admin `admin_plus_url`, `admin_plus_unassigned`, `admin_plus_assign {txn, name}`.
- [ ] Tests for new pure helpers; `node --test` all server tests green. Commit.

### Task 3: Mod — coloured badge, Solar+ cape and cosmetics
**Files:** `SolarBadge.java`, `CapeManager.java`, `CapeCatalog.java`, `tools/gen_solar_badge.py` (white glyph), art script in `Rclient/cosmetics/`.
- Parse `badges`; `SolarBadge.colorFor(badge)`; glyph tinted by `Style.withColor`.
- Cape art `cape_solar_plus` (animated cyan sun) + plus cosmetics recoloured from existing models.
- [ ] Unit tests for colorFor / badge parsing; mod tests green. Commit.

### Task 4: Mod — Right Shift screen + Solar Settings
**Files:** Create `gui/solar/SolarHomeScreen.java`, `gui/solar/SolarSettingsScreen.java`; mixin on `Minecraft.setScreen`; `Rconfig.NAME = "Solar Settings"`.
- setScreen hook: a `org.polyfrost` screen opened while no screen is open and not allowed → keep it, show SolarHomeScreen.
- SolarHomeScreen: blur, logo, "Solar Settings" button, HUD widgets draggable (reuse HudEditorScreen logic).
- SolarSettingsScreen: tabs Mods / Settings / Cosmetics / Profiles; mod cards with Enabled/Disabled; "Polyfrost mods" card opens the kept OneConfig screen.
- [ ] Gametest screenshots of both screens. Commit.

### Task 5: Logos
- Find OneClient/OneConfig/Polyfrost logos still shown in game (owner's screenshot + gametest screenshots) and replace with the Solar sun.

### Task 6: Launcher — Solar+ page and admin
**Files:** `view/app/solar_plus.rs`, routes, sidebar, `rclient_net.rs`, `admin.rs`.
- Page: tiers table, your code (copy), Open Ko-fi, status. Admin: Ko-fi URL, unassigned payments with assign-by-name.
- [ ] `cargo test` for new parsing; build. Commit.

### Task 7: Ship
- Owner OK → migration, deploy, owner sets `KOFI_VERIFICATION_TOKEN` and Ko-fi webhook URL, build + stage release.
