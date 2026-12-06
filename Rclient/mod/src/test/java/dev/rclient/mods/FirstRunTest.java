package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FirstRunTest {
    private static SolarMod mod(String id, boolean on) {
        return new SolarMod(id, id, Category.HUD, false, on) {};
    }

    @Test
    void evergreenHudTurnsOffEverySolarHudWidgetItAlsoHas() {
        List<SolarMod> mods = FirstRun.EVERGREEN_DUPLICATES.stream().map(id -> mod(id, true)).toList();
        FirstRun.apply(mods, Set.of("evergreenhud")::contains);
        assertTrue(mods.stream().noneMatch(SolarMod::enabled));
    }

    @Test
    void evergreenHudCoversTheTenHudWidgets() {
        assertEquals(Set.of("coordinates", "fps", "cps", "ping", "clock", "direction", "memory", "keystrokes",
                "armorstatus", "potioneffects"), Set.copyOf(FirstRun.EVERGREEN_DUPLICATES));
    }

    @Test
    void withoutEvergreenHudTheWidgetsKeepTheirDefaults() {
        SolarMod coords = mod("coordinates", true);
        FirstRun.apply(List.of(coords), id -> false);
        assertTrue(coords.enabled());
    }

    @Test
    void evergreenHudLeavesNonHudModsAlone() {
        SolarMod zoom = mod("zoom", true), waypoints = mod("waypoints", true);
        FirstRun.apply(List.of(zoom, waypoints), Set.of("evergreenhud")::contains);
        assertTrue(zoom.enabled() && waypoints.enabled());
    }

    @Test
    void anotherChatModTurnsSolarChatOff() {
        SolarMod chat = mod("chat", true);
        FirstRun.apply(List.of(chat), Set.of("chatpatches")::contains);
        assertFalse(chat.enabled());
        SolarMod chat2 = mod("chat", true);
        FirstRun.apply(List.of(chat2), id -> false);
        assertTrue(chat2.enabled());
    }

    @Test
    void actionsAreButtonsNotSettings() {
        SolarMod m = new SolarMod("p", "P", Category.MECHANIC, true, true) {
            { addAction(new Action("a", "A", "Apply", "", () -> {})); }
            @Override public boolean hasSwitch() { return false; }
        };
        assertEquals(1, m.actions().size());
        assertTrue(m.settings().isEmpty());
        assertFalse(m.hasSwitch());
    }
}
