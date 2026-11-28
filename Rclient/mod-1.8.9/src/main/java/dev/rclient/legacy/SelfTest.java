package dev.rclient.legacy;

import dev.rclient.RClient;
import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.ornithemc.osl.localization.api.L10n;

/**
 * Dev-only check, inert unless the game runs with -Drclient.selftest=true (gradlew runClient sets it): waits for the
 * SolarConfig skin, logs OneConfig texts as players see them, opens the menu, saves screenshots and closes the game.
 */
public final class SelfTest {
    private SelfTest() {}

    private static final boolean ON = Boolean.getBoolean("rclient.selftest");
    private static int ticks, openedAt = -1;

    public static void tick(Minecraft mc) {
        if (!ON) return;
        ticks++;
        if (openedAt < 0 && (Rconfig.active() || ticks > 20 * 90)) {
            RClient.LOG.info("[selftest] OneConfig present={} SolarConfig skin active={}", Rconfig.present(), Rconfig.active());
            RClient.LOG.info("[selftest] keybind title='{}'", L10n.get("oneconfig.preferences.keybind.title"));
            RClient.LOG.info("[selftest] keybind description='{}'", L10n.get("oneconfig.preferences.keybind.description"));
            Screenshot.take(mc.gameDir, "selftest-title.png", mc.width, mc.height, mc.getRenderTarget());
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
        if (openedAt >= 0 && ticks == openedAt + 140) {
            RClient.LOG.info("[selftest] done");
            mc.stop();
        }
    }
}
