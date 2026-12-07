package dev.rclient.solar;

import com.google.gson.JsonObject;
import dev.rclient.RClient;
import dev.rclient.gui.solar.FriendsScreen;
import dev.rclient.gui.solar.SolarTitleScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * Solar friends and parties on the client: tells the Solar server where you play (see {@link Presence}) every 60 s
 * (5 s while the Friends screen is open), keeps the friends state it answers with, and shows toasts for new
 * requests, accepted requests, party invites and "the party leader joined a server". Everything network-related is
 * asynchronous; results are applied on the client thread.
 */
public final class Friends {
    private Friends() {}

    private static final long SLOW_MS = 60_000, FAST_MS = 10_000, ERROR_MS = 120_000;
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(6000L);

    private static FriendsJson.State state;
    private static String error;
    private static boolean inFlight, testMode;
    private static long lastSync;
    /** Answers can arrive out of order (a sync and an action at once): only apply ones newer than the last applied. */
    private static long seq, appliedSeq;
    private static boolean lastFailed;
    private static String token;
    /** The party leader's server we may follow (set by the last follow notice), or null. */
    private static String followServer;

    /** The latest state, or null before the first answer. */
    public static FriendsJson.State state() {
        return state;
    }

    /** The last error meant for the player, or null. */
    public static String error() {
        return error;
    }

    public static String followServer() {
        return followServer;
    }

    /** Game test: use this state, never call the server. */
    public static void testState(FriendsJson.State s) {
        testMode = true;
        state = s;
        error = null;
    }

    public static void tick(Minecraft mc) {
        if (testMode) return;
        String t = mc.getUser().getAccessToken();
        if (t == null || t.length() < 20) {
            state = null;
            error = "Sign in with a Minecraft account to use friends.";
            return;
        }
        if (!t.equals(token)) { // account switched: start over
            token = t;
            state = null;
            error = null;
            followServer = null;
            lastSync = 0;
            lastFailed = false;
        }
        long now = System.currentTimeMillis();
        long wait = lastFailed ? ERROR_MS : mc.screen instanceof FriendsScreen ? FAST_MS : SLOW_MS;
        if (inFlight || (lastSync != 0 && now - lastSync < wait)) return;
        lastSync = now;
        // until we know your "Hide my server" choice, don't send an address
        boolean hide = state == null || state.me().hideServer();
        Presence.Report r = report(mc, hide);
        JsonObject extra = new JsonObject();
        extra.addProperty("where", r.where());
        if (r.server() != null) extra.addProperty("server", r.server());
        // the launcher's Join friend starts this version for friends who join you (shown only with a public server)
        if (GAME_VERSION != null) extra.addProperty("version", GAME_VERSION);
        boolean first = state == null;
        send("friends_sync", extra, null);
        if (first) lastSync = now - wait + 2_000; // second sync soon, now with the address if you share it
    }

    /** This game's Minecraft version (1.21.11, 26.2 ...), from Fabric; null if it can't be read. */
    private static final String GAME_VERSION = FabricLoader.getInstance().getModContainer("minecraft")
            .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse(null);

    /** Runs a friends/party action; done gets null on success or the player-facing error. */
    public static void act(String action, JsonObject extra, Consumer<String> done) {
        if (testMode) {
            if (done != null) done.accept(null);
            return;
        }
        if (token == null) {
            if (done != null) done.accept("Sign in with a Minecraft account to use friends.");
            return;
        }
        send(action, extra, done);
    }

    private static void send(String action, JsonObject extra, Consumer<String> done) {
        inFlight = true;
        String t = token;
        long mine = ++seq;
        SolarApi.friends(action, t, extra).whenComplete((s, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                inFlight = false;
                if (!t.equals(token)) return; // answer for an account we left
                if (err != null) {
                    String msg = SolarApi.message(err);
                    if (action.equals("friends_sync")) {
                        lastFailed = true;
                        error = msg;
                    }
                    RClient.LOG.debug("Friends {} failed: {}", action, msg);
                    if (done != null) done.accept(msg);
                    return;
                }
                lastFailed = false;
                error = null;
                if (mine < appliedSeq) {
                    if (done != null) done.accept(null);
                    return;
                }
                appliedSeq = mine;
                apply(mc, s);
                if (done != null) done.accept(null);
            });
        });
    }

    private static void apply(Minecraft mc, FriendsJson.State s) {
        FriendsJson.State before = state;
        state = s;
        if (s.party() == null || s.party().isLeader(s.me().uuid())) followServer = null;
        for (FriendsDiff.Notice n : FriendsDiff.diff(before, s, s.me().uuid(), currentServer(mc))) {
            if (n.followPrompt()) {
                followServer = s.party().server();
                if (mc.level == null && (mc.screen instanceof SolarTitleScreen || mc.screen instanceof TitleScreen
                        || mc.screen instanceof FriendsScreen)) {
                    join(mc.screen, followServer, n.text());
                    continue;
                }
                toast(mc, n.title(), n.text() + " · Esc > Friends to follow");
            } else {
                toast(mc, n.title(), n.text());
            }
        }
    }

    public static void toast(Minecraft mc, String title, String text) {
        try {
            //? if >=26.2 {
            /*var toasts = mc.gui.toastManager();
            *///?} elif >=1.21.2 {
            var toasts = mc.getToastManager();
            //?} else {
            /*var toasts = mc.getToasts();
            *///?}
            SystemToast.add(toasts, TOAST, Component.literal(title), Component.literal(text));
        } catch (Throwable e) {
            RClient.LOG.warn("Couldn't show a friends toast: {}", e.toString());
        }
    }

    /** Where you are right now, for the friends sync. */
    static Presence.Report report(Minecraft mc, boolean hide) {
        if (mc.level == null || mc.player == null) return new Presence.Report("menu", null);
        ServerData sd = mc.getCurrentServer();
        boolean realms = sd != null && sd.isRealm();
        return Presence.classify(mc.hasSingleplayerServer(), realms, sd == null ? null : sd.ip, hide);
    }

    /** The normalized address of the multiplayer server you're on, or null. */
    public static String currentServer(Minecraft mc) {
        ServerData sd = mc.getCurrentServer();
        if (mc.level == null || sd == null || mc.hasSingleplayerServer()) return null;
        return Presence.normalize(sd.ip);
    }

    /** Join a friend's (or the party leader's) server; asks first, since it leaves the world or menu you're in. */
    public static void join(Screen parent, String address, String reason) {
        Minecraft mc = Minecraft.getInstance();
        String text = mc.level != null ? "You'll leave the world you're in now." : "Connect to " + address + "?";
        Component title = Component.literal(reason != null ? reason : "Join " + address + "?");
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                if (address.equals(followServer)) followServer = null;
                connect(mc, address);
            } else {
                mc.setScreen(parent);
            }
        }, title, Component.literal(text), Component.literal("Join"), Component.literal("Cancel")));
    }

    private static void connect(Minecraft mc, String address) {
        if (mc.level != null) {
            //? if >=1.21.6 {
            /*mc.disconnectWithProgressScreen();
            *///?} else {
            mc.level.disconnect();
            mc.disconnect();
            //?}
        }
        ServerData data = new ServerData(address, address, ServerData.Type.OTHER);
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), data, false, null);
    }
}
