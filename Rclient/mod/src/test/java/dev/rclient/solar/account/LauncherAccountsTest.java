package dev.rclient.solar.account;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LauncherAccountsTest {
    private static final String A = "11111111-1111-1111-1111-111111111111";
    private static final String B = "22222222-2222-2222-2222-222222222222";
    private static final String C = "33333333-3333-3333-3333-333333333333";
    private static final String D = "44444444-4444-4444-4444-444444444444";

    @TempDir
    Path dir;

    private Path write(String json) throws Exception {
        Path p = dir.resolve("auth.json");
        Files.writeString(p, json);
        return p;
    }

    private static String account(String id, String name, String kind, boolean signedOut, boolean demo) {
        return "\"" + id + "\":{\"id\":\"" + id + "\",\"username\":\"" + name + "\",\"access_token\":\"at-" + name
                + "\",\"refresh_token\":\"rt-" + name + "\",\"expires\":\"2026-11-26T18:30:00.123456Z\",\"kind\":\"" + kind
                + "\"" + (signedOut ? ",\"signed_out\":true" : "") + (demo ? ",\"demo\":true" : "") + "}";
    }

    @Test
    void readsMicrosoftAccount() throws Exception {
        Path p = write("{\"users\":{" + account(A, "Alex", "microsoft", false, false) + "},\"default_user\":\"" + A + "\"}");
        List<LauncherAccounts.Account> list = LauncherAccounts.load(p);
        assertEquals(1, list.size());
        LauncherAccounts.Account a = list.get(0);
        assertEquals(UUID.fromString(A), a.id());
        assertEquals("Alex", a.username());
        assertEquals("at-Alex", a.accessToken());
        assertEquals("rt-Alex", a.refreshToken());
        assertEquals(Instant.parse("2026-11-26T18:30:00.123456Z"), a.expires());
        assertTrue(a.switchable());
    }

    @Test
    void sortedByUsername() throws Exception {
        Path p = write("{\"users\":{" + account(A, "zed", "microsoft", false, false) + ","
                + account(B, "Alex", "microsoft", false, false) + "}}");
        List<LauncherAccounts.Account> list = LauncherAccounts.load(p);
        assertEquals("Alex", list.get(0).username());
        assertEquals("zed", list.get(1).username());
    }

    @Test
    void locatesSolarLauncherFolder() throws Exception {
        Path base = dir.resolve("Roaming");
        Path auth = base.resolve("LilReaper6").resolve("Rclient").resolve("auth.json");
        Files.createDirectories(auth.getParent());
        Files.writeString(auth, "{\"users\":{}}");
        assertEquals(auth, LauncherAccounts.locate(null, List.of(base)).orElseThrow());
    }

    @Test
    void launcherDirPropertyWins() throws Exception {
        Path base = dir.resolve("Roaming");
        Path standard = base.resolve("LilReaper6").resolve("Rclient").resolve("auth.json");
        Files.createDirectories(standard.getParent());
        Files.writeString(standard, "{\"users\":{}}");
        Path custom = dir.resolve("custom").resolve("auth.json");
        Files.createDirectories(custom.getParent());
        Files.writeString(custom, "{\"users\":{}}");
        assertEquals(custom, LauncherAccounts.locate(custom.getParent().toString(), List.of(base)).orElseThrow());
    }

    @Test
    void otherAppsAuthFileIsIgnored() throws Exception {
        // another program's auth.json + settings.json must never be read (its tokens would go to Microsoft as ours)
        Path base = dir.resolve("Roaming");
        Path other = base.resolve("SomeOtherApp");
        Files.createDirectories(other);
        Files.writeString(other.resolve("auth.json"), "{\"users\":{\"" + A + "\":{\"id\":\"" + A + "\"}}}");
        Files.writeString(other.resolve("settings.json"), "{}");
        assertTrue(LauncherAccounts.locate(null, List.of(base)).isEmpty());
    }

    @Test
    void nothingFoundIsEmpty() {
        assertTrue(LauncherAccounts.locate(null, List.of(dir.resolve("empty"))).isEmpty());
    }

    @Test
    void missingFileGivesEmptyList() {
        assertTrue(LauncherAccounts.load(dir.resolve("nope.json")).isEmpty());
    }

    @Test
    void garbageFileGivesEmptyList() throws Exception {
        assertTrue(LauncherAccounts.load(write("not json {{{")).isEmpty());
    }

    @Test
    void signedOutAndDemoNotSwitchable() throws Exception {
        Path p = write("{\"users\":{" + account(A, "Alex", "microsoft", true, false) + ","
                + account(B, "Bea", "microsoft", false, true) + "}}");
        List<LauncherAccounts.Account> list = LauncherAccounts.load(p);
        assertFalse(list.get(0).switchable());
        assertEquals("Signed out in the launcher", list.get(0).notSwitchableReason());
        assertFalse(list.get(1).switchable());
        assertEquals("Demo account", list.get(1).notSwitchableReason());
    }

    @Test
    void offlineNotSwitchable() throws Exception {
        Path p = write("{\"users\":{" + account(C, "Offy", "offline", false, false) + "}}");
        LauncherAccounts.Account a = LauncherAccounts.load(p).get(0);
        assertFalse(a.switchable());
        assertEquals("Offline account", a.notSwitchableReason());
    }

    @Test
    void unknownFieldsAndBrokenEntriesIgnored() throws Exception {
        Path p = write("{\"version\":3,\"users\":{" + account(D, "Dee", "microsoft", false, false).replace("}", ",\"skin\":\"x\"}")
                + ",\"bad\":{\"id\":\"not-a-uuid\"}}}");
        List<LauncherAccounts.Account> list = LauncherAccounts.load(p);
        assertEquals(1, list.size());
        assertEquals("Dee", list.get(0).username());
    }
}
