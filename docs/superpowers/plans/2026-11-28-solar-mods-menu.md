# Solar Mods menu (batch 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Right Shift opens a Lunar-style Solar Mods menu with built-in HUD mods (Coordinates, Crosshair, FPS, CPS, Ping, Clock, Direction, Memory, Keystrokes, Armor Status, Potion Effects) and a drag-and-drop HUD editor.

**Architecture:** A plain-Java model layer (`dev.rclient.mods`: settings, HUD positions, registry, JSON config) is unit-tested without Minecraft. Mods subclass `SolarMod`/`HudMod` and draw from a single `Gui` HUD mixin. The screens (`SolarModsScreen`, `ModOptionsScreen`, `HudEditorScreen`) use the Solar UI kit. Right Shift belongs to a Solar key mapping, and OneConfig's screen is swapped for ours unless it was opened from "More mods".

**Tech Stack:** Java 21, Fabric + Fabric API, Mojang mappings, Stonecutter (10 versions), Gson (bundled with Minecraft), JUnit 5, Fabric client game test.

**Spec:** `docs/superpowers/specs/2026-11-28-solar-mods-menu-design.md`

## Global Constraints

- No unfair advantage: visual/informational only, nothing vanilla can't show.
- Never show the text "OneConfig"; the Polyfrost menu is called "SolarConfig".
- Never name our own methods `render(` (26.x replacements rename them). The HUD drawing method is `draw(GuiGraphics ctx, boolean preview)`.
- Draw text with `ctx.drawString`; call `setScreen` via a local `Minecraft mc`.
- Version differences go in `dev.rclient.compat.Gfx` or `//? if` blocks.
- Config file: `<gameDir>/config/solar-mods.json`.
- HUD scale range 0.5–3.0; snap grid 4px.
- Client game test ends on the vanilla `TitleScreen` with `SolarTitleScreen.failed = true`.
- Commit only files this plan touches.
- Unit tests: `gradlew.bat :1.21.4:test` in `Rclient/mod`. Build: `gradlew.bat distAll`.

## Review Focus

- A corrupt or old `solar-mods.json` (missing mods, wrong types, unknown ids) → defaults load and nothing crashes. Tested in Task 1.
- A resolution or GUI-scale change after placing a widget in a corner → the widget stays in that corner, on screen. Tested in Task 1 (`HudPosition` clamp/anchor).
- PolyCrosshair and the Solar Crosshair both on → only one crosshair draws, and the first run defaults Solar's to off. Tested in Task 3.
- Right Shift pressed in a text field (chat, sign, anvil) → the menu doesn't open. Tested in Task 7 (the key only acts when `mc.screen == null`).
- Search with no matches, or a category with no mods → an empty-state line, not a blank or crashing grid. Tested in Task 1 (`SolarMods.filter`) and screenshotted in Task 8.

---

### Task 1: Model layer — settings, HUD positions, registry, config

**Files:**
- Create: `Rclient/mod/src/main/java/dev/rclient/mods/Setting.java`, `SolarMod.java`, `Category.java`, `HudPosition.java`, `ModConfig.java` (all under `dev/rclient/mods/`)
- Test: `Rclient/mod/src/test/java/dev/rclient/mods/HudPositionTest.java`, `ModConfigTest.java`, `FilterTest.java`

**Interfaces:**
- Produces:
  - `enum Category { HUD, PVP, MECHANIC }`. "ALL" and "NEW" are UI filters, not categories.
  - `abstract class Setting<T>` with `String id(); String label(); T get(); void set(T); T def(); JsonElement toJson(); void fromJson(JsonElement)`. A bad JSON value keeps the default. Subclasses:
    - `Setting.Bool(id, label, def)`
    - `Setting.Int(id, label, def, min, max)`, clamped
    - `Setting.Float(id, label, def, min, max)`, clamped
    - `Setting.Color(id, label, defArgb)`, stored as `"#AARRGGBB"`
    - `Setting.Choice<E extends Enum<E>>(id, label, def)` with `next()`
  - `abstract class SolarMod` with:
    - fields `id, name, category, isNew`;
    - `boolean enabled()`, `void setEnabled(boolean)`, `boolean defaultEnabled()`;
    - `List<Setting<?>> settings()`, `<S extends Setting<?>> S add(S)`;
    - `String glyph()`: a 1–2 char card icon until art exists.
  - `final class HudPosition` with:
    - `enum Anchor { TOP_LEFT, TOP, TOP_RIGHT, LEFT, CENTER, RIGHT, BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT }`, fields `anchor, dx, dy, scale`;
    - `int[] resolve(int screenW, int screenH, int w, int h)` returns the top-left `{x, y}` of the scaled box, clamped on screen;
    - `static HudPosition fromPixel(int x, int y, int w, int h, int screenW, int screenH, float scale)` picks the nearest anchor of the box centre's third of the screen;
    - `static int snap(int v)` snaps to the 4px grid.
  - `final class ModConfig` with `static String write(List<SolarMod> mods, Map<String,HudPosition> positions, JsonObject global)` and `static void read(String json, List<SolarMod> mods, Map<String,HudPosition> positions, JsonObject global)`. `read` ignores unknown ids and keeps defaults on any bad input.
  - `final class SolarMods` (static registry, also used from Task 2) with `List<SolarMod> all()`, `static List<SolarMod> filter(List<SolarMod>, String query, String chip)`, `load()`, `save()`. `filter` is plain Java: case-insensitive name match; chip `"ALL"`, `"NEW"` (`isNew`) or a `Category` name.

- [ ] **Step 1: Write failing tests**
  - `HudPositionTest`:
    - `topRightStaysTopRightAfterResize`: `fromPixel(900,4,96,10,1000,500,1f)` → anchor `TOP_RIGHT`; `resolve(800,400,96,10)` → x=800-96-4, y=4.
    - `resolveClampsOnScreen`: dx=5000 → x ≤ screenW-w.
    - `scaleClamped`: scale 9 → 3.0, 0.1 → 0.5.
    - `snap`: `snap(6)==8`, `snap(5)==4`.
  - `ModConfigTest`:
    - `roundTrip`: enabled flag, Int, Color and Choice values and a position survive write→read.
    - `corruptJsonKeepsDefaults`: `read("{not json", …)` doesn't throw and leaves defaults.
    - `wrongTypesKeepDefaults`: `"size":"big"` keeps the default; an unknown mod id is ignored.
  - `FilterTest`:
    - `"coo"` matches Coordinates only;
    - chip `"HUD"` excludes a PVP test mod;
    - `"zzz"` → empty list;
    - chip `"NEW"` → only `isNew` mods.
  - Test mods are tiny anonymous `SolarMod` subclasses inside the tests.
- [ ] **Step 2:** Run `gradlew.bat :1.21.4:test --tests "dev.rclient.mods.*"`. Expected: compile FAIL.
- [ ] **Step 3: Implement the classes above.** `SolarMods.load/save` read and write `FabricLoader.getInstance().getConfigDir().resolve("solar-mods.json")`. Keep `filter` and `ModConfig` free of Minecraft imports, so `SolarMods` holds only static lists plus the file I/O.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5: Commit** the `feat(mods): Solar mod model, HUD positions and config`.

### Task 2: HUD hook + HudMod + text HUD mods (Coordinates first)

**Files:**
- Create:
  - `dev/rclient/mods/HudMod.java`
  - `dev/rclient/mods/HudText.java`: a helper for the shared box/text style
  - `dev/rclient/mixin/GuiHudMixin.java`
  - `dev/rclient/mods/impl/Coordinates.java`, `Fps.java`, `Ping.java`, `Clock.java`, `Direction.java`, `Memory.java`
- Modify: `rclient.mixins.json` (add `GuiHudMixin`), `RClient.java` (call `SolarMods.load()` in init)

**Interfaces:**
- Consumes: Task 1 `SolarMod`, `HudPosition`, `Setting`, `SolarMods`.
- Produces:
  - `abstract class HudMod extends SolarMod` with `abstract int width(); abstract int height(); abstract void draw(GuiGraphics ctx, boolean preview)` (draws at 0,0; the caller translates and scales) and `HudPosition position()`.
  - `SolarMods.drawHud(GuiGraphics ctx)`: for each enabled `HudMod` (Crosshair excluded), `Gfx.push`, translate to `resolve(...)`, `Gfx.scale`, `draw`, `Gfx.pop`.
  - `HudText` shared settings on every text mod: `Bool background(true)`, `Color textColor(0xFFFFFFFF)`, `Bool shadow(true)`, `Bool brackets(false)`. `HudText.box(ctx, lines, mod)` draws a padded `0x66000000` box.
- Content:
  - Coordinates: `XYZ: x / y / z`. Settings: `Int decimals(0,0..2)`, `Bool facing(true)`, `Bool biome(false)`, `Bool chunk(false)`. The default position is TOP_LEFT (4,4), and it is enabled by default.
  - FPS: `"%d FPS"`.
  - Ping: from `mc.getConnection().getPlayerInfo(uuid).getLatency()`. It shows "— ms" in singleplayer.
  - Clock: `Choice<Format>{H24,H12}`.
  - Direction: N/NE/E/... plus degrees.
  - Memory: `"Mem: used/max MB (pct%)"`.
  - All except Coordinates are disabled by default.
  - `preview==true` draws sample values when there is no world.

- [ ] **Step 1:** Write `GuiHudMixin`: `@Inject(method = "render", at = @At("TAIL"))` on `net.minecraft.client.gui.Gui`, calling `SolarMods.drawHud(ctx)`. Skip when `Gfx.hudHidden()` or the debug overlay is showing. Check the parameter list per version in each version's mapped `Gui` (`GuiGraphics, DeltaTracker` on 1.21+). Use `//? if` for any difference. On 26.2+ the HUD may need `HudElementRegistry` instead: check `Gui` in the 26.2 jar and use whichever exists.
- [ ] **Step 2:** Implement `HudMod`, `HudText`, and the 6 mods. Register them in `SolarMods`'s static list.
- [ ] **Step 3:** Run `gradlew.bat :1.21.11:build :26.3:build :1.21.1:build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 4: Commit** the `feat(mods): HUD hook, Coordinates and text HUD mods`.

### Task 3: Crosshair

**Files:**
- Create: `dev/rclient/mods/impl/Crosshair.java`, `dev/rclient/mixin/CrosshairMixin.java`, `dev/rclient/mods/CrosshairShape.java` (pure geometry)
- Test: `Rclient/mod/src/test/java/dev/rclient/mods/CrosshairShapeTest.java`
- Modify: `rclient.mixins.json`

**Interfaces:**
- Consumes: `HudMod`, `Setting`, `SolarMods`.
- Produces: `CrosshairShape.rects(Style style, int size, int gap, int thickness, boolean dot) -> List<int[]>`, with rectangles `{x0,y0,x1,y1}` relative to the centre. `enum Style { CROSS, PLUS_GAP, DOT, CIRCLE, T, SQUARE }`.
- Settings:
  - `Choice style(PLUS_GAP)`, `Int size(5,1..20)`, `Int gap(2,0..10)`, `Int thickness(1,1..5)`;
  - `Color color(0xFFFFFFFF)`, `Bool outline(true)`, `Color outlineColor(0xFF000000)`;
  - `Bool centerDot(false)`, `Bool hideThirdPerson(true)`.
- Behaviour:
  - `CrosshairMixin` cancels vanilla `Gui.renderCrosshair` (check the per-version name) at HEAD when `Crosshair` is enabled.
  - `Crosshair.drawAtCentre(ctx)` runs from `SolarMods.drawHud`. It skips when the vanilla crosshair wouldn't show: non-first-person if hideThirdPerson, spectator without a target, debug screen, F1.
  - The outline is the same rects grown by 1px, drawn first.
  - Default: enabled, unless the `polycrosshair` mod is loaded, which is checked on the first run only, when the config file doesn't exist yet.

- [ ] **Step 1: Write failing tests** in `CrosshairShapeTest`:
  - `plusGapHasFourArmsWithGap`: `rects(PLUS_GAP,5,2,1,false)` has 4 rects, none touching the centre pixel 0,0.
  - `crossHasNoGap`: `rects(CROSS,5,0,1,false)` covers (0,0).
  - `dotIsOneRect`.
  - `tHasNoTopArm`: no rect with y1 ≤ -gap.
  - `centerDotAdds1`.
  - `CIRCLE` returns an approximation: rects at radius `size` within ±1.
- [ ] **Step 2:** Run `gradlew.bat :1.21.4:test --tests "*CrosshairShapeTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement `CrosshairShape`, `Crosshair`, `CrosshairMixin`, and the first-run PolyCrosshair default in `SolarMods.load()`. Its test: `ModConfigTest.firstRunWithPolyCrosshairDisablesSolarCrosshair`, via a `SolarMods.applyFirstRunDefaults(boolean polyCrosshairLoaded)` hook.
- [ ] **Step 4:** Run the tests plus `:1.21.11:build :26.3:build`. Expected: PASS / BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** the `feat(mods): custom crosshair replacing vanilla`.

### Task 4: Input and inventory HUD mods — CPS, Keystrokes, Armor Status, Potion Effects

**Files:**
- Create: `dev/rclient/mods/ClickCounter.java` (pure), `dev/rclient/mixin/MouseClickMixin.java`, `dev/rclient/mods/impl/Cps.java`, `Keystrokes.java`, `ArmorStatus.java`, `PotionEffects.java`
- Test: `Rclient/mod/src/test/java/dev/rclient/mods/ClickCounterTest.java`
- Modify: `rclient.mixins.json`

**Interfaces:**
- Produces: `ClickCounter` with `void click(long nowMs)` and `int cps(long nowMs)` (clicks in the last 1000 ms). There are two static instances, `LEFT` and `RIGHT`.
- `MouseClickMixin`:
  - injects into `MouseHandler.onPress` (per-version signature; 1.21.9+ takes a `MouseButtonInfo`);
  - counts only press actions with `mc.screen == null`;
  - only counts and never changes input.
- Mods:
  - Keystrokes draws W/A/S/D, LMB/RMB with CPS, and a space bar from `mc.options.keyX.isDown()`. Pressed keys fill `Theme.YELLOW` with black text. `Bool showCps(true)`, `Bool showSpace(true)`.
  - ArmorStatus: the 4 armour slots plus the main hand, with `ctx.renderItem` and a durability number/percent `Choice`.
  - PotionEffects: active effects with the mob-effect sprite (`Gfx` helper if the API differs), the name and amplifier, and `m:ss` time.
  - All disabled by default.

- [ ] **Step 1: Write failing tests** in `ClickCounterTest`:
  - clicks at t=0,100,900 → `cps(950)==3`, `cps(1050)==2`, `cps(5000)==0`.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Implement the counter, the mixin, and the 4 mods.
- [ ] **Step 4:** Run the tests plus `:1.21.1:build :1.21.11:build :26.3:build`. Expected: PASS / BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** the `feat(mods): CPS, Keystrokes, Armor Status, Potion Effects`.

### Task 5: SolarModsScreen + ModOptionsScreen

**Files:**
- Create: `dev/rclient/gui/solar/SolarModsScreen.java`, `ModOptionsScreen.java`, `ModCard.java` (a `SolarButton` subclass that draws a card), `Toggle.java`
- Modify: `dev/rclient/gui/solar/Icon.java` only if new icons are added to `gui_icons.png`. Otherwise use `Icon.MODS`/`OPTIONS`.

**Interfaces:**
- Consumes: `SolarMods.all()`, `SolarMods.filter(...)`, `SolarMods.save()`, `Setting` subclasses.
- Produces:
  - `new SolarModsScreen(Screen parent)`
  - `new ModOptionsScreen(Screen parent, SolarMod mod)`
  - `public static final String MORE_MODS = "More mods (SolarConfig)"`
  - `SolarModsScreen.openSolarConfig()`: sets `SolarModsScreen.allowOneConfig = true`, then opens OneConfig's main screen reflectively (the same class the game test uses: `org.polyfrost.oneconfig.api.ui.v1.OneConfigUI`). It is hidden if `!Rconfig.present()`.
- Layout:
  - centred panel, max 640x380 scaled-GUI px;
  - top bar with tabs Mods/Settings/Cosmetics plus `Edit HUD Layout` plus an X;
  - under it, an `EditBox` search plus chips ALL/NEW/HUD/PVP/MECHANIC;
  - a card grid, columns = `max(2, (panelW-16)/104)`, card 96x72, mouse-wheel scroll;
  - each card: glyph, name, `Enabled`/`Disabled` toggle (green-yellow / grey) and a gear button;
  - empty filter → "No mods match".
  - Settings tab: global HUD scale slider, text shadow, "Reset all mods" (confirm screen), and a menu key label (the key is changed in vanilla Controls).
  - Cosmetics tab: `mc.setScreen(new WardrobeScreen(this))`.
  - Esc and X save and close.
- ModOptionsScreen: one row per setting, with a toggle, a slider widget (`AbstractSliderButton`), a colour swatch cycling 8 presets plus a hex `EditBox`, and a choice button. Reset-to-defaults. Changes apply live and save on close.

- [ ] **Step 1:** Implement the screens (use `ctx.drawString`, a `Minecraft mc` local for `setScreen`, and no `render(` names of our own; override the vanilla `render` with the existing replacement convention `public void render(`).
- [ ] **Step 2:** Run `gradlew.bat :1.21.1:build :1.21.11:build :26.1.2:build :26.3:build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 3: Commit** the `feat(gui): Lunar-style Solar Mods menu and mod options`.

### Task 6: HUD editor

**Files:**
- Create: `dev/rclient/gui/solar/HudEditorScreen.java`

**Interfaces:**
- Consumes: `HudMod.position()`, `HudPosition.resolve/fromPixel/snap`, `SolarMods.save()`, `ModOptionsScreen`.
- Produces: `new HudEditorScreen(Screen parent)`.
- Behaviour:
  - Darkened background with a centre crosshair guide line when the widget centre is within 4px.
  - Each enabled HudMod draws with `preview=true` inside a dashed yellow outline.
  - Left-drag moves it, snapped with `HudPosition.snap` and to the edges/centre.
  - Dragging the bottom-right 6px handle, or scrolling, scales it (0.5–3.0).
  - Release stores `HudPosition.fromPixel(...)`. Right-click opens `ModOptionsScreen` for it.
  - "Reset positions" and "Done" buttons are centred at the bottom.

- [ ] **Step 1:** Implement it. The `mouseDragged`/`mouseClicked` signatures differ on 1.21.9+ (`MouseButtonEvent`); follow `SolarButton`'s `//? if` pattern.
- [ ] **Step 2:** Run the same builds as Task 5. Expected: BUILD SUCCESSFUL.
- [ ] **Step 3: Commit** the `feat(gui): drag-and-drop HUD editor`.

### Task 7: Right Shift takeover

**Files:**
- Create: `dev/rclient/mods/MenuKey.java`
- Modify:
  - `RClient.java`: register and tick.
  - `dev/rclient/mixin/MinecraftClientMixin.java`: a `setScreen` HEAD inject.
  - `lang` files for `key.rclient.menu`, if the mod has a lang JSON; otherwise a literal.
  - The `RClient` javadoc and the `LoadingScreenRenderer` tip text, which say Right Shift opens SolarConfig.

**Interfaces:**
- Produces: `MenuKey.register()` and `MenuKey.tick(Minecraft mc)`, following `Clips`'s per-version key-mapping registration with default `InputConstants.KEY_RSHIFT`. On `consumeClick()` with `mc.screen == null`, it opens `SolarModsScreen`.
- Swap: in the `Minecraft.setScreen` HEAD inject, if the new screen's class name starts with `org.polyfrost.oneconfig` and `!SolarModsScreen.allowOneConfig`, cancel and open `SolarModsScreen` instead. When a OneConfig screen closes (`setScreen(null)` from it), reset `allowOneConfig = false`.
  - Check that OneConfig's main menu is a vanilla `Screen` subclass in its package (log the class name in the game test).
  - If it isn't, fall back to rebinding OneConfig's open key to unbound through its keybind API, guarded and reflective like `Rconfig`.

- [ ] **Step 1:** Implement it.
- [ ] **Step 2:** Run `gradlew.bat :1.21.11:build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 3: Commit** the `feat(mods): Right Shift opens the Solar Mods menu`.

### Task 8: Game test + all versions

**Files:**
- Create: `Rclient/mod/src/gametest/java/dev/rclient/gametest/SolarModsGameTest.java`
- Modify: the gametest `fabric.mod.json` (entrypoint), `RconfigGameTest.java` (its Right Shift step now expects `SolarModsScreen`; "More mods" then expects OneConfig)

- [ ] **Step 1:** Write `SolarModsGameTest` (runs when `rclient.gametestOnly` is empty or `"mods"`):
  1. In a singleplayer world, enable Coordinates and Crosshair, then screenshot `mods-hud-coords-crosshair`.
  2. Press Right Shift, `waitForScreen(SolarModsScreen.class)`, then screenshot `mods-menu`.
  3. Set search to `"zzz"`, then screenshot `mods-menu-empty`; clear it.
  4. Open `ModOptionsScreen` for Crosshair, then screenshot `mods-options-crosshair`.
  5. Set the crosshair style to CIRCLE and the colour to yellow, close, then screenshot `mods-crosshair-circle`.
  6. Enable FPS, Keystrokes and Armor Status, open `HudEditorScreen`, then screenshot `mods-hud-editor`.
  7. Leave the world. Set `SolarTitleScreen.failed = true`, `setScreen(TitleScreen::new)`, and `waitForScreen(TitleScreen.class)`.
- [ ] **Step 2:** Run `gradlew.bat :1.21.11:runClientGameTest -Prclient.gametestOnly=mods` (in the background). Expected: test passes and the screenshots are in `versions/1.21.11/build/run/clientGameTest/screenshots/`. Look at each one and fix layout problems.
- [ ] **Step 3:** Run `gradlew.bat distAll` (in the background). Expected: 10 jars in `Rclient/dist/builds/`.
- [ ] **Step 4:** Add a `Rclient/CHANGELOG.md` entry under Unreleased. The file already has the user's uncommitted edits: add only our lines and don't commit their lines.
- [ ] **Step 5: Commit** the `test(mods): game test screenshots of Solar Mods menu`.
- [ ] **Step 6:** Write a hand-over note `solar-mods-menu.md` to the shared notes folder.
