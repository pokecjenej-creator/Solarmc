package dev.rclient.cosmetic.data;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CosmeticDefParserTest {
    private static final String WING = """
            {"id":"wings_test","slot":"back","attach":"back",
             "parts":[
               {"name":"right","origin":[0,0,0],"size":[1,10,8],"pivot":[1,1,0],"rot":[0,-20,0],"swatch":0},
               {"name":"tip","parent":"right","origin":[0,10,0],"size":[1,4,6],"swatch":1,"glow":true,"inflate":0.1}
             ],
             "anims":[{"type":"flap","part":"right","args":[0,40,0.1,0.3]}]}
            """;

    @Test
    void parsesWing() {
        CosmeticDef d = CosmeticDefParser.parse(WING);
        assertEquals("wings_test", d.id());
        assertEquals("back", d.slot());
        assertEquals(CosmeticDef.Attach.BACK, d.attach());
        assertEquals(2, d.parts().size());
        CosmeticDef.PartDef tip = d.parts().get(1);
        assertEquals("right", tip.parent());
        assertTrue(tip.glow());
        assertEquals(0.1f, tip.inflate(), 1e-6);
        assertArrayEquals(new float[]{0, 0, 0}, tip.pivot());
        assertEquals(1, d.anims().size());
        assertEquals("flap", d.anims().get(0).type());
        assertArrayEquals(new float[]{0, 40, 0.1f, 0.3f}, d.anims().get(0).args());
    }

    @Test
    void unknownIdReturnsNull() {
        Map<String, CosmeticDef> all = CosmeticDefParser.loadAll(Map.of("wings_test.json", WING), e -> {});
        assertNotNull(all.get("wings_test"));
        assertNull(all.get("nope"));
    }

    @Test
    void badCubeSkipsItem() {
        String bad = WING.replace("\"wings_test\"", "\"bad_one\"").replace("[1,10,8]", "[1,10]");
        List<String> errors = new ArrayList<>();
        Map<String, CosmeticDef> all = CosmeticDefParser.loadAll(Map.of("a.json", WING, "b.json", bad), errors::add);
        assertNull(all.get("bad_one"));
        assertNotNull(all.get("wings_test"));
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("b.json"));
    }

    @Test
    void parentMustExist() {
        String later = WING.replace("\"parent\":\"right\"", "\"parent\":\"later\"");
        assertThrows(IllegalArgumentException.class, () -> CosmeticDefParser.parse(later));
    }

    @Test
    void swatchRange() {
        assertThrows(IllegalArgumentException.class, () -> CosmeticDefParser.parse(WING.replace("\"swatch\":1", "\"swatch\":8")));
    }

    @Test
    void unknownAnimRejected() {
        assertThrows(IllegalArgumentException.class, () -> CosmeticDefParser.parse(WING.replace("\"flap\"", "\"explode\"")));
    }
}
