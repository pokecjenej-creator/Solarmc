package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatJsonTest {
    static final String A = "0000000000000000000000000000000a";
    static final String B = "ffffffffffffffffffffffffffffffff";

    @Test
    void dmChannelIsSortedAndSymmetric() {
        assertEquals("dm:" + A + ":" + B, ChatJson.dmChannel(A, B));
        assertEquals("dm:" + A + ":" + B, ChatJson.dmChannel(B, A));
        // dashes and upper case are normalized like the server does
        assertEquals("dm:" + A + ":" + B, ChatJson.dmChannel("00000000-0000-0000-0000-00000000000A", B));
        assertNull(ChatJson.dmChannel(A, A));
        assertNull(ChatJson.dmChannel(A, "nope"));
        assertNull(ChatJson.dmChannel(null, B));
    }

    @Test
    void channelHelpers() {
        assertEquals("party:12", ChatJson.partyChannel(12));
        assertEquals("club:3", ChatJson.clubChannel(3));
        String dm = ChatJson.dmChannel(A, B);
        assertTrue(ChatJson.isDm(dm));
        assertFalse(ChatJson.isDm("party:1"));
        assertEquals(B, ChatJson.dmPartner(dm, A));
        assertEquals(A, ChatJson.dmPartner(dm, B));
        assertNull(ChatJson.dmPartner(dm, "11111111111111111111111111111111"));
        assertNull(ChatJson.dmPartner("party:1", A));
        assertEquals("", ChatJson.normalizeUuid("x"));
    }

    @Test
    void parsesChannels() {
        String body = """
                {"channels":[
                  {"channel":"party:12","kind":"party","title":"Party","with":null,"unread":2,
                   "last":{"id":40,"sender":"%s","name":"Bo","body":"gg","at":"2026-11-30T10:00:00.000Z"}},
                  {"channel":"club:3","kind":"club","title":"Sun Club","with":null,"unread":0,"last":null},
                  {"channel":"dm:%s:%s","kind":"dm","title":"Bo","with":"%s","unread":1,
                   "last":{"id":39,"sender":"%s","name":"Bo","body":"hi","at":"2026-11-30T09:00:00.000Z"}},
                  "junk"]}""".formatted(B, A, B, B, B);
        List<ChatJson.Channel> list = ChatJson.parseChannels(body);
        assertEquals(3, list.size());
        ChatJson.Channel party = list.get(0);
        assertEquals("party", party.kind());
        assertNull(party.with());
        assertEquals(2, party.unread());
        assertEquals("gg", party.last().body());
        assertEquals("party:12", party.last().channel());
        assertNull(list.get(1).last());
        assertEquals("Sun Club", list.get(1).title());
        assertTrue(list.get(2).isDm());
        assertEquals(B, list.get(2).with());
        assertEquals(39, list.get(2).last().id());
    }

    @Test
    void parsesHistory() {
        String body = """
                {"channel":"party:12","more":true,"messages":[
                  {"id":5,"sender":"%s","name":"Me","body":"one","at":"2026-11-30T10:00:00.000Z","mine":true},
                  {"id":7,"sender":"%s","name":"Bo","body":"two","at":"2026-11-30T10:01:00.000Z","mine":false}]}""".formatted(A, B);
        ChatJson.History h = ChatJson.parseHistory(body);
        assertEquals("party:12", h.channel());
        assertTrue(h.more());
        assertEquals(2, h.messages().size());
        assertTrue(h.messages().get(0).mine());
        assertFalse(h.messages().get(1).mine());
        assertEquals("party:12", h.messages().get(1).channel());
        assertEquals(7, h.newestId());
        assertEquals(0, ChatJson.parseHistory("{}").newestId());
    }

    @Test
    void parsesSummaryFromSyncAndUnread() {
        String sync = """
                {"me":{"uuid":"%s","name":"Me"},"friends":[],
                 "chat":{"unread":4,"recent":[
                   {"id":9,"channel":"dm:%s:%s","sender":"%s","name":"Bo","body":"yo","at":"2026-11-30T10:00:00.000Z"}]}}"""
                .formatted(A, A, B, B);
        ChatJson.Summary s = ChatJson.summaryOfSync(sync);
        assertNotNull(s);
        assertEquals(4, s.unread());
        assertEquals(9, s.newestId());
        assertEquals("Bo", s.recent().get(0).name());
        assertNull(ChatJson.summaryOfSync("{\"me\":{}}"));       // older server
        assertNull(ChatJson.summaryOfSync("{\"chat\":null}"));    // chat query failed
        assertNull(ChatJson.summaryOfSync("not json"));
        assertEquals(0, ChatJson.parseSummary("{}").unread());
        assertEquals(3, ChatJson.parseSummary("{\"unread\":3,\"recent\":[]}").unread());
    }

    @Test
    void newDmsAreOnlyUnseenOnesOldestFirst() {
        String dm = ChatJson.dmChannel(A, B);
        ChatJson.Summary s = new ChatJson.Summary(5, List.of(
                msg(14, dm), msg(13, "party:1"), msg(12, dm), msg(11, dm), msg(10, dm)));
        List<ChatJson.Message> n = ChatJson.newDms(s, 10, 3);
        assertEquals(List.of(11L, 12L, 14L), n.stream().map(ChatJson.Message::id).toList());
        assertEquals(List.of(12L, 14L), ChatJson.newDms(s, 10, 2).stream().map(ChatJson.Message::id).toList());
        assertTrue(ChatJson.newDms(s, 14, 3).isEmpty());
    }

    @Test
    void timeLabel() {
        ZoneId utc = ZoneId.of("UTC");
        long now = Instant.parse("2026-11-30T15:00:00Z").toEpochMilli();
        assertEquals("14:05", ChatJson.time("2026-11-30T14:05:00.000Z", now, utc));
        assertEquals("Nov 28 09:30", ChatJson.time("2026-11-28T09:30:00Z", now, utc));
        assertEquals("", ChatJson.time("", now, utc));
        assertEquals("", ChatJson.time("garbage", now, utc));
    }

    @Test
    void cleanMatchesServer() {
        assertEquals("red bold text", ChatJson.clean("  §ared §lbold§r text "));
        assertEquals("a b", ChatJson.clean("a\n\tb"));
        assertEquals("xy", ChatJson.clean("x\u0000‮y"));
        assertEquals("", ChatJson.clean(null));
    }

    private static ChatJson.Message msg(long id, String channel) {
        return new ChatJson.Message(id, channel, B, "Bo", "m" + id, "", false);
    }
}
