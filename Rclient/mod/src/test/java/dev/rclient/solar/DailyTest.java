package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DailyTest {
    static final String SAMPLE = """
            {"day":"2026-11-28","resetAt":"2026-11-29T00:00:00.000Z","playMinutes":12,"coins":340,
             "login":{"streak":3,"claimedToday":false,"claimable":true,"needMinutes":0,"reward":20,
                      "rewards":[10,15,20,25,30,35,50]},
             "quests":[
               {"id":"play_30","name":"Play 30 minutes","description":"d1","goal":30,"coins":25,"progress":12,"done":false},
               {"id":"partner","name":"Join a partner server","description":"d2","goal":1,"coins":25,"progress":1,"done":true}],
             "claimed":20}""";

    @Test
    void parsesFullReply() {
        Json.Daily d = Json.parseDaily(SAMPLE);
        assertEquals("2026-11-28", d.day());
        assertEquals("2026-11-29T00:00:00.000Z", d.resetAt());
        assertEquals(12, d.playMinutes());
        assertEquals(340, d.coins());
        assertEquals(20, d.claimed());
        assertEquals(3, d.login().streak());
        assertTrue(d.login().claimable());
        assertFalse(d.login().claimedToday());
        assertEquals(20, d.login().reward());
        assertEquals(List.of(10, 15, 20, 25, 30, 35, 50), d.login().rewards());
        assertEquals(2, d.quests().size());
        Json.Quest q = d.quests().get(0);
        assertEquals("play_30", q.id());
        assertEquals(12, q.progress());
        assertEquals(30, q.goal());
        assertEquals(25, q.coins());
        assertFalse(q.done());
        assertTrue(d.quests().get(1).done());
    }

    @Test
    void missingFieldsDefault() {
        Json.Daily d = Json.parseDaily("{}");
        assertEquals("", d.day());
        assertEquals(0, d.coins());
        assertEquals(0, d.claimed());
        assertEquals(0, d.login().streak());
        assertFalse(d.login().claimable());
        assertTrue(d.login().rewards().isEmpty());
        assertTrue(d.quests().isEmpty());
    }

    @Test
    void parsesPinnedFeaturedServersOnly() {
        String body = """
                {"featured":[
                  {"id":1,"kind":"server","title":"A","value":"play.a.net:25565","pinned":true},
                  {"id":2,"kind":"modpack","title":"FO","value":"fabulously-optimized","pinned":true},
                  {"id":3,"kind":"server","title":"B","value":"b.org","pinned":false}]}""";
        assertEquals(List.of("play.a.net:25565"), Json.parsePartnerAddresses(body));
    }

    // ---- toasts ----

    private static Json.Daily daily(String day, boolean claimable, boolean claimedToday, boolean... done) {
        List<Json.Quest> quests = new java.util.ArrayList<>();
        String[] ids = {"play_30", "play_90", "partner"};
        for (int i = 0; i < done.length; i++) {
            quests.add(new Json.Quest(ids[i], "Quest " + ids[i], "", done[i] ? 1 : 0, 1, 10 + i, done[i]));
        }
        return new Json.Daily(day, "", 0, 0,
                new Json.Login(1, claimable, claimedToday, 0, 10, List.of()), quests, 0);
    }

    @Test
    void firstPollIsOnlyABaseline() {
        assertTrue(DailyWatcher.diff(null, daily("d1", true, false, true, true)).isEmpty());
    }

    @Test
    void toastsQuestsThatJustCompleted() {
        List<DailyWatcher.Note> t = DailyWatcher.diff(daily("d1", false, false, false, false), daily("d1", false, false, true, false));
        assertEquals(List.of(new DailyWatcher.Note("Quest complete!", "Quest play_30  +10 coins")), t);
        assertTrue(DailyWatcher.diff(daily("d1", false, false, true), daily("d1", false, false, true)).isEmpty());
    }

    @Test
    void toastsLoginRewardOnceWhenItUnlocks() {
        assertEquals(List.of(DailyWatcher.LOGIN_READY),
                DailyWatcher.diff(daily("d1", false, false), daily("d1", true, false)));
        assertTrue(DailyWatcher.diff(daily("d1", true, false), daily("d1", true, false)).isEmpty());
        // a new day that is already claimable (played across midnight)
        assertEquals(List.of(DailyWatcher.LOGIN_READY),
                DailyWatcher.diff(daily("d1", false, true), daily("d2", true, false)));
    }

    @Test
    void newDayDoesNotRepeatOldQuestToasts() {
        // yesterday's done quests reset to not done: nothing to show
        assertTrue(DailyWatcher.diff(daily("d1", false, true, true), daily("d2", false, false, false)).isEmpty());
        // but a quest already done on the new day's first poll is shown
        assertEquals(1, DailyWatcher.diff(daily("d1", false, true, false), daily("d2", false, false, true)).size());
    }

    // ---- partner servers ----

    @Test
    void partnerHostMatchesHostOrSubdomain() {
        List<String> partners = List.of("example.com", "Corruptedmc.lol:25565");
        assertEquals("example.com", PartnerPing.partnerHost("Play.Example.com:25565.", partners));
        assertEquals("example.com", PartnerPing.partnerHost("example.com", partners));
        assertEquals("corruptedmc.lol", PartnerPing.partnerHost("mc.corruptedmc.lol", partners));
        assertNull(PartnerPing.partnerHost("example.com.evil.net", partners));
        assertNull(PartnerPing.partnerHost("notexample.com", partners));
        assertNull(PartnerPing.partnerHost("", partners));
        assertNull(PartnerPing.partnerHost(null, partners));
    }
}
