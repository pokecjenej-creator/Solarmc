package dev.rclient.mods;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModConfigTest {
    @Test
    void roundTrip() {
        TestMods.Coords a = new TestMods.Coords();
        a.setEnabled(false);
        a.decimals.set(2);
        a.color.set(0x80FF0000);
        a.style.set(TestMods.Style.C);
        a.size.set(1.5f);
        Map<String, HudPosition> pos = new HashMap<>();
        pos.put("coordinates", new HudPosition(HudPosition.Anchor.BOTTOM, 3, 7, 2f));
        JsonObject global = new JsonObject();
        global.addProperty("hudScale", 1.25);
        String json = ModConfig.write(List.of(a), pos, global);

        TestMods.Coords b = new TestMods.Coords();
        Map<String, HudPosition> pos2 = new HashMap<>();
        JsonObject global2 = new JsonObject();
        ModConfig.read(json, List.of(b), pos2, global2);
        assertFalse(b.enabled());
        assertEquals(2, b.decimals.get());
        assertEquals(0x80FF0000, b.color.get());
        assertEquals(TestMods.Style.C, b.style.get());
        assertEquals(1.5f, b.size.get());
        HudPosition p = pos2.get("coordinates");
        assertEquals(HudPosition.Anchor.BOTTOM, p.anchor);
        assertEquals(3, p.dx);
        assertEquals(7, p.dy);
        assertEquals(2f, p.scale);
        assertEquals(1.25, global2.get("hudScale").getAsDouble());
    }

    @Test
    void corruptJsonKeepsDefaults() {
        TestMods.Coords m = new TestMods.Coords();
        assertDoesNotThrow(() -> ModConfig.read("{not json", List.of(m), new HashMap<>(), new JsonObject()));
        assertTrue(m.enabled());
        assertEquals(0, m.decimals.get());
    }

    @Test
    void wrongTypesKeepDefaults() {
        TestMods.Coords m = new TestMods.Coords();
        String json = "{\"mods\":{\"coordinates\":{\"enabled\":\"yes\",\"settings\":{\"decimals\":\"big\","
                + "\"color\":12,\"style\":\"NOPE\",\"biome\":[1]},\"hud\":{\"anchor\":\"MOON\",\"dx\":\"x\"}},"
                + "\"unknown\":{\"enabled\":false}}}";
        Map<String, HudPosition> pos = new HashMap<>();
        assertDoesNotThrow(() -> ModConfig.read(json, List.of(m), pos, new JsonObject()));
        assertTrue(m.enabled());
        assertEquals(0, m.decimals.get());
        assertEquals(0xFFFFFFFF, m.color.get());
        assertEquals(TestMods.Style.A, m.style.get());
        assertFalse(m.biome.get());
        assertFalse(pos.containsKey("coordinates"));
    }

    @Test
    void outOfRangeValuesAreClamped() {
        TestMods.Coords m = new TestMods.Coords();
        ModConfig.read("{\"mods\":{\"coordinates\":{\"settings\":{\"decimals\":9,\"size\":-3}}}}", List.of(m),
                new HashMap<>(), new JsonObject());
        assertEquals(2, m.decimals.get());
        assertEquals(0.5f, m.size.get());
    }

    @Test
    void firstRunWithPolyCrosshairDisablesSolarCrosshair() {
        SolarMod cross = new SolarMod("crosshair", "Crosshair", Category.HUD, false, true) {};
        FirstRun.apply(List.of(cross), true);
        assertFalse(cross.enabled());
    }

    @Test
    void firstRunWithoutPolyCrosshairKeepsSolarCrosshair() {
        SolarMod cross = new SolarMod("crosshair", "Crosshair", Category.HUD, false, true) {};
        FirstRun.apply(List.of(cross), false);
        assertTrue(cross.enabled());
    }

    @Test
    void colorStoredAsHex() {
        TestMods.Coords m = new TestMods.Coords();
        m.color.set(0xFF00FF80);
        assertEquals("#FF00FF80", m.color.toJson().getAsString());
    }
}
