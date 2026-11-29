package dev.rclient.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.RClient;
import dev.rclient.gui.solar.HudEditorScreen;
import dev.rclient.gui.solar.ModOptionsScreen;
import dev.rclient.gui.solar.SolarModsScreen;
import dev.rclient.mods.CrosshairShape;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.Coordinates;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;

/**
 * Dev-only (not shipped): the Solar Mods menu end to end. In a world: Coordinates and the Solar crosshair on the HUD,
 * Right Shift opening (and closing) the menu instead of OneConfig, search with no results, the options of Crosshair
 * and Coordinates, a circle crosshair, and the HUD editor with a widget dragged to the bottom right corner.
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

            // Right Shift opens the Solar Mods menu (OneConfig's own Right Shift screen is swapped for it)
            ctx.getInput().pressKey(InputConstants.KEY_RSHIFT);
            for (int i = 0; i < 6; i++) {
                ctx.waitTicks(5);
                String s = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName());
                RClient.LOG.info("[gametest] after Right Shift +{} ticks: {}", (i + 1) * 5, s);
            }
            ctx.waitForScreen(SolarModsScreen.class);
            ctx.waitTicks(20);
            ctx.takeScreenshot("mods-menu");

            // search with no matches
            double[] box = ctx.computeOnClient(SolarModsGameTest::searchBox);
            ctx.getInput().setCursorPos(box[0], box[1]);
            ctx.waitTicks(2);
            ctx.getInput().pressMouse(0);
            ctx.waitTicks(2);
            ctx.getInput().typeChars("zzz");
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-menu-empty");
            for (int i = 0; i < 3; i++) ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
            ctx.waitTicks(5);
            // click outside the search box, then Right Shift closes the menu
            ctx.runOnClient(mc -> mc.screen.setFocused(null));
            ctx.getInput().pressKey(InputConstants.KEY_RSHIFT);
            ctx.waitTicks(10);
            String after = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
            if (!after.equals("none")) throw new AssertionError("Right Shift did not close the Solar Mods menu: " + after);

            ctx.setScreen(() -> new ModOptionsScreen(new SolarModsScreen(null), SolarMods.CROSSHAIR));
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-options-crosshair");
            ctx.setScreen(() -> new ModOptionsScreen(new SolarModsScreen(null), mod("coordinates")));
            ctx.waitTicks(10);
            ctx.takeScreenshot("mods-options-coordinates");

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

    /** Window position of the menu's search box (same geometry as SolarModsScreen). */
    private static double[] searchBox(Minecraft mc) {
        int w = mc.screen.width, h = mc.screen.height;
        int pw = Math.min(w - 16, 480), ph = Math.min(h - 16, 300);
        int x = (w - pw) / 2 + 20, y = (h - ph) / 2 + 24 + 6 + 8;
        double s = mc.getWindow().getGuiScale();
        return new double[] {x * s, y * s};
    }
}
