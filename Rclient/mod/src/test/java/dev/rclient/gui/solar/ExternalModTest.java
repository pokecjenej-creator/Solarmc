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
    void controlsThePanelCannotShowAreLeftOut() {
        assertNull(ExternalMod.kindOf("KeybindVisualizer", Object.class, false, false));
        assertNull(ExternalMod.kindOf("TextVisualizer", String.class, false, false));
        assertNull(ExternalMod.kindOf("InfoVisualizer", Void.class, false, false));
        // a number field without bounds has no slider range
        assertNull(ExternalMod.kindOf("NumberVisualizer", Integer.class, false, false));
        // an index dropdown with no option names
        assertNull(ExternalMod.kindOf("DropdownVisualizer", Integer.class, false, false));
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

    @Test
    void cyclingWrapsAround() {
        List<String> names = List.of("Off", "Low", "High");
        assertEquals(1, ExternalMod.nextIndex(0, names.size()));
        assertEquals(0, ExternalMod.nextIndex(2, names.size()));
        assertEquals(0, ExternalMod.nextIndex(-1, names.size()));
    }
}
