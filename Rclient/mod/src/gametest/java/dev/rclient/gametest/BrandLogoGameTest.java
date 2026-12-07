package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.oneconfig.Rconfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Dev-only, needs OneConfig in devmods/: OneConfig's own logo (OneConfig/OneClient, Polyfrost) is never shown, its
 * readers hand out Solar's images. Checks the bytes the readers return, then screenshots the pause menu button, the
 * Solar Settings menu and a notification. Run alone with -Prclient.gametestOnly=brand.
 */
public class BrandLogoGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("brand")) run(ctx);
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
    }

    private static byte[] resource(String path) throws Exception {
        try (InputStream in = BrandLogoGameTest.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new AssertionError("missing resource " + path);
            return in.readAllBytes();
        }
    }

    /** What OneConfig's reader `cls` returns for `path` (a private or public method taking the path). */
    private static byte[] read(String cls, String method, String path) throws Exception {
        Class<?> c = Class.forName(cls);
        var instance = c.getDeclaredField("INSTANCE"); // the class itself is internal (not public)
        instance.setAccessible(true);
        Object self = instance.get(null);
        Method m = c.getDeclaredMethod(method, String.class);
        m.setAccessible(true);
        return (byte[]) m.invoke(self, path);
    }

    private static void expectSolar(String what, byte[] got, byte[] solar) {
        boolean ok = got != null && Arrays.equals(got, solar);
        RClient.LOG.info("[gametest] brand {}: solar={}", what, ok);
        if (!ok) throw new AssertionError(what + " still reads OneConfig's logo");
    }

    private void run(ClientGameTestContext ctx) {
        if (!Rconfig.present()) {
            RClient.LOG.info("[gametest] OneConfig not installed, skipping brand checks");
            return;
        }
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(60);
            ctx.waitFor(mc -> Rconfig.active(), 20 * 60);
            ctx.runOnClient(mc -> {
                try {
                    byte[] sun = resource(Rconfig.SOLAR_ICON_SVG);
                    byte[] mark = resource(Rconfig.LOGO.substring(1));
                    expectSolar("menu icon", read("org.polyfrost.design.ui.internal.components.IconResource", "bytes",
                            "/assets/oneconfig/brand/oneconfig-icon.svg"), sun);
                    expectSolar("menu wordmark", read("org.polyfrost.design.ui.internal.components.IconResource", "bytes",
                            "assets/oneconfig/brand/oneconfig.svg"), mark);
                    expectSolar("notification icon", read("org.polyfrost.oneconfig.api.notifications.v1.SvgMask",
                            "readResource", "/assets/oneconfig/brand/oneconfig-icon.svg"), sun);
                    expectSolar("hud icon", read("org.polyfrost.oneconfig.api.hud.v1.HudIcons", "readResource",
                            "/assets/oneconfig/brand/oneconfig-icon.svg"), sun);
                } catch (AssertionError e) {
                    throw e;
                } catch (Exception e) {
                    throw new AssertionError("could not read OneConfig's icons", e);
                }
            });
            String sprite = ctx.computeOnClient(mc -> {
                try {
                    var f = Class.forName("org.polyfrost.oneconfig.internal.compat.PauseMenuButton").getDeclaredField("sprite");
                    f.setAccessible(true);
                    return String.valueOf(f.get(null));
                } catch (Exception e) {
                    return "none: " + e;
                }
            });
            RClient.LOG.info("[gametest] brand pause button sprite: {}", sprite);
            if (!sprite.equals("rclient:pause_menu")) throw new AssertionError("pause button sprite is " + sprite);

            ctx.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
            ctx.waitTicks(20);
            ctx.takeScreenshot("brand-pause-menu");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
            ctx.waitTicks(40);
            ctx.takeScreenshot("brand-in-world");
            ctx.runOnClient(mc -> {
                try {
                    Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI").getMethod("open").invoke(null);
                } catch (Throwable e) { // the dev classpath may lack OneConfig's Skia
                    RClient.LOG.warn("[gametest] could not open Solar Settings: {}", e.toString());
                }
            });
            ctx.waitTicks(80);
            ctx.takeScreenshot("brand-solar-settings");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
        }
    }
}
