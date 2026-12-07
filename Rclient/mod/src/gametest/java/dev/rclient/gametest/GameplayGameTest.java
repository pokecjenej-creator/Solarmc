package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.compat.ChatAccess;
import dev.rclient.mods.CrosshairShape;
import dev.rclient.mods.PerformancePreset;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.ChatCopy;
import dev.rclient.mods.impl.PerformancePresets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Dev-only (not shipped): the 1.0.35 gameplay mods in a world. Chat stacking, timestamps and click-to-copy (through
 * the chat mixins), the Max FPS and Quality presets changing the vanilla options, the Item Counter, Combo Counter and
 * Resource Pack HUD widgets and the X crosshair (screenshots). Needs no OneConfig.
 * Run alone with -Prclient.gametestOnly=gameplay.
 */
public class GameplayGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("gameplay")) run(ctx);
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
    }

    private static SolarMod mod(String id) {
        return SolarMods.all().stream().filter(m -> m.id.equals(id)).findFirst().orElseThrow();
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private void run(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getServer().runCommand("time set day");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("give @a arrow 40");
            sp.getServer().runCommand("give @a spectral_arrow 5");
            sp.getServer().runCommand("give @a ender_pearl 12");
            sp.getServer().runCommand("give @a golden_apple 3");
            ctx.waitTicks(60);

            // chat: three repeats stack into one line, the copy is the plain message
            ctx.runOnClient(mc -> {
                SolarMods.CHAT.setEnabled(true);
                SolarMods.CHAT.timestamps.set(true);
                SolarMods.CHAT.stack.set(true);
                SolarMods.CHAT.clickToCopy.set(true);
            });
            sp.getServer().runCommand("tellraw @a \"Solar chat test\"");
            sp.getServer().runCommand("tellraw @a \"Hello Solar\"");
            sp.getServer().runCommand("tellraw @a \"Hello Solar\"");
            sp.getServer().runCommand("tellraw @a \"Hello Solar\"");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> {
                ChatAccess chat = ChatCopy.chat;
                check(chat != null, "the chat mixin did not register the chat");
                check("Hello Solar".equals(chat.rclient$messageText(0)), "newest message: " + chat.rclient$messageText(0));
                check("Solar chat test".equals(chat.rclient$messageText(1)), "repeats did not stack, 2nd message: " + chat.rclient$messageText(1));
                try {
                    Class.forName("net.minecraft.client.gui.screens.ChatScreen", true, mc.getClass().getClassLoader()); // applies ChatScreenMixin
                } catch (ClassNotFoundException e) {
                    throw new AssertionError(e);
                }
                int h = mc.getWindow().getGuiScaledHeight();
                check(ChatCopy.copyAt(10, h - 41), "click on the newest chat line copied nothing");
                check("Hello Solar".equals(mc.keyboardHandler.getClipboard()), "clipboard: " + mc.keyboardHandler.getClipboard());
                RClient.LOG.info("[gametest] chat stacking, timestamps and click-to-copy OK");
            });

            // performance presets set the vanilla options
            ctx.runOnClient(mc -> PerformancePresets.apply(PerformancePreset.MAX_FPS));
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> {
                check(mc.options.renderDistance().get() == 6, "Max FPS render distance " + mc.options.renderDistance().get());
                check(mc.options.particles().get().name().equals("MINIMAL"), "Max FPS particles " + mc.options.particles().get());
                check(mc.options.cloudStatus().get().name().equals("OFF"), "Max FPS clouds " + mc.options.cloudStatus().get());
                check(!mc.options.entityShadows().get(), "Max FPS entity shadows");
            });
            ctx.runOnClient(mc -> PerformancePresets.apply(PerformancePreset.QUALITY));
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> {
                check(mc.options.renderDistance().get() == 16, "Quality render distance " + mc.options.renderDistance().get());
                check(mc.options.particles().get().name().equals("ALL"), "Quality particles");
                // still the player's to change afterwards
                mc.options.renderDistance().set(9);
                check(mc.options.renderDistance().get() == 9, "render distance can't be changed after a preset");
                RClient.LOG.info("[gametest] performance presets OK");
            });

            // the new HUD widgets and the X crosshair
            ctx.runOnClient(mc -> {
                for (SolarMod m : SolarMods.all()) if (m != SolarMods.CHAT) m.setEnabled(false);
                SolarMods.resetPositions();
                mod("itemcounter").setEnabled(true);
                mod("combo").setEnabled(true);
                mod("resourcepack").setEnabled(true);
                SolarMods.CROSSHAIR.setEnabled(true);
                SolarMods.CROSSHAIR.resetSettings();
                SolarMods.CROSSHAIR.style.set(CrosshairShape.Style.X);
                SolarMods.CROSSHAIR.size.set(4);
                SolarMods.CROSSHAIR.outlineThickness.set(2);
                SolarMods.CROSSHAIR.color.set(0xFF55FFFF);
            });
            sp.getServer().runCommand("tellraw @a \"Solar chat test\"");
            ctx.waitTicks(140); // the toasts are gone
            ctx.takeScreenshot("gameplay-hud-chat-crosshair");
            ctx.runOnClient(mc -> {
                SolarMods.load(); // back to the saved settings
                SolarMods.CHAT.timestamps.set(false);
            });
        }
    }
}
