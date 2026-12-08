package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.gui.solar.SolarButton;
import dev.rclient.gui.solar.SolarTitleScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Screenshots the main menu intro (sun drops in, name pops in, buttons fly in) and a button's hover animation.
 * Run alone with -Prclient.gametestOnly=title.
 */
public class TitleIntroGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only != null && !only.isEmpty() && !only.equals("title")) return;
        ctx.waitFor(mc -> mc.getOverlay() == null, 20 * 60);
        ctx.runOnClient(mc -> {
            try {
                for (String f : new String[]{"introPlayed", "introStart"}) {
                    var field = SolarTitleScreen.class.getDeclaredField(f);
                    field.setAccessible(true);
                    if (field.getType() == boolean.class) field.setBoolean(null, false);
                    else field.setLong(null, 0L);
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        SolarTitleScreen.failed = false;
        ctx.getInput().setCursorPos(0, 0);
        ctx.setScreen(SolarTitleScreen::new);
        int done = 0;
        for (int at : new int[]{3, 8, 13, 20, 40}) {
            ctx.waitTicks(at - done);
            done = at;
            ctx.takeScreenshot("title-intro-" + at);
        }
        // hover the first menu button and catch the light sweeping across it
        double[] pos = ctx.computeOnClient(mc -> {
            double scale = mc.getWindow().getGuiScale();
            for (var child : mc.screen.children()) {
                if (child instanceof SolarButton b && b.getMessage().getString().equals("Singleplayer")) {
                    return new double[]{(b.getX() + 20) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
                }
            }
            throw new AssertionError("no Singleplayer button");
        });
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.waitTicks(4);
        ctx.takeScreenshot("title-hover-sweep");
        ctx.waitTicks(12);
        ctx.takeScreenshot("title-hover");
        RClient.LOG.info("[gametest] title intro screenshots taken");
        ctx.getInput().setCursorPos(0, 0);
        // game tests must end on the vanilla title screen
        SolarTitleScreen.failed = true;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
        SolarTitleScreen.failed = false;
    }
}
