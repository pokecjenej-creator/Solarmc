package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.solar.PartnerRows;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.multiplayer.SolarPartnersHeader;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Solar partner servers on the Multiplayer screen (-Drclient.testFeatured gives two partners). Checks the header and
 * partner rows sit above the saved servers, that Edit/Delete are off for partners, that Shift+Down on a saved server
 * moves exactly that server, that partners can't move, and that servers.dat never contains a partner.
 */
public class FeaturedServersGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            ServerList saved = new ServerList(mc);
            saved.load();
            while (saved.size() > 0) saved.remove(saved.get(0));
            saved.add(new ServerData("Saved A", "a.invalid", ServerData.Type.OTHER), false);
            saved.add(new ServerData("Saved B", "b.invalid", ServerData.Type.OTHER), false);
            saved.save();
        });
        ctx.setScreen(() -> new JoinMultiplayerScreen(new TitleScreen()));
        ctx.waitFor(mc -> list(mc) != null && list(mc).children().size() >= 6, 20 * 20);
        ctx.waitTicks(10);
        ctx.takeScreenshot("multiplayer-featured");

        // below 1.21.9 vanilla reads Shift from the keyboard, not from the key event, so hold it for real
        ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        ctx.runOnClient(mc -> {
            List<ServerSelectionList.Entry> rows = list(mc).children();
            check(rows.get(0) instanceof SolarPartnersHeader, "row 0 is the Solar header");
            check(PartnerRows.isPartner(rows.get(1)) && PartnerRows.isPartner(rows.get(2)), "rows 1-2 are partners");
            check("Saved A".equals(name(rows.get(3))) && "Saved B".equals(name(rows.get(4))), "saved servers follow the partners");

            list(mc).setSelected(rows.get(1));
            check(!button(mc, "editButton").active && !button(mc, "deleteButton").active, "Edit/Delete off for a partner");
            list(mc).setSelected(rows.get(3));
            check(button(mc, "editButton").active && button(mc, "deleteButton").active, "Edit/Delete on for a saved server");

            // Shift+Down on a partner: nothing moves
            shiftDown(rows.get(1));
            ServerList servers = ((JoinMultiplayerScreen) mc.screen).getServers();
            check(servers.size() == 2 && "Saved A".equals(servers.get(0).name), "partner can't move or enter the saved list");

            // Shift+Down on Saved A: A and B swap, partners stay on top
            list(mc).setSelected(rows.get(3));
            shiftDown(list(mc).children().get(3));
            check("Saved B".equals(servers.get(0).name) && "Saved A".equals(servers.get(1).name), "Saved A moved below Saved B");
            List<ServerSelectionList.Entry> after = list(mc).children();
            check(PartnerRows.isPartner(after.get(1)) && "Saved B".equals(name(after.get(3))) && "Saved A".equals(name(after.get(4))),
                    "rows follow the move");
        });
        ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        ctx.waitTicks(5);
        ctx.takeScreenshot("multiplayer-featured-moved");

        dev.rclient.gui.solar.SolarTitleScreen.failed = true; // end on the vanilla title screen, as the gametest runner requires
        ctx.setScreen(TitleScreen::new);
        ctx.waitForScreen(TitleScreen.class);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            ServerList disk = new ServerList(mc);
            disk.load();
            check(disk.size() == 2 && "Saved B".equals(disk.get(0).name) && "Saved A".equals(disk.get(1).name), "servers.dat has only the saved servers");
            for (int i = 0; i < disk.size(); i++) check(!disk.get(i).name.contains("\u2605"), "no partner in servers.dat");
        });
        RClient.LOG.info("[gametest] featured servers: all checks passed");
    }

    private static ServerSelectionList list(Minecraft mc) {
        return mc.screen instanceof JoinMultiplayerScreen s ? ((dev.rclient.mixin.JoinMultiplayerScreenAccessor) s).rclient$list() : null;
    }

    private static String name(ServerSelectionList.Entry e) {
        return e instanceof ServerSelectionList.OnlineServerEntry o ? o.getServerData().name : null;
    }

    /** Shift+Down on a row; keyPressed takes a KeyEvent from 1.21.9 and (key, scancode, modifiers) before. */
    private static void shiftDown(ServerSelectionList.Entry row) {
        try {
            Class<?> keyEvent;
            try {
                keyEvent = Class.forName("net.minecraft.client.input.KeyEvent");
            } catch (ClassNotFoundException old) {
                row.getClass().getMethod("keyPressed", int.class, int.class, int.class)
                        .invoke(row, GLFW.GLFW_KEY_DOWN, 0, GLFW.GLFW_MOD_SHIFT);
                return;
            }
            Object event = keyEvent.getConstructor(int.class, int.class, int.class).newInstance(GLFW.GLFW_KEY_DOWN, 0, GLFW.GLFW_MOD_SHIFT);
            row.getClass().getMethod("keyPressed", keyEvent).invoke(row, event);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Button button(Minecraft mc, String field) {
        try {
            java.lang.reflect.Field f = JoinMultiplayerScreen.class.getDeclaredField(field);
            f.setAccessible(true);
            return (Button) f.get(mc.screen);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("featured servers: " + what);
        RClient.LOG.info("[gametest] featured servers ok: {}", what);
    }
}
