package dev.rclient.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.RClient;
import dev.rclient.oneconfig.Rconfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only check (not shipped), needs OneConfig + its bundle mods in devmods/: waits for the RConfig skin, presses
 * Right Shift and checks that OneConfig opens, then screenshots the RConfig main menu, a mod's settings page and the
 * HUD editor. Also screenshots the player from behind with the test cape (-Drclient.testCape).
 */
public class RconfigGameTest implements FabricClientGameTest {
    private static final String UI = "org.polyfrost.oneconfig.api.ui.v1.OneConfigUI";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
        ctx.waitTicks(40);
        ctx.takeScreenshot("title-screen");
        // A resource reload shows the Solar Client loading screen.
        ctx.runOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitTicks(4);
        ctx.takeScreenshot("loading-screen");
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
        ctx.waitTicks(20);
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(100);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(30);
            ctx.takeScreenshot("cape-back");
            cosmetics(ctx);
            badge(ctx, sp);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));

            if (!Rconfig.present()) {
                RClient.LOG.info("[gametest] OneConfig not installed, skipping RConfig checks");
                return;
            }
            ctx.waitFor(mc -> Rconfig.active(), 20 * 60);
            RClient.LOG.info("[gametest] RConfig active={}, Mod Menu name='{}', keybind title='{}'", Rconfig.active(),
                    I18n.get("modmenu.nameTranslation.oneconfig"), I18n.get("oneconfig.preferences.keybind.title"));
            List<String> pages = ctx.computeOnClient(mc -> pageIds());
            RClient.LOG.info("[gametest] OneConfig pages: {}", String.join(", ", pages));

            // Right Shift should open OneConfig (its own default key; Rclient registers no Right Shift binding).
            ctx.getInput().holdKey(InputConstants.KEY_RSHIFT);
            ctx.waitTicks(3);
            ctx.getInput().releaseKey(InputConstants.KEY_RSHIFT);
            ctx.waitTicks(60);
            String screen = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName());
            RClient.LOG.info("[gametest] Right Shift opened: {}", screen);
            ctx.takeScreenshot("rconfig-menu-right-shift");
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);

            open(ctx, null, "rconfig-menu");
            // A mod's settings page and the HUD editor, opened by clicking like a user would
            // (positions in the 854x480 test window: PolyCrosshair card, then "Edit HUD" in the sidebar).
            // Themes page (testers reported lag): measure FPS on the Mods page vs the Themes page.
            open(ctx, null, null);
            ctx.waitTicks(100);
            int fpsMods = ctx.computeOnClient(mc -> mc.getFps());
            ctx.getInput().setCursorPos(95, 197);
            ctx.waitTicks(5);
            ctx.getInput().pressMouse(0);
            ctx.waitTicks(200);
            int fpsThemes = ctx.computeOnClient(mc -> mc.getFps());
            RClient.LOG.info("[gametest] FPS mods page={} themes page={}", fpsMods, fpsThemes);
            ctx.takeScreenshot("rconfig-themes");
            ctx.setScreen(() -> null);
            ctx.waitTicks(10);

            clickInMenu(ctx, 425, 150, "rconfig-mod-settings");
            clickInMenu(ctx, 95, 375, "rconfig-hud-editor");
        }
    }

    /** Cosmetics Store 3D models on your own player (dev overrides -Drclient.testHat/testAura/testBoots). */
    private static void cosmetics(ClientGameTestContext ctx) {
        String[][] sets = {
                {"halo_sun", "aura_sparks", "boots_cloud"},
                {"halo_frost", "aura_enchant", "boots_flame"},
                {"crown_flame", "aura_cherry", "boots_snow"},
                {"crown_star", "", ""},
        };
        for (String[] set : sets) {
            System.setProperty("rclient.testHat", set[0]);
            System.setProperty("rclient.testAura", set[1]);
            System.setProperty("rclient.testBoots", set[2]);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(15);
            ctx.takeScreenshot("cosmetic-" + set[0] + "-front");
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(15);
            ctx.takeScreenshot("cosmetic-" + set[0] + "-back");
        }
        // first person: your own hat/aura must not be in view
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        ctx.waitTicks(10);
        ctx.takeScreenshot("cosmetic-first-person");
        System.clearProperty("rclient.testHat");
        System.clearProperty("rclient.testAura");
        System.clearProperty("rclient.testBoots");
    }

    /**
     * Solar badge: a client-side fake player ("SolarFriend", marked Solar via -Drclient.testSolar) in front of the camera
     * shows it on the name tag; a list-slot objective makes the tab list draw in singleplayer, where your own entry
     * (you always use Solar Client) shows it.
     */
    private static void badge(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        java.util.UUID friend = java.util.UUID.fromString("5017a400-0000-4000-8000-00000000beef");
        System.setProperty("rclient.testSolar", friend.toString());
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            var rp = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(friend, "SolarFriend"));
            var look = mc.player.getLookAngle();
            rp.setId(-4242);
            rp.setPos(mc.player.getX() + look.x * 4, mc.player.getY(), mc.player.getZ() + look.z * 4);
            rp.setYRot(mc.player.getYRot() + 180);
            rp.yHeadRot = rp.getYRot();
            rp.yBodyRot = rp.getYRot();
            mc.level.addEntity(rp);
            RClient.LOG.info("[gametest] friend display name: '{}'", rp.getDisplayName().getString());
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("badge-nametag");

        sp.getServer().runCommand("scoreboard objectives add rclienttest dummy");
        sp.getServer().runCommand("scoreboard objectives setdisplay list rclienttest");
        ctx.waitTicks(10);
        ctx.getInput().holdKey(InputConstants.KEY_TAB);
        ctx.waitTicks(10);
        String tabName = ctx.computeOnClient(mc ->
                mc.gui.getTabList().getNameForDisplay(mc.getConnection().getPlayerInfo(mc.player.getUUID())).getString());
        RClient.LOG.info("[gametest] own tab list name: '{}'", tabName);
        ctx.takeScreenshot("badge-tablist");
        ctx.getInput().releaseKey(InputConstants.KEY_TAB);
        sp.getServer().runCommand("scoreboard objectives remove rclienttest");
        ctx.runOnClient(mc -> mc.level.removeEntity(-4242, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED));
        System.clearProperty("rclient.testSolar");
        ctx.waitTicks(5);
    }

    private static void clickInMenu(ClientGameTestContext ctx, double x, double y, String shot) {
        open(ctx, null, null);
        ctx.getInput().setCursorPos(x, y);
        ctx.waitTicks(5);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(60);
        RClient.LOG.info("[gametest] after click at {},{}: {}", x, y,
                ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getName()));
        ctx.takeScreenshot(shot);
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

    private static void open(ClientGameTestContext ctx, String target, String shot) {
        ctx.runOnClient(mc -> {
            try {
                Class<?> ui = Class.forName(UI);
                if (target == null) {
                    ui.getMethod("open").invoke(null);
                } else if (target.equals("hudeditor")) {
                    Object route = Class.forName("org.polyfrost.oneconfig.internal.ui.shell.HudEditorRoute").getField("INSTANCE").get(null);
                    ui.getMethod("open", Object.class).invoke(null, route);
                } else if (target.startsWith("modconfig:")) {
                    Class<?> dest = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.OneConfigDestination");
                    Class<?> tgt = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.ModConfigTarget");
                    Object t = tgt.getConstructor(String.class, String.class).newInstance(target.substring(10), null);
                    Object d = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.OneConfigDestination$ModConfig").getConstructor(tgt).newInstance(t);
                    ui.getMethod("open", dest).invoke(null, d);
                } else {
                    ui.getMethod("open", String.class).invoke(null, target);
                }
            } catch (Throwable t) {
                RClient.LOG.warn("[gametest] could not open {}: {}", target, t.toString());
            }
        });
        ctx.waitTicks(80);
        if (shot == null) return;
        ctx.takeScreenshot(shot);
        ctx.setScreen(() -> null);
        ctx.waitTicks(10);
    }

    private static List<String> pageIds() {
        List<String> ids = new ArrayList<>();
        try {
            Class<?> pages = Class.forName("org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPages");
            for (Object p : (List<?>) pages.getMethod("all").invoke(null)) {
                try { ids.add(String.valueOf(p.getClass().getMethod("getId").invoke(p))); }
                catch (Throwable t) { ids.add(p.toString()); }
            }
        } catch (Throwable t) {
            ids.add("? " + t);
        }
        return ids;
    }
}
