package dev.rclient.waypoint;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WaypointStoreTest {
    @Test
    void roundTrip() {
        List<Waypoint> in = List.of(
                new Waypoint("Home", 10, 64, -20, "minecraft:overworld", 0xFFFF5555, true),
                new Waypoint("Nether hub", -3, 70, 8, "minecraft:the_nether", 0xFF55FF55, false));
        List<Waypoint> out = WaypointStore.read(WaypointStore.write(in));
        assertEquals(2, out.size());
        Waypoint a = out.get(0), b = out.get(1);
        assertEquals("Home", a.name());
        assertEquals(10, a.x);
        assertEquals(64, a.y);
        assertEquals(-20, a.z);
        assertEquals("minecraft:overworld", a.dimension);
        assertEquals(0xFFFF5555, a.color());
        assertTrue(a.visible());
        assertEquals("Nether hub", b.name());
        assertEquals("minecraft:the_nether", b.dimension);
        assertFalse(b.visible());
    }

    @Test
    void brokenInputGivesEmptyList() {
        assertTrue(WaypointStore.read(null).isEmpty());
        assertTrue(WaypointStore.read("").isEmpty());
        assertTrue(WaypointStore.read("not json {").isEmpty());
        assertTrue(WaypointStore.read("[1,2]").isEmpty());
        assertTrue(WaypointStore.read("{\"waypoints\":{}}").isEmpty());
    }

    @Test
    void badEntriesAreSkippedAndDefaultsFilled() {
        String json = "{\"waypoints\":["
                + "{\"name\":\"ok\",\"x\":1,\"y\":2,\"z\":3},"            // no dimension/colour/visible -> defaults
                + "{\"name\":\"no z\",\"x\":1,\"y\":2},"                  // missing coordinate
                + "{\"name\":\"far\",\"x\":1e12,\"y\":2,\"z\":3},"        // outside the world
                + "{\"name\":\"bad dim\",\"x\":1,\"y\":2,\"z\":3,\"dimension\":\"../../etc\"},"
                + "{\"name\":\"bad colour\",\"x\":1.7,\"y\":2,\"z\":-3.2,\"color\":\"pink\",\"visible\":\"yes\"},"
                + "42, null]}";
        List<Waypoint> out = WaypointStore.read(json);
        assertEquals(2, out.size());
        Waypoint a = out.get(0);
        assertEquals("minecraft:overworld", a.dimension);
        assertEquals(WaypointStore.COLORS[0], a.color());
        assertTrue(a.visible());
        Waypoint b = out.get(1);
        assertEquals(1, b.x);
        assertEquals(-4, b.z); // floor, like block positions
        assertEquals(WaypointStore.COLORS[0], b.color());
        assertTrue(b.visible());
    }

    @Test
    void namesAreCleanedAndLimited() {
        Waypoint w = new Waypoint("  a\u0007b  ", 0, 0, 0, null, 0x00123456, true);
        assertEquals("ab", w.name());
        assertEquals(0xFF123456, w.color()); // always opaque
        w.setName("   ");
        assertEquals("Waypoint", w.name());
        w.setName("x".repeat(100));
        assertEquals(Waypoint.MAX_NAME, w.name().length());
    }

    @Test
    void countIsCapped() {
        List<Waypoint> many = new ArrayList<>();
        for (int i = 0; i < WaypointStore.MAX_WAYPOINTS + 20; i++) many.add(new Waypoint("w" + i, i, 0, 0, null, 0, true));
        assertEquals(WaypointStore.MAX_WAYPOINTS, WaypointStore.read(WaypointStore.write(many)).size());
    }

    @Test
    void fileNames() {
        assertEquals("server_play.example.net_25565.json", WaypointStore.fileName(false, "Play.Example.net:25565"));
        assertEquals("sp_new_world__2_.json", WaypointStore.fileName(true, "New World (2)"));
        assertEquals("sp_unknown.json", WaypointStore.fileName(true, ""));
        assertEquals("server_unknown.json", WaypointStore.fileName(false, null));
        String evil = WaypointStore.fileName(false, "../../evil");
        assertFalse(evil.contains("/"));
        assertFalse(evil.contains("\\"));
        assertTrue(WaypointStore.fileName(false, "a".repeat(300)).length() < 100);
    }

    @Test
    void nextNameAndColor() {
        List<Waypoint> l = new ArrayList<>();
        assertEquals("Waypoint 1", WaypointStore.nextName(l));
        l.add(new Waypoint("Waypoint 1", 0, 0, 0, null, 0, true));
        l.add(new Waypoint("waypoint 3", 0, 0, 0, null, 0, true));
        assertEquals("Waypoint 2", WaypointStore.nextName(l));
        assertEquals(WaypointStore.COLORS[2], WaypointStore.nextColor(l));
    }

    @Test
    void distance() {
        Waypoint w = new Waypoint("a", 0, 0, 0, null, 0, true);
        assertEquals(0, w.distanceTo(0.5, 0.5, 0.5), 1e-9);
        assertEquals(10, w.distanceTo(10.5, 0.5, 0.5), 1e-9);
    }
}
