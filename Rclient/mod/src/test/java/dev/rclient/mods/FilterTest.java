package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FilterTest {
    private final List<SolarMod> mods = List.of(new TestMods.Coords(), new TestMods.Reach());

    @Test
    void searchMatchesNameIgnoringCase() {
        List<SolarMod> r = ModFilter.filter(mods, "COO", "ALL");
        assertEquals(1, r.size());
        assertEquals("coordinates", r.get(0).id);
    }

    @Test
    void categoryChipExcludesOtherCategories() {
        assertEquals(List.of("coordinates"), ModFilter.filter(mods, "", "HUD").stream().map(m -> m.id).toList());
    }

    @Test
    void noMatchIsEmpty() {
        assertTrue(ModFilter.filter(mods, "zzz", "ALL").isEmpty());
    }

    @Test
    void newChipShowsOnlyNewMods() {
        assertEquals(List.of("reach"), ModFilter.filter(mods, null, "NEW").stream().map(m -> m.id).toList());
    }
}
