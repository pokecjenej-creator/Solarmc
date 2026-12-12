package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.gui.solar.HudEditorScreen;
import dev.rclient.mods.CrosshairShape;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.Coordinates;
import dev.rclient.oneconfig.SolarConfigCards;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Dev-only (not shipped): the built-in Solar mods end to end. In a world: Coordinates and the Solar crosshair on the HUD,
 * Right Shift opening SolarConfig, a card for every Solar mod whose switch, slider and dropdown change the mod, the
 * Crosshair, Coordinates and Solar HUD card pages, a circle crosshair, and the HUD editor with a widget dragged to the
 * bottom right corner. Needs OneConfig in devmods/<version>/flat.
 * Run alone with -Prclient.gametestOnly=mods.
 */
public class SolarModsGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("mods")) run(ctx);
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
    }

    private static SolarMod mod(String id) {
        return SolarMods.all().stream().filter(m -> m.id.equals(id)).findFirst().orElseThrow();
    }

    private void run(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getServer().runCommand("time set day");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("item replace entity @a armor.head with diamond_helmet");
            sp.getServer().runCommand("item replace entity @a armor.chest with iron_chestplate");
            sp.getServer().runCommand("item replace entity @a armor.legs with diamond_leggings");
            sp.getServer().runCommand("item replace entity @a armor.feet with golden_boots");
            sp.getServer().runCommand("item replace entity @a weapon.mainhand with diamond_sword");
            sp.getServer().runCommand("effect give @a speed 600 1 true");
            sp.getServer().runCommand("effect give @a strength 300 0 true");
            ctx.waitTicks(100);

            ctx.runOnClient(mc -> {
                for (SolarMod m : SolarMods.all()) m.setEnabled(false);
                SolarMods.resetPositions();
                Coordinates c = (Coordinates) mod("coordinates");
                c.setEnabled(true);
                c.biome.set(true);
                c.chunk.set(true);
                SolarMods.CROSSHAIR.setEnabled(true);
                SolarMods.CROSSHAIR.resetSettings();
                SolarMods.CROSSHAIR.size.set(5);
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-hud-coords-crosshair");

            // Right Shift is OneConfig's own key; from the game it shows Solar's screen (RightShift / ScreenSwapMixin).
            // OneConfig reads the key state from GLFW, which the test input doesn't change, so open it the way that key does.
            ctx.runOnClient(mc -> openCard(null));
            ctx.waitTicks(40);
            String home = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName());
            if (!home.endsWith("SolarHomeScreen")) throw new AssertionError("Right Shift did not show the Solar screen: " + home);
            ctx.takeScreenshot("solar-home-rshift");
            // Solar Settings, then each tab
            ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(mc.screen, null)));
            ctx.waitTicks(10);
            ctx.takeScreenshot("solar-settings-mods");
            for (String tab : new String[]{"Settings", "Cosmetics", "Profiles"}) {
                ctx.runOnClient(mc -> press(mc.screen, tab));
                ctx.waitTicks(5);
                ctx.takeScreenshot("solar-settings-" + tab.toLowerCase(java.util.Locale.ROOT));
            }
            // the Polyfrost mods (OneConfig) are cards on the same Mods tab, their options in the same panel
            if (dev.rclient.oneconfig.Rconfig.present()) {
                java.util.List<dev.rclient.gui.solar.ExternalMod> ext = ctx.computeOnClient(mc -> dev.rclient.oneconfig.OneConfigMods.list());
                if (ext.isEmpty()) throw new AssertionError("no OneConfig mods in Solar Settings");
                String names = String.join(", ", ext.stream().map(e -> e.name() + "(" + e.options().size() + ")").toList());
                System.out.println("[solar-settings] OneConfig mods: " + names);
                for (String l : dev.rclient.oneconfig.OneConfigMods.LEFT_OUT) System.out.println("[solar-settings] left out: " + l);
                dev.rclient.gui.solar.ExternalMod first = ext.stream().filter(e -> !e.options().isEmpty()).findFirst().orElseThrow();
                ctx.runOnClient(mc -> press(mc.screen, "Mods"));
                ctx.waitTicks(5);
                ctx.runOnClient(mc -> {
                    for (int i = 0; i < 60 && !hasButton(mc.screen, first.name() + " options"); i++) mc.screen.mouseScrolled(0, 0, 0, -1);
                });
                ctx.waitTicks(5);
                ctx.takeScreenshot("solar-settings-mods-oneconfig");
                ctx.runOnClient(mc -> press(mc.screen, first.name() + " options"));
                ctx.waitTicks(5);
                ctx.takeScreenshot("solar-settings-oneconfig-mod");
            }
            settingsRedesign(ctx);
            addonPages(ctx);
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
            // OneConfig's own menu still opens from another screen (Solar Settings' "More mods")
            ctx.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)));
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> openCard(null));
            ctx.waitTicks(40);
            String opened = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName());
            if (!ctx.computeOnClient(mc -> isOneConfigScreen(mc.screen))) throw new AssertionError("SolarConfig did not open: " + opened);
            boolean oldKey = ctx.computeOnClient(mc -> {
                for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) if (k.getName().equals("key.rclient.menu")) return true;
                return false;
            });
            if (oldKey) throw new AssertionError("the old Solar Mods menu key is still registered");
            ctx.takeScreenshot("solarconfig-rshift");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);

            // every Solar mod has a card, and the card's switch and options change the mod
            ctx.runOnClient(mc -> {
                for (SolarMod m : SolarMods.all()) card(SolarConfigCards.configId(m.id));
                card(SolarConfigCards.configId("_global"));
                Object cross = card("solar_crosshair");
                setProp(cross, "enabled", false);
                if (SolarMods.CROSSHAIR.enabled()) throw new AssertionError("the Crosshair card switch did not turn Crosshair off");
                setProp(cross, "enabled", true);
                setProp(cross, "size", 9f);
                if (SolarMods.CROSSHAIR.size.get() != 9) throw new AssertionError("the Crosshair size slider did not change the size: " + SolarMods.CROSSHAIR.size.get());
                setProp(cross, "style", CrosshairShape.Style.CROSS);
                if (SolarMods.CROSSHAIR.style.get() != CrosshairShape.Style.CROSS) throw new AssertionError("the Crosshair style dropdown did not change the style");
                RClient.LOG.info("[gametest] SolarConfig cards: {} mods + Solar HUD", SolarMods.all().size());
            });
            ctx.waitTicks(5);
            ctx.takeScreenshot("solarconfig-crosshair-cross");
            // open a card's page by clicking its picture, as a player does (positions in the 854x480 test window)
            int[][] cardsAt = {{575, 228}, {425, 315}}; // Solar Crosshair, Solar HUD
            String[] names = {"crosshair", "hud"};
            for (int i = 0; i < names.length; i++) {
                ctx.runOnClient(mc -> openCard(null));
                ctx.waitTicks(40);
                ctx.getInput().setCursorPos(cardsAt[i][0], cardsAt[i][1]);
                ctx.waitTicks(5);
                ctx.getInput().pressMouse(0);
                ctx.waitTicks(40);
                ctx.takeScreenshot("solarconfig-card-" + names[i]);
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);
            }

            ctx.runOnClient(mc -> {
                SolarMods.CROSSHAIR.style.set(CrosshairShape.Style.CIRCLE);
                SolarMods.CROSSHAIR.color.set(0xFFFFC400);
                SolarMods.CROSSHAIR.size.set(6);
            });
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-crosshair-circle");

            ctx.runOnClient(mc -> {
                for (String id : new String[] {"fps", "cps", "keystrokes", "armorstatus", "potioneffects", "direction", "clock"}) mod(id).setEnabled(true);
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-hud-all");
            ctx.setScreen(() -> new HudEditorScreen(null));
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-hud-editor");

            // drag Coordinates from the top left to the bottom right corner
            HudMod coords = (HudMod) mod("coordinates");
            double[] from = ctx.computeOnClient(mc -> {
                double s = mc.getWindow().getGuiScale();
                int[] b = SolarMods.box(coords, mc.screen.width, mc.screen.height, true);
                return new double[] {(b[0] + 4) * s, (b[1] + 4) * s, s, mc.screen.width, mc.screen.height, b[2], b[3]};
            });
            ctx.getInput().setCursorPos(from[0], from[1]);
            ctx.waitTicks(2);
            ctx.getInput().holdMouse(0);
            ctx.waitTicks(2);
            double tx = (from[3] - from[5]) * from[2], ty = (from[4] - from[6]) * from[2];
            for (int i = 1; i <= 10; i++) {
                ctx.getInput().setCursorPos(from[0] + (tx - from[0]) * i / 10, from[1] + (ty - from[1]) * i / 10);
                ctx.waitTicks(1);
            }
            ctx.getInput().releaseMouse(0);
            ctx.waitTicks(5);
            ctx.takeScreenshot("mods-hud-editor-dragged");
            HudPosition p = ctx.computeOnClient(mc -> coords.position());
            RClient.LOG.info("[gametest] Coordinates after drag: {} {} {}", p.anchor, p.dx, p.dy);
            if (p.anchor != HudPosition.Anchor.BOTTOM_RIGHT) throw new AssertionError("drag did not move Coordinates: " + p.anchor);
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-hud-moved");

            // HUD layout per server: Hypixel gets its own layout, leaving it brings the old one back
            ctx.runOnClient(mc -> {
                SolarMods.useLayout("mc.hypixel.net");
                if (!"hypixel.net".equals(SolarMods.layoutName())) throw new AssertionError("no Hypixel layout: " + SolarMods.layoutName());
                if (coords.position().anchor != HudPosition.Anchor.BOTTOM_RIGHT) throw new AssertionError("a new server layout did not start as a copy");
                SolarMods.setPosition(coords, new HudPosition(HudPosition.Anchor.TOP, 0, 30, 1f));
                SolarMods.useLayout(null);
                if (coords.position().anchor != HudPosition.Anchor.BOTTOM_RIGHT) throw new AssertionError("leaving Hypixel did not restore the layout");
                SolarMods.useLayout("hypixel.net:25565");
                if (coords.position().anchor != HudPosition.Anchor.TOP) throw new AssertionError("the Hypixel layout was not kept");
            });
            ctx.setScreen(() -> new HudEditorScreen(null));
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-hud-editor-hypixel");
            ctx.setScreen(() -> null);
            ctx.runOnClient(mc -> SolarMods.useLayout(null));
            ctx.waitTicks(5);

            // emote wheel: your character in the middle doing the emote you point at; F stars it
            java.util.List<dev.rclient.solar.Json.StoreItem> wheel = new java.util.ArrayList<>();
            for (String[] e : new String[][] {{"emote_wave", "Wave"}, {"emote_disco", "Disco"}, {"emote_robot", "Robot"},
                    {"emote_clap", "Clap"}, {"emote_bow", "Bow"}, {"emote_spin", "Spin"}}) {
                wheel.add(new dev.rclient.solar.Json.StoreItem(e[0], "emote", e[1], 0, "", true));
            }
            ctx.setScreen(() -> new dev.rclient.emote.EmoteWheelScreen(wheel));
            ctx.waitTicks(10);
            ctx.getInput().setCursorPos(854 / 2 + 140, 480 / 2 - 50);
            ctx.waitTicks(25);
            boolean wasFav = ctx.computeOnClient(mc -> dev.rclient.emote.Emotes.prefs().favorite("emote_robot")
                    || dev.rclient.emote.Emotes.prefs().favorite("emote_disco"));
            ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F);
            ctx.waitTicks(10);
            ctx.takeScreenshot("emote-wheel-preview");
            String previewing = ctx.computeOnClient(mc -> dev.rclient.emote.Emotes.PREVIEW.current(mc.player.getUUID(), System.currentTimeMillis()));
            if (previewing == null) throw new AssertionError("the emote wheel shows no preview of the emote you point at");
            if (!ctx.computeOnClient(mc -> dev.rclient.emote.Emotes.prefs().favorite(previewing)) && !wasFav)
                throw new AssertionError("F did not star " + previewing);
            ctx.runOnClient(mc -> { if (dev.rclient.emote.Emotes.prefs().favorite(previewing)) dev.rclient.emote.Emotes.prefs().toggleFavorite(previewing); });
            ctx.setScreen(() -> null);
            ctx.waitTicks(3);
            if (ctx.computeOnClient(mc -> dev.rclient.emote.Emotes.PREVIEW.current(mc.player.getUUID(), System.currentTimeMillis())) != null)
                throw new AssertionError("the emote preview kept playing after the wheel closed");

            ctx.runOnClient(mc -> {
                for (SolarMod m : SolarMods.all()) {
                    m.setEnabled(m.defaultEnabled());
                    m.resetSettings();
                }
                SolarMods.resetPositions();
                SolarMods.save();
            });
        }
    }

    /**
     * The new Solar Settings look: filter chips, search, a mod's option rows, and the Music Player reading a silent
     * test track from Windows' media controls (tools/fake_media_session.ps1), with play/pause from its page.
     */
    private void settingsRedesign(ClientGameTestContext ctx) {
        for (String id : new String[] {"musicplayer", "speed", "serveraddress", "playercount", "sessiontime", "daycounter", "stopwatch"}) {
            mod(id);
        }
        ctx.runOnClient(mc -> press(mc.screen, "Mods"));
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> press(mc.screen, "New"));
        ctx.waitTicks(8);
        ctx.takeScreenshot("solar-settings-filter-new");
        ctx.runOnClient(mc -> press(mc.screen, "All"));
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            for (var child : mc.screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.EditBox box) { box.setValue("s"); return; }
            }
            throw new AssertionError("no search box on the Mods tab");
        });
        ctx.waitTicks(8);
        ctx.takeScreenshot("solar-settings-search");
        ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showing(SolarMods.CROSSHAIR)));
        ctx.waitTicks(8);
        ctx.takeScreenshot("solar-settings-crosshair-page");

        Process fake = null;
        boolean windows = dev.rclient.media.MediaSession.supported();
        try {
            if (windows) {
                java.nio.file.Path dir = java.nio.file.Path.of(System.getProperty("user.dir")).toAbsolutePath();
                while (dir != null && !java.nio.file.Files.exists(dir.resolve("tools/fake_media_session.ps1"))) dir = dir.getParent();
                if (dir == null) throw new AssertionError("tools/fake_media_session.ps1 not found");
                fake = new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
                        dir.resolve("tools/fake_media_session.ps1").toString(), "240").redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            }
            ctx.runOnClient(mc -> {
                SolarMods.MUSIC.setEnabled(true);
                SolarMods.MUSIC.hideIdle.set(false);
                mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showing(SolarMods.MUSIC));
            });
            boolean playing = false;
            for (int i = 0; i < 60 && windows && !playing; i++) {
                ctx.waitTicks(10);
                playing = ctx.computeOnClient(mc -> {
                    dev.rclient.media.MediaState st = dev.rclient.mods.impl.MusicPlayer.SESSION.state();
                    return st.present() && st.title().equals("Solar Sunrise") && st.playing();
                });
            }
            if (windows && !playing) throw new AssertionError("the Music Player never saw the test track in the media controls");
            ctx.waitTicks(30); // the cover arrives with the first line
            ctx.takeScreenshot("solar-settings-music");
            if (windows) {
                ctx.runOnClient(mc -> press(mc.screen, "Play / Pause"));
                boolean paused = false;
                for (int i = 0; i < 40 && !paused; i++) {
                    ctx.waitTicks(5);
                    paused = ctx.computeOnClient(mc -> !dev.rclient.mods.impl.MusicPlayer.SESSION.state().playing());
                }
                if (!paused) throw new AssertionError("Play / Pause did not pause the test track");
                ctx.waitTicks(25);
                ctx.takeScreenshot("solar-settings-music-paused");
                ctx.runOnClient(mc -> press(mc.screen, "Play / Pause"));
                ctx.waitTicks(30);
            }
            ctx.setScreen(() -> null);
            ctx.runOnClient(mc -> {
                for (String id : new String[] {"speed", "serveraddress", "playercount", "sessiontime", "daycounter", "stopwatch"}) mod(id).setEnabled(true);
                SolarMods.STOPWATCH.timer.toggle(System.currentTimeMillis() - 83_400);
                SolarMods.setPosition(SolarMods.MUSIC, new HudPosition(HudPosition.Anchor.LEFT, 4, 10, 1f));
            });
            ctx.waitTicks(20);
            ctx.takeScreenshot("mods-hud-new-widgets");
        } catch (java.io.IOException e) {
            throw new AssertionError("couldn't start the test media session", e);
        } finally {
            if (fake != null) fake.destroy();
            ctx.runOnClient(mc -> {
                for (String id : new String[] {"musicplayer", "speed", "serveraddress", "playercount", "sessiontime", "daycounter", "stopwatch"}) {
                    mod(id).setEnabled(false);
                    mod(id).resetSettings();
                }
                SolarMods.STOPWATCH.timer.reset();
            });
        }
        ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null)));
        ctx.waitTicks(5);
    }

    /**
     * Every OneClient mod in Solar Settings: OneConfig mods with all their option kinds (key binds, text, ranges,
     * notes, entity switches) as Solar controls, and YACL mods (Zoomify, ...) read through YACL. A key bind is set by
     * clicking it and pressing K.
     */
    private void addonPages(ClientGameTestContext ctx) {
        java.util.List<dev.rclient.gui.solar.ExternalMod> all = ctx.computeOnClient(mc -> {
            dev.rclient.gui.solar.SolarSettingsScreen s = new dev.rclient.gui.solar.SolarSettingsScreen(null, null);
            mc.setScreen(s);
            return s.addons();
        });
        for (dev.rclient.gui.solar.ExternalMod m : all) {
            java.util.Map<String, Long> kinds = new java.util.TreeMap<>();
            for (var o : m.options()) kinds.merge(o.kind().name(), 1L, Long::sum);
            System.out.println("[solar-settings] add-on " + m.name() + " " + kinds);
        }
        for (String l : dev.rclient.oneconfig.OneConfigMods.LEFT_OUT) System.out.println("[solar-settings] still left out: " + l);
        for (String want : new String[] {"Chatting", "Zoomify"}) {
            if (all.stream().noneMatch(m -> m.name().equalsIgnoreCase(want))) throw new AssertionError("no " + want + " card in Solar Settings");
        }
        if (all.stream().anyMatch(m -> m.name().contains("OneConfig"))) throw new AssertionError("a card says OneConfig");
        String[][] pages = {{"PolyHitbox", "addon-polyhitbox"}, {"Chatting", "addon-chatting"}, {"Vignette Tweaks", "addon-vignette-range"},
                {"Zoomify", "addon-zoomify-yacl"}, {"Chat Block", "addon-chatblock-list"}, {"DamageTint", "addon-damagetint-note"},
                {"AppleSkin", "addon-appleskin"}, {"EvergreenHUD", "addon-evergreenhud"}};
        for (String[] pg : pages) {
            if (all.stream().noneMatch(m -> m.name().equalsIgnoreCase(pg[0]))) {
                System.out.println("[solar-settings] no add-on " + pg[0] + " in this runtime");
                continue;
            }
            ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showingAddon(pg[0])));
            ctx.waitTicks(8);
            ctx.takeScreenshot("solar-settings-" + pg[1]);
        }
        // a big page (SoundTweaks has a slider per sound) filtered by its search box
        if (all.stream().anyMatch(m -> m.name().equals("SoundTweaks"))) {
            ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showingAddon("SoundTweaks")));
            ctx.waitTicks(8);
            ctx.runOnClient(mc -> {
                for (var child : mc.screen.children()) {
                    if (child instanceof net.minecraft.client.gui.components.EditBox box) { box.setValue("cave"); return; }
                }
                throw new AssertionError("no search box on the SoundTweaks page");
            });
            ctx.waitTicks(8);
            ctx.takeScreenshot("solar-settings-addon-soundtweaks-search");
        }
        // a OneConfig key bind set from the panel: click it, press K
        ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showingAddon("Freelook")));
        ctx.waitTicks(8);
        // Freelook is disputed: its page says so; BehindYou and PolyHitbox don't get the warning
        ctx.takeScreenshot("solar-settings-addon-freelook-warning");
        ctx.runOnClient(mc -> {
            var texts = ((dev.rclient.gui.solar.SolarSettingsScreen) mc.screen).shownTexts();
            if (texts.stream().noneMatch(t -> t.contains("Hypixel"))) throw new AssertionError("no warning on the Freelook page: " + texts);
        });
        for (String calm : new String[] {"PolyHitbox", "BehindYou (SnapLook)"}) {
            ctx.runOnClient(mc -> {
                mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showingAddon(calm));
                var texts = ((dev.rclient.gui.solar.SolarSettingsScreen) mc.screen).shownTexts();
                if (texts.stream().anyMatch(t -> t.contains("Hypixel"))) throw new AssertionError(calm + " shows the Freelook warning");
            });
        }
        ctx.runOnClient(mc -> {
            dev.rclient.gui.solar.SolarSettingsScreen s = new dev.rclient.gui.solar.SolarSettingsScreen(null, null);
            mc.setScreen(s);
            for (var child : s.children()) {
                if (child instanceof net.minecraft.client.gui.components.EditBox box) { box.setValue("free"); return; }
            }
        });
        ctx.waitTicks(8);
        ctx.takeScreenshot("solar-settings-freelook-card");
        ctx.runOnClient(mc -> mc.setScreen(new dev.rclient.gui.solar.SolarSettingsScreen(null, null).showingAddon("Freelook")));
        ctx.waitTicks(8);
        ctx.runOnClient(mc -> {
            for (var child : mc.screen.children()) {
                if (child instanceof dev.rclient.gui.solar.SettingsWidgets.KeyBind k) { k.press(); return; }
            }
            throw new AssertionError("no key bind on the Freelook page");
        });
        ctx.waitTicks(5);
        ctx.takeScreenshot("solar-settings-addon-freelook-listening");
        ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_K);
        ctx.waitTicks(5);
        ctx.takeScreenshot("solar-settings-addon-freelook-bound");
        String bound = ctx.computeOnClient(mc -> {
            for (var child : mc.screen.children()) {
                if (child instanceof dev.rclient.gui.solar.SettingsWidgets.KeyBind k) return k.getMessage().getString();
            }
            return "none";
        });
        System.out.println("[solar-settings] Freelook key after pressing K: " + bound);
        if (!bound.equals("K")) throw new AssertionError("the Freelook key bind is " + bound + ", not K");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }

    private static boolean hasButton(net.minecraft.client.gui.screens.Screen screen, String label) {
        for (var child : screen.children()) {
            if (child instanceof dev.rclient.gui.solar.SolarButton b && b.getMessage().getString().equals(label)) return true;
        }
        return false;
    }

    /** Presses the button labelled {@code label} on a screen. */
    private static void press(net.minecraft.client.gui.screens.Screen screen, String label) {
        for (var child : screen.children()) {
            if (child instanceof dev.rclient.gui.solar.SolarButton b && b.getMessage().getString().equals(label)) {
                b.press();
                return;
            }
        }
        throw new AssertionError("no button " + label + " on " + screen.getClass().getSimpleName());
    }

    private static boolean isOneConfigScreen(Object screen) {
        try {
            return (boolean) Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI").getMethod("isOneConfigScreen", Object.class).invoke(null, screen);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("OneConfig is not in the dev runtime (devmods/<version>/flat)", e);
        }
    }

    /** The SolarConfig card's settings tree (OneConfig ConfigManager.active().get(id)). */
    private static Object card(String id) {
        try {
            Class<?> cm = Class.forName("org.polyfrost.oneconfig.api.config.v1.ConfigManager");
            Object tree = cm.getMethod("get", String.class).invoke(cm.getMethod("active").invoke(null), id);
            if (tree == null) throw new AssertionError("no SolarConfig card " + id);
            return tree;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("couldn't read SolarConfig card " + id, e);
        }
    }

    /** Sets a card option the way SolarConfig's UI does (Property.set, which runs the callbacks). */
    private static void setProp(Object tree, String prop, Object value) {
        try {
            Object p = tree.getClass().getMethod("getProp", String[].class).invoke(tree, (Object) new String[] {prop});
            if (p == null) throw new AssertionError("no option " + prop);
            p.getClass().getMethod("setAs", Object.class).invoke(p, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("couldn't set " + prop, e);
        }
    }

    private static void openCard(String id) {
        try {
            Class<?> ui = Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI");
            if (id == null) ui.getMethod("open").invoke(null);
            else ui.getMethod("open", String.class).invoke(null, id);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("couldn't open SolarConfig card " + id, e);
        }
    }
}
