package dev.rclient.crash;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CrashSettingsTest {
    @Test
    void defaultsToAskingAndNothingSeen() {
        CrashSettings s = CrashSettings.parse("not json {");
        assertEquals(CrashSettings.ASK, s.mode);
        assertNull(s.lastSeen);
    }

    @Test
    void unknownModeAndBadNamesFallBack() {
        CrashSettings s = CrashSettings.parse("{\"mode\":\"sometimes\",\"lastSeen\":\"../../etc/passwd\"}");
        assertEquals(CrashSettings.ASK, s.mode);
        assertNull(s.lastSeen);
    }

    @Test
    void savesAndLoads(@TempDir Path dir) {
        Path f = dir.resolve("solar-crash-reports.json");
        CrashSettings s = CrashSettings.load(f);
        assertTrue(s.firstRun);
        s.mode = CrashSettings.ALWAYS;
        s.lastSeen = "crash-2026-11-30_10.00.00-client.txt";
        s.save();
        CrashSettings again = CrashSettings.load(f);
        assertFalse(again.firstRun);
        assertEquals(CrashSettings.ALWAYS, again.mode);
        assertEquals("crash-2026-11-30_10.00.00-client.txt", again.lastSeen);
    }
}
