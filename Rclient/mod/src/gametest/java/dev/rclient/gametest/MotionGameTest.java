package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.gui.solar.SolarTitleScreen;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/**
 * Screenshots a menu transition (title screen to Options) and the HUD widgets sliding in when a world opens.
 * Run alone with -Prclient.gametestOnly=motion.
 */
public class MotionGameTest implements FabricClientGameTest {
    private static void setSlot(net.minecraft.client.Minecraft mc, int slot) {
        mc.player.getInventory().setSelectedSlot(slot); // the game tests run on 1.21.11
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (!"motion".equals(only)) return;
        ctx.waitFor(mc -> mc.getOverlay() == null, 20 * 60);
        SolarTitleScreen.failed = true;
        ctx.setScreen(TitleScreen::new);
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> mc.setScreen(new OptionsScreen(mc.screen, mc.options)));
        ctx.takeScreenshot("motion-screen-0");
        ctx.waitTicks(2);
        ctx.takeScreenshot("motion-screen-2");
        ctx.waitTicks(20);
        ctx.takeScreenshot("motion-screen-rest");
        ctx.setScreen(TitleScreen::new);

        // the wardrobe as the Cosmetics tab of Solar Settings, with a fixed store (no network)
        StringBuilder items = new StringBuilder();
        String[] hats = {"halo_sun", "halo_frost", "crown_flame", "crown_star", "cat_ears", "horns_devil", "wizard_hat",
                "headphones", "bunny_ears", "top_hat", "propeller_cap", "viking_helmet", "flower_crown", "cu_crown"};
        for (int i = 0; i < hats.length; i++) {
            if (i > 0) items.append(',');
            items.append("{\"id\":\"").append(hats[i]).append("\",\"slot\":\"hat\",\"name\":\"")
                    .append(hats[i].replace('_', ' ')).append("\",\"price\":").append(150 + i * 25)
                    .append(",\"owned\":").append(i % 3 != 2).append('}');
        }
        System.setProperty("rclient.testStore", "{\"coins\":1240,\"equipped\":{\"hat\":\"crown_flame\"},\"items\":[" + items + "]}");
        System.setProperty("rclient.testCosmetics", "{\"capes\":[{\"id\":\"classic\",\"name\":\"Classic\",\"unlocked\":true}]}");
        ctx.setScreen(() -> dev.rclient.gui.solar.SolarScreens.wardrobe(new TitleScreen()));
        ctx.waitFor(mc -> mc.screen instanceof dev.rclient.gui.solar.SolarSettingsScreen s && s.wardrobeSettled(), 20 * 20);
        ctx.runOnClient(mc -> {
            for (var c : mc.screen.children()) {
                if (c instanceof dev.rclient.gui.solar.SolarButton b && b.getMessage().getString().equals("Hat")) {
                    b.press();
                    return;
                }
            }
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("motion-wardrobe-hats");
        ctx.runOnClient(mc -> mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, 0, -1));
        ctx.runOnClient(mc -> mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, 0, -1));
        ctx.waitTicks(10);
        ctx.takeScreenshot("motion-wardrobe-scrolled");
        System.clearProperty("rclient.testStore");
        System.clearProperty("rclient.testCosmetics");
        ctx.setScreen(TitleScreen::new);

        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getServer().runCommand("time set day");
            ctx.runOnClient(mc -> {
                for (SolarMod m : SolarMods.all()) m.setEnabled(false);
                SolarMods.resetPositions();
                for (String id : new String[]{"coordinates", "fps", "cps", "keystrokes", "armorstatus", "clock"}) {
                    SolarMods.all().stream().filter(m -> m.id.equals(id)).findFirst().ifPresent(m -> m.setEnabled(true));
                }
            });
            ctx.waitTicks(40);
            // hide the HUD past the gap, then show it again: it comes in like on joining
            ctx.runOnClient(mc -> mc.options.hideGui = true);
            ctx.waitTicks(30);
            ctx.runOnClient(mc -> mc.options.hideGui = false);
            ctx.takeScreenshot("motion-hud-0");
            ctx.waitTicks(3);
            ctx.takeScreenshot("motion-hud-3");
            ctx.waitTicks(5);
            ctx.takeScreenshot("motion-hud-8");
            ctx.waitTicks(30);
            ctx.takeScreenshot("motion-hud-rest");

            // smooth hotbar: the frame ends on the new slot. (A screenshot takes longer than the glide's pause rule,
            // so the glide itself can't be caught here; Motion.Glide is unit-tested.)
            ctx.runOnClient(mc -> setSlot(mc, 0));
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> setSlot(mc, 8));
            ctx.waitTicks(10);
            ctx.takeScreenshot("motion-hotbar-rest");

            // smooth chat: a new line rising in
            for (int i = 1; i <= 3; i++) sp.getServer().runCommand("say Solar line " + i);
            ctx.waitTicks(20);
            sp.getServer().runCommand("say A new line rising in");
            ctx.waitTicks(1);
            ctx.takeScreenshot("motion-chat-rising");
            ctx.waitTicks(10);
            ctx.takeScreenshot("motion-chat-rest");
        }
        RClient.LOG.info("[gametest] motion screenshots taken");
        ctx.setScreen(TitleScreen::new);
        ctx.waitForScreen(TitleScreen.class);
        SolarTitleScreen.failed = false;
    }
}
