package dev.rclient.gametest;

import dev.rclient.RClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * Dev-only (not shipped): the Solar connecting / disconnected / saving screens. Joins an address that never answers
 * (connecting screen, then Cancel), then a closed local port (disconnected screen with the reason), and shows the
 * "Saving world" and progress screens. Screenshots: connect-*.
 */
public class ConnectionScreensGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("connect")) run(ctx);
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(TitleScreen::new);
        ctx.waitForScreen(TitleScreen.class);
    }

    private static void run(ClientGameTestContext ctx) {
        // an address that never answers: the connecting screen stays up
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("10.255.255.1:25565"),
                new ServerData("Solar Test Server", "10.255.255.1:25565", ServerData.Type.OTHER), false, null));
        ctx.waitTicks(30);
        if (!ctx.computeOnClient(mc -> mc.screen instanceof ConnectScreen)) throw new AssertionError("the connecting screen is not shown");
        ctx.takeScreenshot("connect-connecting");
        // its Cancel button still works (clicked where it is drawn)
        int[] cancel = ctx.computeOnClient(mc -> {
            double scale = mc.getWindow().getGuiScale();
            for (var c : mc.screen.children()) if (c instanceof AbstractButton b)
                return new int[] {(int) ((b.getX() + b.getWidth() / 2.0) * scale), (int) ((b.getY() + b.getHeight() / 2.0) * scale)};
            throw new AssertionError("the connecting screen has no Cancel button");
        });
        ctx.getInput().setCursorPos(cancel[0], cancel[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(10);
        String after = ctx.computeOnClient(mc -> mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        if (ctx.computeOnClient(mc -> mc.screen instanceof ConnectScreen)) throw new AssertionError("Cancel did not leave the connecting screen");
        RClient.LOG.info("[gametest] connect: Cancel went to {}", after);

        // a closed port: the disconnected screen, with the reason
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:1"),
                new ServerData("Closed Server", "127.0.0.1:1", ServerData.Type.OTHER), false, null));
        ctx.waitFor(mc -> mc.screen instanceof DisconnectedScreen, 400);
        ctx.waitTicks(20);
        ctx.takeScreenshot("connect-disconnected");

        ctx.setScreen(() -> new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        ctx.waitTicks(20);
        ctx.takeScreenshot("connect-saving");

        ctx.setScreen(() -> {
            ProgressScreen p = new ProgressScreen(false);
            p.progressStart(Component.literal("Loading world"));
            p.progressStage(Component.literal("Preparing spawn area"));
            return p;
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("connect-progress");
        RClient.LOG.info("[gametest] connection screens: all shown");
    }
}
