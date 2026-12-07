package dev.rclient.gui.solar;

import dev.rclient.gui.solar.ExternalMod.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExternalModTest {
    private enum Mode { FAST, FANCY }

    @Test
    void theVisualizerPicksTheControl() {
        assertEquals(Kind.TOGGLE, ExternalMod.kindOf("SwitchVisualizer", Boolean.class, false, false));
        assertEquals(Kind.TOGGLE, ExternalMod.kindOf("CheckboxVisualizer", boolean.class, false, false));
        assertEquals(Kind.SLIDER, ExternalMod.kindOf("SliderVisualizer", Float.class, false, true));
        assertEquals(Kind.SLIDER, ExternalMod.kindOf("NumberVisualizer", Integer.class, false, true));
        assertEquals(Kind.CYCLE, ExternalMod.kindOf("DropdownVisualizer", Mode.class, false, false));
        assertEquals(Kind.CYCLE, ExternalMod.kindOf("RadioVisualizer", Integer.class, true, false));
        assertEquals(Kind.COLOR, ExternalMod.kindOf("ColorVisualizer", Object.class, false, false));
        assertEquals(Kind.BUTTON, ExternalMod.kindOf("ButtonVisualizer", Void.class, false, false));
    }

    @Test
    void keyBindsTextListsRangesAndNotesHaveControlsToo() {
        assertEquals(Kind.KEYBIND, ExternalMod.kindOf("KeybindVisualizer", Object.class, false, false));
        assertEquals(Kind.TEXT, ExternalMod.kindOf("TextVisualizer", String.class, false, false));
        assertEquals(Kind.TEXT, ExternalMod.kindOf("StringListVisualizer", String.class, false, false));
        assertEquals(Kind.INFO, ExternalMod.kindOf("InfoVisualizer", String.class, false, false));
        assertEquals(Kind.NUMBER, ExternalMod.kindOf("NumberVisualizer", Integer.class, false, false));
        assertEquals(Kind.RANGE, ExternalMod.kindOf("RangeSliderVisualizer", float[].class, false, true));
        assertEquals(Kind.LIST, ExternalMod.kindOf("ItemListVisualizer", List.class, false, false));
        // a mod's own visualizer: PolyHitbox's entity cards are switches
        assertEquals(Kind.TOGGLE, ExternalMod.kindOf("LineCardVisualizer", boolean.class, false, false));
        assertEquals(Kind.TEXT, ExternalMod.kindOf("FancyVisualizer", String.class, false, false));
    }

    @Test
    void whatStillCantBeShown() {
        // an index dropdown with no option names, a range without bounds, an unknown object
        assertNull(ExternalMod.kindOf("DropdownVisualizer", Integer.class, false, false));
        assertNull(ExternalMod.kindOf("RangeSliderVisualizer", float[].class, false, false));
        assertNull(ExternalMod.kindOf("FancyVisualizer", Object.class, false, false));
    }

    @Test
    void listsAndNumbersParse() {
        assertEquals(List.of("a", "b", "c"), ExternalMod.splitList("a, b , ,c"));
        assertEquals(List.of(), ExternalMod.splitList(""));
        assertEquals(List.of(), ExternalMod.splitList(null));
        assertEquals(1.5, ExternalMod.parseNumber(" 1,5 "));
        assertEquals(-3.0, ExternalMod.parseNumber("-3"));
        assertNull(ExternalMod.parseNumber("abc"));
        assertNull(ExternalMod.parseNumber("NaN"));
        assertNull(ExternalMod.parseNumber(null));
    }

    @Test
    void withoutAVisualizerTheTypeDecides() {
        assertEquals(Kind.TOGGLE, ExternalMod.kindOf(null, Boolean.class, false, false));
        assertEquals(Kind.CYCLE, ExternalMod.kindOf(null, Mode.class, false, false));
        assertEquals(Kind.SLIDER, ExternalMod.kindOf(null, Double.class, false, true));
        assertNull(ExternalMod.kindOf(null, String.class, false, false));
    }

    @Test
    void oneConfigsOwnCardsDontSayOneConfig() {
        assertEquals("General", ExternalMod.cardName("OneConfig"));
        assertEquals("Solar HUD", ExternalMod.cardName("OneConfig HUD"));
        assertNull(ExternalMod.cardName("Themes"));
        assertEquals("PolyCrosshair", ExternalMod.cardName("PolyCrosshair"));
    }

    private static ExternalMod mod(String name, ExternalMod.Option... options) {
        return new ExternalMod(name.toLowerCase(), name, null, List.of(options), () -> {});
    }

    private static ExternalMod.Option opt(Kind kind) {
        return new ExternalMod.Option(kind, "x", "", () -> "Open", v -> {}, 0, 1, 0, false, List.of(), () -> {}, () -> true);
    }

    @Test
    void oneCardPerModPreferringRealOptions() {
        ExternalMod ocZoom = mod("Zoomify", opt(Kind.SLIDER)), yaclZoom = mod("Zoomify", opt(Kind.SLIDER), opt(Kind.TOGGLE));
        ExternalMod ocApple = mod("AppleSkin", opt(Kind.TOGGLE)), ownApple = mod("AppleSkin", opt(Kind.INFO), opt(Kind.BUTTON));
        ExternalMod sodium = mod("Sodium", opt(Kind.INFO), opt(Kind.BUTTON));
        List<ExternalMod> out = ExternalMod.merge(List.of(ocZoom, ocApple), List.of(yaclZoom, ownApple, sodium));
        assertEquals(List.of(ocApple, sodium, yaclZoom), out);
        assertTrue(sodium.onlyOpensOwnScreen());
        assertFalse(yaclZoom.onlyOpensOwnScreen());
    }

    @Test
    void headingsAndNames() {
        assertEquals("Hitboxes - Player", ExternalMod.section("Hitboxes", "Player"));
        assertEquals("Hitboxes", ExternalMod.section("Hitboxes", "hitboxes"));
        assertEquals("Player", ExternalMod.section("", "Player"));
        assertEquals("General", ExternalMod.section("General", ""));
        assertEquals("Messages to block receiving string", ExternalMod.humanize("messagesToBlockReceivingString"));
        assertEquals("Zoom in time", ExternalMod.humanize("zoom_in_time"));
        assertEquals("", ExternalMod.humanize(""));
    }

    @Test
    void onlyFreelookCarriesTheDisputedWarning() {
        assertNotNull(ExternalMod.warning("Freelook"));
        assertNotNull(ExternalMod.warning("Free Look"));
        assertTrue(ExternalMod.warning("Freelook").contains("Hypixel"));
        assertTrue(ExternalMod.warning("Freelook").contains("own risk"));
        assertNull(ExternalMod.warning("BehindYou (SnapLook)"));
        assertNull(ExternalMod.warning("PolyHitbox"));
        assertNull(ExternalMod.warning("Zoomify"));
        assertNull(ExternalMod.warning(null));
    }

    @Test
    void cyclingWrapsAround() {
        List<String> names = List.of("Off", "Low", "High");
        assertEquals(1, ExternalMod.nextIndex(0, names.size()));
        assertEquals(0, ExternalMod.nextIndex(2, names.size()));
        assertEquals(0, ExternalMod.nextIndex(-1, names.size()));
    }
}
