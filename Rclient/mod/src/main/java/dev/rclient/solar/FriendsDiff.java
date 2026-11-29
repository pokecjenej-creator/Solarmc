package dev.rclient.solar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Turns two friends states into the toasts to show (plain Java). */
public final class FriendsDiff {
    private FriendsDiff() {}

    /** followPrompt: the party leader moved to a server you can follow (party().server()). */
    public record Notice(String title, String text, boolean followPrompt) {}

    /**
     * @param before        the previous state, or null on the first sync (then one summary notice at most)
     * @param currentServer the normalized address you're on now, or null
     */
    public static List<Notice> diff(FriendsJson.State before, FriendsJson.State after, String myUuid, String currentServer) {
        List<Notice> out = new ArrayList<>();
        if (before == null) {
            List<String> parts = new ArrayList<>();
            int r = after.incoming().size(), i = after.invites().size();
            if (r > 0) parts.add(r + (r == 1 ? " friend request" : " friend requests"));
            if (i > 0) parts.add(i + (i == 1 ? " party invite" : " party invites"));
            if (!parts.isEmpty()) out.add(new Notice("Solar friends", String.join(" · ", parts), false));
            Notice follow = follow(null, after, myUuid, currentServer);
            if (follow != null) out.add(follow);
            return out;
        }
        Set<String> oldIncoming = uuids(before.incoming());
        for (FriendsJson.Request r : after.incoming()) {
            if (!oldIncoming.contains(r.uuid())) out.add(new Notice("Friend request", r.name() + " wants to be friends", false));
        }
        Set<String> oldOutgoing = uuids(before.outgoing());
        Set<String> oldFriends = new HashSet<>();
        for (FriendsJson.Friend f : before.friends()) oldFriends.add(f.uuid());
        for (FriendsJson.Friend f : after.friends()) {
            if (!oldFriends.contains(f.uuid()) && oldOutgoing.contains(f.uuid())) {
                out.add(new Notice("New friend", f.name() + " accepted your friend request", false));
            }
        }
        Set<Long> oldInvites = new HashSet<>();
        for (FriendsJson.Invite i : before.invites()) oldInvites.add(i.party());
        for (FriendsJson.Invite i : after.invites()) {
            if (!oldInvites.contains(i.party())) out.add(new Notice("Party invite", i.fromName() + " invited you to their party", false));
        }
        Notice follow = follow(before.party(), after, myUuid, currentServer);
        if (follow != null) out.add(follow);
        return out;
    }

    private static Notice follow(FriendsJson.Party old, FriendsJson.State after, String myUuid, String currentServer) {
        FriendsJson.Party p = after.party();
        if (p == null || p.server() == null || p.serverAt() == null || p.isLeader(myUuid)) return null;
        if (old != null && old.id() == p.id() && Objects.equals(old.serverAt(), p.serverAt())) return null;
        if (p.server().equals(currentServer)) return null;
        return new Notice("Party", p.leaderName() + " joined " + p.server(), true);
    }

    private static Set<String> uuids(List<FriendsJson.Request> list) {
        Set<String> s = new HashSet<>();
        for (FriendsJson.Request r : list) s.add(r.uuid());
        return s;
    }
}
