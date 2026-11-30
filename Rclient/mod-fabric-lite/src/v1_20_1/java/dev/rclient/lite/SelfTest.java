package dev.rclient.lite;

import dev.rclient.RClient;
import dev.rclient.cosmetic.CapeService;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Dev-only check (1.20.1), inert unless the game runs with -Drclient.selftest=true (gradlew runClient sets it): checks
 * the cape textures load, opens a creative world with the test cape (-Drclient.testCape), screenshots the player from
 * behind into run/&lt;mc&gt;/screenshots/ and closes the game.
 */
public final class SelfTest {
    private SelfTest() {}

    private static final boolean ON = Boolean.getBoolean("rclient.selftest");
    private static int ticks, worldAt = -1;
    private static boolean started;

    public static void tick(Minecraft mc) {
        if (!ON) return;
        ticks++;
        if (!started && ticks > 100) {
            started = true;
            RClient.LOG.info("[selftest] window title='{}'", mc.getWindow() == null ? "?" : "set");
            for (String cape : new String[]{"gold", "anim_rain"}) {
                String path = CapeService.texturePath(cape, 0);
                boolean ok = mc.getResourceManager().getResource(new ResourceLocation("rclient", path)).isPresent();
                RClient.LOG.info("[selftest] cape texture {} {}", path, ok ? "loads" : "MISSING");
            }
            shot(mc, "selftest-title.png");
            LevelSettings settings = new LevelSettings("solar-selftest", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("solar-selftest", settings, WorldOptions.defaultWithRandomSeed(),
                    WorldPresets::createNormalWorldDimensions);
        }
        if (started && worldAt < 0 && mc.player != null && mc.level != null) worldAt = ticks;
        if (worldAt >= 0 && ticks > worldAt + 60) {
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setXRot(0);
            if (mc.getSingleplayerServer() != null) {
                for (ServerLevel level : mc.getSingleplayerServer().getAllLevels()) level.setDayTime(6000);
            }
        }
        if (worldAt >= 0 && ticks == worldAt + 120) {
            RClient.LOG.info("[selftest] own cape={}", CapeService.capeFor(mc.player.getUUID()));
            shot(mc, "selftest-cape.png");
        }
        if (worldAt >= 0 && ticks == worldAt + 140) {
            RClient.LOG.info("[selftest] done");
            mc.stop();
        }
        if (ticks > 20 * 60 * 4) {
            RClient.LOG.warn("[selftest] timed out");
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> {});
    }
}
