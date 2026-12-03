package dev.rclient.solar;

import dev.rclient.RClient;
import dev.rclient.compat.Toasts;
import dev.rclient.gui.solar.ChatScreen;
import dev.rclient.mods.SolarMods;
import net.minecraft.client.Minecraft;

import java.util.Objects;

/**
 * Solar Chat on the client, outside the Chat screen: the total unread count (for a badge) and "Name: message" toasts
 * for new direct messages. The count rides on the friends sync (every 20 s, see {@link Friends}), so this costs no
 * extra requests. The first answer after start or an account switch is only a baseline, so old messages never toast.
 */
public final class Chat {
    private Chat() {}

    private static final int MAX_TOASTS = 3, TOAST_CHARS = 60;

    private static volatile int unread;
    private static long seenId;
    private static String token;
    private static boolean baselined;

    /** Unread Solar Chat messages over all your chats (0 before the first answer). Any thread. */
    public static int unread() {
        return unread;
    }

    /** From the friends sync (HTTP thread); null when the reply had no chat part. */
    static void onSync(ChatJson.Summary s) {
        if (s == null) return;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> apply(s, true));
    }

    /** A fresh summary (also from the Chat screen, which never toasts). Client thread. */
    public static void apply(ChatJson.Summary s, boolean mayToast) {
        Minecraft mc = Minecraft.getInstance();
        String t = mc.getUser().getAccessToken();
        if (!Objects.equals(t, token)) { // account switched: start over
            token = t;
            baselined = false;
            seenId = 0;
        }
        unread = s.unread();
        boolean toast = mayToast && baselined && SolarMods.GLOBAL.chatToasts.get() && !(mc.screen instanceof ChatScreen);
        if (toast) {
            for (ChatJson.Message m : ChatJson.newDms(s, seenId, MAX_TOASTS)) {
                try {
                    Toasts.show("Solar Chat", shorten(m.name() + ": " + m.body()));
                } catch (Throwable e) {
                    RClient.LOG.warn("Couldn't show a chat toast: {}", e.toString());
                }
            }
        }
        seenId = Math.max(seenId, s.newestId());
        baselined = true;
    }

    /** The Chat screen counted the unread messages itself. */
    public static void setUnread(int n) {
        unread = Math.max(0, n);
    }

    static String shorten(String s) {
        return s.length() <= TOAST_CHARS ? s : s.substring(0, TOAST_CHARS - 1) + "…";
    }
}
