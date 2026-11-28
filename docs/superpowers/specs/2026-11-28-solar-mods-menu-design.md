# Solar Mods menu (Right Shift) — design

Approved by the user 2026-11-28.

## Intent

Solar Client's Right Shift menu should feel like Lunar's: a clean Mods grid of built-in, Solar-branded mods with
on/off toggles and per-mod options, plus a drag-and-drop HUD editor. The user asked to start with a coordinates
display and a custom crosshair, then add the rest of Lunar's PvP/HUD mod list in priority order.

## Goals (batch 1)

- Right Shift opens a new `SolarModsScreen` drawn with the Solar UI kit (`SolarButton`, `Icon`, `SolarUi`, `Theme`).
  - Top bar: tabs **Mods**, **Settings**, **Cosmetics** (opens the existing `WardrobeScreen`), an **Edit HUD Layout**
    button and a close button.
  - **Mods** tab: a search box, category chips ALL / NEW / HUD / PVP / MECHANIC, and a scrollable grid of mod cards.
    Each card shows an icon, the name, an Enabled/Disabled toggle and an Options (gear) button.
  - **Options** opens a per-mod settings panel built from the mod's declared settings: toggle, slider (int/float),
    colour (ARGB with presets plus hex), and choice (enum cycle).
  - A **More mods (SolarConfig)** button opens the reskinned OneConfig menu, so the Polyfrost mods stay reachable.
  - **Settings** tab: menu key, global HUD scale, text shadow, and reset-all.
- **HUD editor** (`HudEditorScreen`): shows every enabled HUD mod over the game. Drag to move; drag the corner or scroll
  to scale (0.5–3x); snap to a 4px grid and to screen edges/centre; right-click a widget for its options; a Reset button.
  Positions are stored as anchor + offset, so they survive resolution and GUI-scale changes.
- Built-in mods in batch 1:
  - **Coordinates**: XYZ (decimals option), optional facing direction, biome, and chunk position.
  - **Crosshair**: replaces the vanilla crosshair. Styles cross / plus-with-gap / dot / circle / T / square. Size,
    gap, thickness, colour, outline, centre dot, and "hide in third person". It is hidden whenever the vanilla
    crosshair would be (debug screen, spectator, F1). It draws only in first person, like vanilla.
  - **FPS**, **CPS** (left/right clicks per second), **Ping**, **Clock** (12/24h), **Direction**, **Memory**,
    **Keystrokes** (WASD, mouse buttons, space, optional CPS), **Armor Status** (with durability), and
    **Potion Effects** (icon, name, time left).
- Everything is stored in `config/solar-mods.json`: per-mod enabled flag, settings, and HUD position/scale.
- All 10 Stonecutter versions build (`gradlew.bat distAll` in `Rclient/mod`).
- The 1.21.11 client game test takes screenshots of the menu, the Options panel, the HUD editor, the coordinates, and
  the crosshair.

## Non-goals (later batches)

- Profiles sidebar (batch 2).
- Waypoints tab.
- The rest of the user's list, in this order: Reach Display, Combo Counter, Hit Color, Hurt Cam, Hitbox, Item Counter,
  Pack Display, Server Address, Playtime, Saturation, Stopwatch, Day Counter, Boss Bar/Scoreboard tweaks, Momentum,
  WAILA, TNT Countdown, Fire Height, Shiny Pots, Potion Counter, Cooldowns, Item Tracker, 1.7 Visuals, PvP Info,
  UHC Overlay.
- Older-version mods (`mod-1.8.9`, `mod-fabric-lite`).

## Anti-goals

- Nothing that gives an unfair advantage: no automation, no information the vanilla client can't show, and no
  ESP-like rendering. Every mod is visual or informational, like Lunar's.
- The new menu must not break or hide the Polyfrost mods, and must never show the name "OneConfig".
- Two crosshairs must never draw at once.

## Constraints

- Mojang mappings and Stonecutter conditional comments. Version differences go in `dev.rclient.compat.Gfx` or in
  `//? if` blocks.
- 26.x string replacements: never name our own methods `render(`; draw text with `ctx.drawString`; call `setScreen`
  through a local variable named `mc`.
- The client game test must end on the vanilla `TitleScreen` (set `SolarTitleScreen.failed = true` first).
- Commit only our own files.

## Approaches considered

1. **Wrap (picked by the user).** A new Solar-drawn menu owns Right Shift. The OneConfig menu stays reachable from a
   button inside it. The look and the mod system are fully ours.
2. **Inside SolarConfig.** Register Solar mods as OneConfig pages. One menu, but locked to OneConfig's layout, and it
   depends on OneConfig's reflective Kotlin/Compose API. Rejected: it can't give the Lunar look.
3. **Replace fully.** Drop the Polyfrost mods. Rejected: the user wants to keep them.

## How (decided)

- **Package `dev.rclient.mods`:**
  - `SolarMod`: id, name, category, icon, enabled flag, and a list of `Setting<?>`.
  - `HudMod extends SolarMod`: `width()`/`height()`, a drawing method named `draw(ctx, preview)` (not `render`), and a
    `HudPosition` (anchor, offset, scale).
  - `SolarMods`: the registry, plus load/save of `solar-mods.json` with Gson.
  - One class per mod under `dev.rclient.mods.impl`.
- **HUD drawing:** one mixin at the tail of `Gui`'s main HUD method calls `SolarMods.drawHud(ctx)`. It skips when F1 is
  on (`Gfx.hudHidden()`) or the debug screen is open. The method name differs by version: `render` before 26.1 and
  `extractRenderState` from 26.1, which is already covered by the existing `@Inject(method = "render"` replacement.
- **Crosshair:** a mixin on `Gui.renderCrosshair` (or the version's equivalent) cancels the vanilla crosshair only while
  the Solar Crosshair is enabled. The Solar crosshair then draws from the HUD hook at the screen centre.
- **Right Shift:** Solar registers its own key mapping ("Solar menu", default Right Shift). OneConfig also listens to
  Right Shift. When a OneConfig screen opens while that key is down, and it was not opened by our "More mods" button, it
  is replaced with `SolarModsScreen`. If that can't be detected reliably on some version, the fallback is to change
  OneConfig's keybind through its API at startup.
- **PolyCrosshair overlap:** if the PolyCrosshair mod is loaded and enabled, Solar's Crosshair defaults to disabled on
  first run. Enabling one shows a hint that the other is still on.
- **CPS:** counted from mouse click events in a small mixin on `MouseHandler` (a rolling 1-second window). This is
  informational only.

## Left to the builder

- Exact card size, grid columns, and scroll behaviour (it must look good at GUI scales 2–4 and 854x480).
- The icon art for new mods. The `gui_icons.png` atlas can be extended, or text glyphs used until art exists.
- The exact mixin targets per version (check the mapped names in each version's Minecraft jar).
