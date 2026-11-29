package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FriendsDiffTest {
    private static final String ME = "aaaa";

    private static FriendsJson.State state(List<FriendsJson.Friend> friends, List<FriendsJson.Request> incoming,
                                           List<FriendsJson.Request> outgoing, FriendsJson.Party party,
                                           List<FriendsJson.Invite> invites) {
        return new FriendsJson.State(new FriendsJson.Me(ME, "Me", false), friends, incoming, outgoing, party, invites);
    }

    private static FriendsJson.State empty() {
        return state(List.of(), List.of(), List.of(), null, List.of());
    }

    private static FriendsJson.Request req(String uuid, String name) {
        return new FriendsJson.Request(uuid, name, "2026-11-28T10:00:00Z");
    }

    private static FriendsJson.Party party(String leader, String server, String at) {
        return new FriendsJson.Party(3, leader, server, at,
                List.of(new FriendsJson.Member(leader, "Lead", true), new FriendsJson.Member(ME, "Me", true)), List.of());
    }

    @Test
    void newIncomingRequestToasts() {
        var notices = FriendsDiff.diff(empty(), state(List.of(), List.of(req("c", "Cy")), List.of(), null, List.of()), ME, null);
        assertEquals(1, notices.size());
        assertEquals("Friend request", notices.get(0).title());
        assertEquals("Cy wants to be friends", notices.get(0).text());
        assertFalse(notices.get(0).followPrompt());
    }

    @Test
    void acceptedRequestToasts() {
        var before = state(List.of(), List.of(), List.of(req("d", "Di")), null, List.of());
        var after = state(List.of(new FriendsJson.Friend("d", "Di", true, "menu", null, null)), List.of(), List.of(), null, List.of());
        var notices = FriendsDiff.diff(before, after, ME, null);
        assertEquals(1, notices.size());
        assertEquals("Di accepted your friend request", notices.get(0).text());
    }

    @Test
    void newInviteToasts() {
        var after = state(List.of(), List.of(), List.of(), null,
                List.of(new FriendsJson.Invite(7, "b", "Bo", "2026-11-28T10:00:00Z")));
        var notices = FriendsDiff.diff(empty(), after, ME, null);
        assertEquals(1, notices.size());
        assertEquals("Party invite", notices.get(0).title());
        assertEquals("Bo invited you to their party", notices.get(0).text());
    }

    @Test
    void leaderMovedPromptsFollow() {
        var before = state(List.of(), List.of(), List.of(), party("lead", "a.net", "2026-11-28T10:00:00Z"), List.of());
        var after = state(List.of(), List.of(), List.of(), party("lead", "b.net", "2026-11-28T10:05:00Z"), List.of());
        var notices = FriendsDiff.diff(before, after, ME, "a.net");
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).followPrompt());
        assertEquals("Lead joined b.net", notices.get(0).text());
        // already there: nothing
        assertTrue(FriendsDiff.diff(before, after, ME, "b.net").isEmpty());
        // the leader themself: nothing
        var leaderBefore = state(List.of(), List.of(), List.of(), party(ME, "a.net", "2026-11-28T10:00:00Z"), List.of());
        var leaderAfter = state(List.of(), List.of(), List.of(), party(ME, "b.net", "2026-11-28T10:05:00Z"), List.of());
        assertTrue(FriendsDiff.diff(leaderBefore, leaderAfter, ME, null).isEmpty());
        // same move seen twice: one prompt only
        assertTrue(FriendsDiff.diff(after, after, ME, "a.net").isEmpty());
    }

    @Test
    void joiningAPartyWhoseLeaderIsAlreadyOnAServerPrompts() {
        var after = state(List.of(), List.of(), List.of(), party("lead", "b.net", "2026-11-28T10:05:00Z"), List.of());
        var notices = FriendsDiff.diff(empty(), after, ME, null);
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).followPrompt());
    }

    @Test
    void firstSyncSummary() {
        var after = state(List.of(), List.of(req("c", "Cy"), req("e", "Ed")), List.of(), null,
                List.of(new FriendsJson.Invite(7, "b", "Bo", "2026-11-28T10:00:00Z")));
        var notices = FriendsDiff.diff(null, after, ME, null);
        assertEquals(1, notices.size());
        assertEquals("Solar friends", notices.get(0).title());
        assertEquals("2 friend requests · 1 party invite", notices.get(0).text());
        assertTrue(FriendsDiff.diff(null, empty(), ME, null).isEmpty());
        assertEquals("1 friend request", FriendsDiff.diff(null,
                state(List.of(), List.of(req("c", "Cy")), List.of(), null, List.of()), ME, null).get(0).text());
    }
}
