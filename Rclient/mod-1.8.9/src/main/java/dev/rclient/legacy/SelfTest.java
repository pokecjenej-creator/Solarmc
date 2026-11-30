package dev.rclient.legacy;

import dev.rclient.RClient;
import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resource.Identifier;
import net.ornithemc.osl.localization.api.L10n;

/**
 * Dev-only check, inert unless the game runs with -Drclient.selftest=true (gradlew runClient sets it): waits for the
 * SolarConfig skin, logs OneConfig texts as players see them, opens the menu, saves screenshots and closes the game.
 */
public final class SelfTest {
    private SelfTest() {}

    private static final boolean ON = Boolean.getBoolean("rclient.selftest");
    private static int ticks, openedAt = -1, worldAt = -1;

    public static void tick(Minecraft mc) {
        if (!ON) return;
        ticks++;
        boolean ready = Rconfig.present() ? Rconfig.active() : ticks > 100; // without OneConfig there is no skin to wait for
        if (openedAt < 0 && (ready || ticks > 20 * 90)) {
            RClient.LOG.info("[selftest] OneConfig present={} SolarConfig skin active={}", Rconfig.present(), Rconfig.active());
            RClient.LOG.info("[selftest] keybind title='{}'", L10n.get("oneconfig.preferences.keybind.title"));
            RClient.LOG.info("[selftest] keybind description='{}'", L10n.get("oneconfig.preferences.keybind.description"));
            Screenshot.take(mc.gameDir, "selftest-title.png", mc.width, mc.height, mc.getRenderTarget());
            for (String cape : new String[]{"gold", "anim_rain"}) {
                String path = CapeLookup.texturePath(cape, 0);
                try {
                    mc.getResourceManager().getResource(new Identifier("rclient", path));
                    RClient.LOG.info("[selftest] cape texture {} loads", path);
                } catch (Exception e) {
                    RClient.LOG.warn("[selftest] cape texture {} missing: {}", path, e.toString());
                }
            }
            try {
                Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI").getMethod("open").invoke(null);
            } catch (Throwable t) {
                RClient.LOG.warn("[selftest] could not open SolarConfig: {}", t.toString());
            }
            openedAt = ticks;
        }
        if (openedAt >= 0 && ticks == openedAt + 100) {
            Screenshot.take(mc.gameDir, "selftest-solarconfig.png", mc.width, mc.height, mc.getRenderTarget());
            RClient.LOG.info("[selftest] screen={}", mc.screen == null ? "none" : mc.screen.getClass().getName());
        }
        if (openedAt >= 0 && ticks == openedAt + 120) {
            // a flat creative world, to see the test cape (-Drclient.testCape) on the player from behind
            mc.openScreen(null);
            mc.options.pauseOnUnfocus = false;
            mc.startGame("solar-selftest", "solar-selftest",
                    SelfTestWorld.flatCreative());
        }
        if (openedAt >= 0 && worldAt < 0 && ticks > openedAt + 120 && mc.player != null && mc.world != null) {
            worldAt = ticks;
        }
        if (worldAt >= 0 && ticks == worldAt + 100) {
            mc.options.perspective = 2; // third person, looking at the player's back is perspective 1; 2 faces the front
            mc.options.hideGui = true;
            mc.player.pitch = 0;
        }
        if (worldAt >= 0 && ticks > worldAt + 100) {
            mc.openScreen(null); // the window may have lost focus during the run
            if (mc.getServer() != null) for (var w : mc.getServer().worlds) w.setTimeOfDay(6000);
            mc.world.setTimeOfDay(6000);
            // face the way the camera looks, so third person shows the back (and the cape)
            mc.player.yaw = mc.player.headYaw = mc.player.lastHeadYaw = 0;
            mc.player.bodyYaw = mc.player.lastBodyYaw = 0;
        }
        if (worldAt >= 0 && ticks == worldAt + 140) {
            RClient.LOG.info("[selftest] own cape={}", CapeLookup.capeFor(mc.player.getUuid()));
            Screenshot.take(mc.gameDir, "selftest-front.png", mc.width, mc.height, mc.getRenderTarget());
            mc.options.perspective = 1;
        }
        if (worldAt >= 0 && ticks == worldAt + 180) {
            Screenshot.take(mc.gameDir, "selftest-cape.png", mc.width, mc.height, mc.getRenderTarget());
            RClient.LOG.info("[selftest] done");
            mc.stop();
        }
        if (ticks > 20 * 60 * 4) { // never hang a dev run
            RClient.LOG.warn("[selftest] timed out");
            mc.stop();
        }
    }
}
