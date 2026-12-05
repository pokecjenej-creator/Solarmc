package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HudProfilesTest {
    private static SolarMod mod(String id, boolean on) {
        return new SolarMod(id, id, Category.HUD, false, on) {};
    }

    @Test
    void serversAreGroupedByDomain() {
        assertEquals("hypixel.net", HudProfiles.key("mc.hypixel.net"));
        assertEquals("hypixel.net", HudProfiles.key("Hypixel.net:25565"));
        assertEquals("server.co.uk", HudProfiles.key("play.server.co.uk"));
        assertEquals("1.2.3.4", HudProfiles.key("1.2.3.4:25570"));
        assertEquals(HudProfiles.DEFAULT, HudProfiles.key(null));
        assertEquals(HudProfiles.DEFAULT, HudProfiles.key("localhost:25565"));
        assertEquals(HudProfiles.DEFAULT, HudProfiles.key(" "));
    }

    @Test
    void aNewServerStartsWithTheLayoutYouHad() {
        HudProfiles p = new HudProfiles();
        Map<String, HudPosition> live = new HashMap<>(Map.of("fps", new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 4, 1f)));
        SolarMod fps = mod("fps", true);
        assertFalse(p.switchTo("hypixel.net", live, List.of(fps)));
        assertEquals("hypixel.net", p.current());
        assertEquals(HudPosition.Anchor.TOP_LEFT, live.get("fps").anchor);
        assertTrue(fps.enabled());
    }

    @Test
    void eachServerKeepsItsOwnLayoutAndSwitchingBackRestoresIt() {
        HudProfiles p = new HudProfiles();
        SolarMod fps = mod("fps", true);
        Map<String, HudPosition> live = new HashMap<>(Map.of("fps", new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 4, 1f)));
        p.switchTo("hypixel.net", live, List.of(fps));
        // changed on Hypixel: moved to the bottom right and turned off
        live.put("fps", new HudPosition(HudPosition.Anchor.BOTTOM_RIGHT, 2, 2, 1.5f));
        fps.setEnabled(false);
        assertTrue(p.switchTo(HudProfiles.DEFAULT, live, List.of(fps)));
        assertEquals(HudPosition.Anchor.TOP_LEFT, live.get("fps").anchor);
        assertTrue(fps.enabled());
        assertTrue(p.switchTo("hypixel.net", live, List.of(fps)));
        assertEquals(HudPosition.Anchor.BOTTOM_RIGHT, live.get("fps").anchor);
        assertEquals(1.5f, live.get("fps").scale);
        assertFalse(fps.enabled());
    }

    @Test
    void layoutsSurviveSavingAndLoading() {
        HudProfiles p = new HudProfiles();
        SolarMod fps = mod("fps", true);
        Map<String, HudPosition> live = new HashMap<>(Map.of("fps", new HudPosition(HudPosition.Anchor.TOP, 0, 6, 2f)));
        p.switchTo("hypixel.net", live, List.of(fps));
        live.put("fps", new HudPosition(HudPosition.Anchor.LEFT, 3, 0, 1f));
        p.switchTo(HudProfiles.DEFAULT, live, List.of(fps));

        HudProfiles back = HudProfiles.parse(p.toJson());
        assertEquals(HudProfiles.DEFAULT, back.current());
        Map<String, HudPosition> live2 = new HashMap<>();
        back.switchTo("hypixel.net", live2, List.of(fps));
        assertEquals(HudPosition.Anchor.LEFT, live2.get("fps").anchor);
    }

    @Test
    void aBrokenFileHasNoLayouts() {
        HudProfiles p = HudProfiles.parse("{oops");
        assertEquals(HudProfiles.DEFAULT, p.current());
    }
}
