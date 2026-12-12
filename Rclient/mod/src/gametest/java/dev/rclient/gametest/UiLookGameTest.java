package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.gui.solar.ChatScreen;
import dev.rclient.solar.ChatJson;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only: screenshots of the Solar chat (friends, a club, the party) filled with sample messages and of Solar
 * Settings, to look at the screens' design. Nothing is sent: the chat's server calls are replaced.
 * Run alone with -Prclient.gametestOnly=ui; pictures land in run/screenshots.
 */
public class UiLookGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("ui")) run(ctx);
    }

    /** The chat screen with sample data and no network. */
    public static final class SampleChat extends ChatScreen {
        public SampleChat() { super(null); }
        @Override protected String token() { return "sample-token-for-the-ui-game-test"; }
        @Override protected void loadChannels() {}
        @Override protected void loadHistory() {}
        @Override protected void markRead(long newest) {}
        @Override public void tick() {}

        void fill() throws Exception {
            String now = Instant.now().toString();
            ChatJson.Message last = new ChatJson.Message(9, "dm:1", "b", "VETRIXX", "see you at spawn", now, false);
            List<ChatJson.Channel> ch = List.of(
                    new ChatJson.Channel("dm:1", "dm", "VETRIXX", "b", 0, last),
                    new ChatJson.Channel("club:7", "club", "Sunrise Builders", null, 3,
                            new ChatJson.Message(5, "club:7", "c", "Wexro", "who is online tonight?", now, false)),
                    new ChatJson.Channel("party:2", "party", "Party", null, 1,
                            new ChatJson.Message(6, "party:2", "d", "Mia", "ready!", now, false)),
                    new ChatJson.Channel("dm:3", "dm", "Kuba", "e", 0,
                            new ChatJson.Message(4, "dm:3", "e", "Kuba", "gg", now, false)));
            List<ChatJson.Message> msgs = new ArrayList<>(List.of(
                    new ChatJson.Message(1, "dm:1", "b", "VETRIXX", "hey! did you see the new Christmas capes in the store?", now, false),
                    new ChatJson.Message(2, "dm:1", "a", "LilReaper6", "yes, the fireplace one is so good", now, true),
                    new ChatJson.Message(3, "dm:1", "a", "LilReaper6", "want to try the gift swap emote? stand next to me and play it at the same time", now, true),
                    new ChatJson.Message(7, "dm:1", "b", "VETRIXX", "omg it works, we swapped presents", now, false),
                    new ChatJson.Message(9, "dm:1", "b", "VETRIXX", "see you at spawn", now, false)));
            set("channels", ch);
            set("selected", "dm:1");
            set("history", new ChatJson.History("dm:1", false, msgs));
            @SuppressWarnings("unchecked") List<ChatJson.Message> m = (List<ChatJson.Message>) get("messages");
            m.clear();
            m.addAll(msgs);
        }

        private void set(String name, Object value) throws Exception {
            Field f = ChatScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(this, value);
        }

        private Object get(String name) throws Exception {
            Field f = ChatScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(this);
        }
    }

    private void run(ClientGameTestContext ctx) {
        ctx.waitTicks(40);
        ctx.setScreen(() -> {
            SampleChat s = new SampleChat();
            try {
                s.fill();
            } catch (Exception e) {
                throw new AssertionError("could not fill the sample chat", e);
            }
            return s;
        });
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> mc.setScreen(mc.screen)); // rebuild the widgets now that there are channels
        ctx.waitTicks(20);
        ctx.takeScreenshot("ui-chat");
        RClient.LOG.info("[gametest] ui chat screenshot taken");
        ctx.setScreen(() -> new dev.rclient.gui.solar.SolarSettingsScreen(null, null));
        ctx.waitTicks(40);
        ctx.takeScreenshot("ui-solar-settings");
        ctx.runOnClient(mc -> { // the "New" chip: this release's mods
            try {
                Field f = mc.screen.getClass().getDeclaredField("filter");
                f.setAccessible(true);
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object v = Enum.valueOf((Class) f.getType(), "NEW");
                f.set(mc.screen, v);
                mc.setScreen(mc.screen);
            } catch (Exception e) {
                throw new AssertionError("could not pick the New filter", e);
            }
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("ui-solar-settings-new");
        ctx.runOnClient(mc -> { // scrolled to the end, where this release's mods are
            try {
                Field f = mc.screen.getClass().getDeclaredField("scroll");
                f.setAccessible(true);
                f.setInt(mc.screen, 10_000); // clamped to the last row when the page is rebuilt
                mc.setScreen(mc.screen);
                mc.setScreen(mc.screen); // and drawn there
            } catch (Exception e) {
                throw new AssertionError("could not scroll the mods page", e);
            }
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("ui-solar-settings-new-end");
        ctx.setScreen(() -> null);
    }
}
