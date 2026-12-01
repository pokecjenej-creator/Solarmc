package dev.rclient.crash;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CrashReportsTest {
    private static final long DAY = 24L * 60 * 60 * 1000;

    @Test
    void newestIsTheLatestCrashReportName() {
        assertEquals("crash-2026-11-30_10.00.00-client.txt", CrashReports.newest(List.of(
                "crash-2026-11-29_23.59.59-client.txt", "crash-2026-11-30_10.00.00-client.txt",
                "notes.txt", "crash-2026-11-28_08.00.00-client.txt", "zzz.log")));
        assertNull(CrashReports.newest(List.of("readme.txt", "crash.log")));
        assertNull(CrashReports.newest(List.of()));
    }

    @Test
    void onlyReportsNewerThanTheLastSeenOneAreNew() {
        String old = "crash-2026-11-28_08.00.00-client.txt", fresh = "crash-2026-11-30_10.00.00-client.txt";
        assertTrue(CrashReports.isNew(old, false, fresh, 0, 0));
        assertFalse(CrashReports.isNew(fresh, false, fresh, 0, 0));
        assertFalse(CrashReports.isNew(fresh, false, old, 0, 0));
        assertFalse(CrashReports.isNew(old, false, null, 0, 0));
        // config exists but no crash was ever seen: any crash is new, however old
        assertTrue(CrashReports.isNew(null, false, fresh, 0, 100 * DAY));
    }

    @Test
    void firstStartOnlyOffersRecentCrashes() {
        String r = "crash-2026-11-30_10.00.00-client.txt";
        long now = 1_000 * DAY;
        assertTrue(CrashReports.isNew(null, true, r, now - DAY / 2, now));
        assertFalse(CrashReports.isNew(null, true, r, now - 3 * DAY, now));
    }

    @Test
    void redactsWindowsHomeFolderInEveryForm() {
        String text = "Path: C:\\Users\\Steve99\\AppData\\Roaming\\.minecraft\n"
                + "json: \"C:\\\\Users\\\\Steve99\\\\x\"\n"
                + "slash: c:/users/steve99/Desktop/mods\n"
                + "other drive: D:\\Users\\Steve99\\Games";
        String out = CrashReports.redact(text, null, null, "C:\\Users\\Steve99", "Steve99");
        assertFalse(out.toLowerCase().contains("steve99"), out);
        assertTrue(out.contains("Path: <user>\\AppData\\Roaming\\.minecraft"), out);
        assertTrue(out.contains("slash: <user>/Desktop/mods"), out);
        assertTrue(out.contains("D:\\Users\\<user>\\Games"), out);
    }

    @Test
    void redactsUnixHomeAndPlayerNameAndUuid() {
        String text = "Game dir: /home/alex/.minecraft\nPlayer: Notch_2 joined\nUUID 069a79f4-44e9-4726-a5be-fca90e38aaf5 / 069a79f444e94726a5befca90e38aaf5\nkeep Notch_22 and xNotch_2";
        String out = CrashReports.redact(text, "Notch_2", "069a79f4-44e9-4726-a5be-fca90e38aaf5", "/home/alex", "alex");
        assertTrue(out.contains("Game dir: <user>/.minecraft"), out);
        assertTrue(out.contains("Player: <user> joined"), out);
        assertTrue(out.contains("UUID <user> / <user>"), out);
        // only whole names are replaced
        assertTrue(out.contains("keep Notch_22 and xNotch_2"), out);
    }

    @Test
    void shortNamesAndMissingValuesAreLeftAlone() {
        String text = "at java.base/java.lang.Thread.run(Thread.java:1583) PC";
        assertEquals(text, CrashReports.redact(text, "PC", null, null, null));
        assertEquals(text, CrashReports.redact(text, null, "", "", ""));
    }

    @Test
    void osUserIsOnlyReplacedInsideUserFolders() {
        String text = "C:\\Users\\PC\\x and the word PC and /home/PC";
        assertEquals("C:\\Users\\<user>\\x and the word PC and /home/<user>", CrashReports.redact(text, null, null, null, "PC"));
    }

    @Test
    void hidesAccessTokens() {
        assertEquals("--username a --accessToken <hidden> --x", CrashReports.redact("--username a --accessToken eyJabc.def --x", null, null, null, null));
    }

    @Test
    void capKeepsUtf8UnderTheLimit() {
        String small = "hello";
        assertSame(small, CrashReports.cap(small, 100));
        String big = "é".repeat(1000); // 2 bytes each
        String out = CrashReports.cap(big, 500);
        assertTrue(out.getBytes(StandardCharsets.UTF_8).length <= 500);
        assertTrue(out.endsWith("[cut: the report was too long]"));
        assertTrue(out.startsWith("éé"));
    }

    @Test
    void modListComesFromTheFabricModsSection() {
        String report = """
                -- System Details --
                Details:
                \tMinecraft Version: 1.21.4
                \tFabric Mods:\s
                \t\tfabric-api: Fabric API 0.119.2+1.21.4
                \t\trclient: Solar Client 1.2.0

                \t\tsodium: Sodium 0.6.13
                \tLaunched Version: fabric-loader-0.16.14-1.21.4
                """;
        assertEquals("fabric-api: Fabric API 0.119.2+1.21.4\nrclient: Solar Client 1.2.0\nsodium: Sodium 0.6.13", CrashReports.mods(report));
        assertEquals("", CrashReports.mods("no mods here"));
    }
}
