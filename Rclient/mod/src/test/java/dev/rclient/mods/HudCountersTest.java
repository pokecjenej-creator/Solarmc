package dev.rclient.mods;

import dev.rclient.mods.ItemCounts.Group;
import dev.rclient.mods.ItemCounts.Stack;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HudCountersTest {
    @Test
    void itemsAreTalliedByGroup() {
        Map<Group, Integer> m = ItemCounts.tally(List.of(
                new Stack("arrow", 64), new Stack("minecraft:spectral_arrow", 10), new Stack("tipped_arrow", 3),
                new Stack("ender_pearl", 16), new Stack("ender_pearl", 4), new Stack("enchanted_golden_apple", 1),
                new Stack("diamond_sword", 1), new Stack("cobblestone", 64)));
        assertEquals(77, m.get(Group.ARROWS));
        assertEquals(20, m.get(Group.ENDER_PEARLS));
        assertEquals(1, m.get(Group.GOLDEN_APPLES));
        assertEquals(0, m.get(Group.TOTEMS));
        assertEquals(Group.values().length, m.size());
    }

    @Test
    void unknownItemsHaveNoGroup() {
        assertNull(Group.of("stick"));
        assertNull(Group.of(null));
        assertEquals(Group.TOTEMS, Group.of("minecraft:totem_of_undying"));
    }

    @Test
    void resourcePacksTopFirstWithoutBuiltIns() {
        List<ResourcePackNames.Pack> selected = List.of(
                new ResourcePackNames.Pack("vanilla", "Default"),
                new ResourcePackNames.Pack("fabric", "Fabric Mods"),
                new ResourcePackNames.Pack("rclient:solar", "Solar"),
                new ResourcePackNames.Pack("rclient", "Fabric Mod \"Solar Client\""),
                new ResourcePackNames.Pack("file/Dark UI.zip", "Dark UI.zip"),
                new ResourcePackNames.Pack("file/Faithful.zip", "§6Faithful 32x.zip"));
        assertEquals(List.of("Faithful 32x", "Dark UI"), ResourcePackNames.shown(selected, 5));
        assertEquals(List.of("Faithful 32x"), ResourcePackNames.shown(selected, 1));
        assertEquals(List.of(), ResourcePackNames.shown(selected.subList(0, 4), 5));
    }

    @Test
    void programmerArtIsShown() {
        assertFalse(ResourcePackNames.builtIn("programmer_art"));
        assertTrue(ResourcePackNames.builtIn("mod_resources"));
        assertFalse(ResourcePackNames.builtIn("server/4f2a"));
        assertTrue(ResourcePackNames.builtIn("fabric-api"));
    }

    @Test
    void presetsGoFromFastToPretty() {
        PerformancePreset fast = PerformancePreset.MAX_FPS, mid = PerformancePreset.BALANCED, best = PerformancePreset.QUALITY;
        assertTrue(fast.renderDistance() < mid.renderDistance() && mid.renderDistance() < best.renderDistance());
        assertTrue(fast.simulationDistance() <= mid.simulationDistance() && mid.simulationDistance() <= best.simulationDistance());
        assertFalse(fast.fancy());
        assertTrue(best.fancy());
        assertEquals("OFF", fast.clouds());
        assertEquals("MINIMAL", fast.particles());
        assertEquals("ALL", best.particles());
        for (PerformancePreset p : PerformancePreset.ALL) {
            // values every version accepts (render distance up to 16 even with little memory)
            assertTrue(p.renderDistance() >= 2 && p.renderDistance() <= 16, p.name());
            assertTrue(p.simulationDistance() >= 5 && p.simulationDistance() <= 16, p.name());
            assertTrue(p.biomeBlend() >= 0 && p.biomeBlend() <= 7, p.name());
            assertTrue(p.entityDistance() >= 0.5 && p.entityDistance() <= 5.0, p.name());
            assertTrue(List.of("OFF", "FAST", "FANCY").contains(p.clouds()), p.name());
        }
        assertEquals(3, PerformancePreset.clamp(1, 3, 10));
        assertEquals(10, PerformancePreset.clamp(12, 3, 10));
    }
}
