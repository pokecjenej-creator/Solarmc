package dev.rclient.emote;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Emotes for two. A duo emote ("duo_gift") is an invitation: you hold out a gift, a hand, open arms... When a player
 * close to you plays the same duo emote, both of you switch to the together animation ("duo_gift_go") and a burst of
 * particles pops between you. Every client works the pairs out by itself from the emotes it already sees, so nothing
 * new is sent anywhere, and {@link #pairs} gives every client the same answer whatever order it lists players in.
 * Pure logic, unit tested; {@link Emotes} plays the animations and particles.
 */
public final class DuoEmotes {
    private DuoEmotes() {}

    /** How close (blocks) two players must stand to pair up. */
    public static final double REACH = 4.0;

    /** The duo emotes sold in the store, in store order. */
    public static final List<String> IDS = List.of(
            "duo_gift", "duo_highfive", "duo_hug", "duo_handshake", "duo_fistbump", "duo_dance", "duo_snowball",
            "duo_toast", "duo_duel", "duo_rps", "duo_secret", "duo_selfie", "duo_teamcheer", "duo_armwrestle",
            "duo_pattycake", "duo_carol", "duo_waltz", "duo_heart", "duo_backtoback", "duo_celebrate");

    /** Particles drawn between the two players (Emotes maps them to Minecraft's own). */
    public enum Particle { HEART, HAPPY, FIREWORK, SNOW, NOTE, TOTEM, CRIT, SPARK }

    /** Which particles and at which ticks of the together animation (the moment of the high five, the swap...). */
    public record Burst(Particle particle, int[] ticks) {}

    private static final Map<String, Burst> BURSTS = Map.ofEntries(
            Map.entry("duo_gift", new Burst(Particle.TOTEM, new int[]{18, 30})),
            Map.entry("duo_highfive", new Burst(Particle.CRIT, new int[]{10})),
            Map.entry("duo_hug", new Burst(Particle.HEART, new int[]{12, 24, 36})),
            Map.entry("duo_handshake", new Burst(Particle.HAPPY, new int[]{8, 24})),
            Map.entry("duo_fistbump", new Burst(Particle.FIREWORK, new int[]{10})),
            Map.entry("duo_dance", new Burst(Particle.NOTE, new int[]{0, 16, 32, 48})),
            Map.entry("duo_snowball", new Burst(Particle.SNOW, new int[]{14, 34})),
            Map.entry("duo_toast", new Burst(Particle.SPARK, new int[]{14})),
            Map.entry("duo_duel", new Burst(Particle.CRIT, new int[]{20})),
            Map.entry("duo_rps", new Burst(Particle.HAPPY, new int[]{30})),
            Map.entry("duo_secret", new Burst(Particle.SPARK, new int[]{8, 18, 30, 44})),
            Map.entry("duo_selfie", new Burst(Particle.SPARK, new int[]{20})),
            Map.entry("duo_teamcheer", new Burst(Particle.FIREWORK, new int[]{12, 28})),
            Map.entry("duo_armwrestle", new Burst(Particle.CRIT, new int[]{40})),
            Map.entry("duo_pattycake", new Burst(Particle.HAPPY, new int[]{6, 14, 22, 30})),
            Map.entry("duo_carol", new Burst(Particle.NOTE, new int[]{0, 10, 20, 30, 40, 50})),
            Map.entry("duo_waltz", new Burst(Particle.HEART, new int[]{20, 50})),
            Map.entry("duo_heart", new Burst(Particle.HEART, new int[]{16, 26, 36})),
            Map.entry("duo_backtoback", new Burst(Particle.SPARK, new int[]{14})),
            Map.entry("duo_celebrate", new Burst(Particle.FIREWORK, new int[]{12, 20, 28})));

    /** A player in the world and the emote they are playing now (null for none). */
    public record Actor(UUID uuid, double x, double y, double z, String emote) {}

    /** Two players that start a together animation; first has the smaller uuid. */
    public record Pair(UUID first, UUID second, String together) {}

    /** True for a duo invitation ("duo_gift"), not for its together animation. */
    public static boolean isInvite(String id) {
        return id != null && IDS.contains(id);
    }

    public static String together(String invite) {
        return invite + "_go";
    }

    /** Particles of a duo emote (by its invite id), or null. */
    public static Burst burst(String invite) {
        return BURSTS.get(invite);
    }

    /**
     * Who pairs up now: players playing the same duo invitation within {@link #REACH}. The closest pairs go first and
     * nobody is in two pairs; ties are broken by uuid so every client agrees.
     */
    public static List<Pair> pairs(List<Actor> actors) {
        List<Actor> inviting = new ArrayList<>();
        for (Actor a : actors) if (isInvite(a.emote())) inviting.add(a);
        inviting.sort(Comparator.comparing(Actor::uuid));
        record Candidate(Actor a, Actor b, double dist) {}
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < inviting.size(); i++) {
            for (int j = i + 1; j < inviting.size(); j++) {
                Actor a = inviting.get(i), b = inviting.get(j);
                if (!a.emote().equals(b.emote())) continue;
                double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d <= REACH) candidates.add(new Candidate(a, b, d));
            }
        }
        candidates.sort(Comparator.comparingDouble(Candidate::dist)
                .thenComparing(c -> c.a().uuid())
                .thenComparing(c -> c.b().uuid()));
        Set<UUID> taken = new HashSet<>();
        List<Pair> out = new ArrayList<>();
        for (Candidate c : candidates) {
            if (taken.contains(c.a().uuid()) || taken.contains(c.b().uuid())) continue;
            taken.add(c.a().uuid());
            taken.add(c.b().uuid());
            out.add(new Pair(c.a().uuid(), c.b().uuid(), together(c.a().emote())));
        }
        return out;
    }
}
