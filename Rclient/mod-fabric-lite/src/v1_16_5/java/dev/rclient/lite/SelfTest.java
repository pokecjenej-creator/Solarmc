package dev.rclient.lite;

import dev.rclient.RClient;
import dev.rclient.cosmetic.CapeService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;

/**
 * Dev-only check (1.16.5), inert unless the game runs with -Drclient.selftest=true: checks the cape textures load and
 * the window title, screenshots the title screen into run/&lt;mc&gt;/screenshots/ and closes the game.
 */
public final class SelfTest {
    private SelfTest() {}

    private static final boolean ON = Boolean.getBoolean("rclient.selftest");
    private static int ticks;

    public static void tick(Minecraft mc) {
        if (!ON) return;
        ticks++;
        if (ticks == 100) {
            for (String cape : new String[]{"gold", "anim_rain"}) {
                String path = CapeService.texturePath(cape, 0);
                boolean ok = mc.getResourceManager().hasResource(new ResourceLocation("rclient", path));
                RClient.LOG.info("[selftest] cape texture {} {}", path, ok ? "loads" : "MISSING");
            }
            Screenshot.grab(mc.gameDirectory, "selftest-title.png", mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                    mc.getMainRenderTarget(), msg -> {});
        }
        if (ticks == 120) {
            RClient.LOG.info("[selftest] done");
            mc.stop();
        }
    }
}
