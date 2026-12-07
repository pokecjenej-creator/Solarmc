package dev.rclient.gametest;

import dev.rclient.RClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Screenshots the Solar launch animation at several moments: a resource reload shows the same loading overlay as
 * the game start. Run alone with -Prclient.gametestOnly=launch.
 */
public class LaunchAnimationGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only != null && !only.isEmpty() && !only.equals("launch")) return;
        ctx.runOnClient(mc -> mc.reloadResourcePacks());
        int[] at = {2, 8, 16, 30, 50};
        int done = 0;
        for (int i = 0; i < at.length; i++) {
            ctx.waitTicks(at[i] - done);
            done = at[i];
            boolean shown = ctx.computeOnClient(mc -> mc.getOverlay() != null);
            RClient.LOG.info("[gametest] launch animation tick {}: overlay={}", at[i], shown);
            ctx.takeScreenshot("launch-" + at[i]);
        }
        ctx.waitFor(mc -> mc.getOverlay() == null, 20 * 60);
    }
}
