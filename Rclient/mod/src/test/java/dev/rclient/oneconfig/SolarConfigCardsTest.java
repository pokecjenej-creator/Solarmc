package dev.rclient.oneconfig;

import dev.rclient.mods.Category;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SolarConfigCardsTest {
    @Test
    void cardIdsArePrefixedSoTheyNeverClashWithOtherMods() {
        assertEquals("solar_coordinates", SolarConfigCards.configId("coordinates"));
        assertEquals("solar_hud", SolarConfigCards.configId("_global"));
    }

    @Test
    void solarCategoriesMapToSolarConfigCategories() {
        assertEquals("HUD", SolarConfigCards.category(Category.HUD));
        assertEquals("COMBAT", SolarConfigCards.category(Category.PVP));
        assertEquals("QOL", SolarConfigCards.category(Category.MECHANIC));
    }

    @Test
    void cardTitlesSaySolarSoTheyAreEasyToFind() {
        assertEquals("Solar Coordinates", SolarConfigCards.title("Coordinates"));
        assertEquals("Solar HUD", SolarConfigCards.title("Solar HUD"));
    }

    enum Shape { PLUS_GAP, DOT;
        @Override public String toString() { return this == DOT ? "Just a dot" : name(); } }

    @Test
    void choiceLabelsAreReadable() {
        assertEquals("Plus gap", SolarConfigCards.label(Shape.PLUS_GAP));
        assertEquals("Just a dot", SolarConfigCards.label(Shape.DOT));
    }

    @Test
    void integerSlidersRoundToWholeNumbersInsideTheirRange() {
        assertEquals(3, SolarConfigCards.toInt(2.6f, 0, 20));
        assertEquals(20, SolarConfigCards.toInt(99f, 0, 20));
        assertEquals(1, SolarConfigCards.toInt(Float.NaN, 1, 5));
    }
}
