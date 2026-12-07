package dev.rclient.mods;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Item counter: how many of each kind of item are in your own inventory. Items are matched by registry id. */
public final class ItemCounts {
    private ItemCounts() {}

    public enum Group {
        ARROWS("arrow", "spectral_arrow", "tipped_arrow"),
        ENDER_PEARLS("ender_pearl"),
        GOLDEN_APPLES("golden_apple", "enchanted_golden_apple"),
        TOTEMS("totem_of_undying"),
        SPLASH_POTIONS("splash_potion"),
        FIREWORKS("firework_rocket"),
        WIND_CHARGES("wind_charge");

        public final List<String> ids;

        Group(String... ids) { this.ids = List.of(ids); }

        /** The group an item id ("arrow" or "minecraft:arrow") belongs to, or null. */
        public static Group of(String id) {
            if (id == null) return null;
            String path = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
            for (Group g : values()) if (g.ids.contains(path)) return g;
            return null;
        }
    }

    /** One inventory stack: item id and count. */
    public record Stack(String id, int count) {}

    /** Totals per group (every group present, 0 when you have none). */
    public static Map<Group, Integer> tally(Iterable<Stack> stacks) {
        Map<Group, Integer> m = new EnumMap<>(Group.class);
        for (Group g : Group.values()) m.put(g, 0);
        for (Stack s : stacks) {
            Group g = Group.of(s.id());
            if (g != null && s.count() > 0) m.merge(g, s.count(), Integer::sum);
        }
        return m;
    }
}
