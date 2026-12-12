package dev.rclient;

import dev.rclient.cosmetic.CapeManager;
import dev.rclient.cosmetic.CosmeticLayer;
import dev.rclient.oneconfig.Rconfig;
import dev.rclient.solar.Validation;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Solar Client (internal id "rclient"): branding (loading screen, title screen, window title), capes, and the
 * "SolarConfig" skin for
 * OneConfig. Right Shift opens SolarConfig, where the built-in Solar mods (HUD widgets, custom crosshair, zoom, ...)
 * are cards next to the other mods; more HUD and mods come from the
 * launcher's OneClient bundles (VanillaHUD, EvergreenHUD, PolyCrosshair, PolySprint, ...).
 */
public class RClient implements ClientModInitializer {
    public static final String NAME = "Solar Client";
    public static final String VERSION = "1.2.0";
    public static final String OWNER = "LilReaper6";
    public static final Logger LOG = LoggerFactory.getLogger("Solar Client");

    /** The address of the server we last validated for, to avoid re-fetching on every tick. */
    private static String lastValidatedServer;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        CosmeticLayer.register(); // Cosmetics Store hats, auras and boots as 3D models on players
        dev.rclient.emote.EmoteKey.register(); // emote wheel (B)
        dev.rclient.clips.Clips.init(); // instant-replay clips (F8), off until turned on in Solar > Clips
        dev.rclient.mods.SolarMods.init(); // built-in Solar mods (Coordinates, Crosshair, ...) and their HUD
        dev.rclient.gui.ScreenTransitions.init(); // one menu opening another settles in smoothly instead of cutting
        dev.rclient.crash.CrashWatcher.init(); // opt-in crash reports: asks once after a crash, sends nothing by default
        dev.rclient.solar.ValidationPacket.init(); // respond to Minecraft server validation key requests
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dev.rclient.perf.FpsRecorder.stopping());
        LOG.info("{} {} loaded (by {})", NAME, VERSION, OWNER);
    }

    private void tick(Minecraft mc) {
        dev.rclient.solar.Friends.tick(mc); // friends: where you play (never LAN/private addresses), requests, parties
        dev.rclient.solar.EventPing.tick(mc); // Corrupted Universe event playtime (only event servers are reported)
        dev.rclient.solar.PartnerPing.tick(mc); // "join a partner server" quest (only partner servers are reported)
        dev.rclient.solar.DailyWatcher.tick(mc); // daily rewards toasts
        dev.rclient.solar.GiftWatcher.tick(mc); // "Steve sent you Aurora!" toasts for gifts from friends
        CapeManager.tick();   // also ticks while disconnected so the cache is cleared on leaving a server
        Rconfig.tick();       // applies the SolarConfig skin as soon as OneConfig is ready (also on the title screen)
        dev.rclient.emote.EmoteKey.tick(mc);
        dev.rclient.emote.Emotes.tick(mc);
        dev.rclient.clips.Clips.tick(mc);
        dev.rclient.crash.CrashWatcher.tick(mc);

        // Solar Client attestation: obtain a validation key when the player joins a server.
        ServerData server = mc.getCurrentServer();
        String addr = server == null ? null : server.ip;
        if (mc.player != null && mc.getConnection() != null && !mc.isLocalServer() && addr != null && !addr.equals(lastValidatedServer)) {
            lastValidatedServer = addr;
            Validation.onJoinServer(mc);
        }
        if (mc.player == null || mc.getConnection() == null || mc.isLocalServer()) {
            lastValidatedServer = null;
        }
        dev.rclient.perf.FpsRecorder.tick(mc); // FPS summary per visit, shown by the launcher after the game
    }
}
