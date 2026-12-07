package dev.rclient.media;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class MediaStateTest {
    private static final String LINE = "{\"app\":\"Spotify.exe\",\"title\":\"Solar Sunrise\",\"artist\":\"Solar Client\","
            + "\"album\":\"Game Test\",\"playing\":true,\"position\":4000,\"duration\":200000";

    @Test
    void parsesATrack() {
        MediaState s = MediaState.parse(LINE + "}", 1000);
        assertNotNull(s);
        assertTrue(s.present());
        assertEquals("Solar Sunrise", s.title());
        assertEquals("Solar Client", s.artist());
        assertEquals("Game Test", s.album());
        assertTrue(s.playing());
        assertEquals(200_000, s.durationMs());
        assertNull(s.art(), "no art key: the cover didn't change");
        assertEquals("Spotify", s.appName());
    }

    @Test
    void positionMovesOnWhilePlayingAndStopsAtTheEnd() {
        MediaState s = MediaState.parse(LINE + "}", 1000);
        assertEquals(4000, s.positionAt(1000));
        assertEquals(6500, s.positionAt(3500));
        assertEquals(200_000, s.positionAt(10_000_000));
        assertEquals(1f, s.progressAt(10_000_000));
        MediaState paused = MediaState.parse(LINE.replace("\"playing\":true", "\"playing\":false") + "}", 1000);
        assertEquals(4000, paused.positionAt(60_000));
    }

    @Test
    void coverIsDecodedAndEmptyMeansNone() {
        String b64 = Base64.getEncoder().encodeToString(new byte[] {1, 2, 3});
        assertArrayEquals(new byte[] {1, 2, 3}, MediaState.parse(LINE + ",\"art\":\"" + b64 + "\"}", 0).art());
        assertEquals(0, MediaState.parse(LINE + ",\"art\":\"\"}", 0).art().length);
    }

    @Test
    void nothingPlayingErrorsAndGarbage() {
        assertSame(MediaState.NONE, MediaState.parse("{\"playing\":false,\"title\":\"\"}", 0));
        assertFalse(MediaState.NONE.present());
        assertNull(MediaState.parse("{\"error\":\"boom\"}", 0));
        assertNull(MediaState.parse("not json", 0));
        assertNull(MediaState.parse("", 0));
        assertNull(MediaState.parse(null, 0));
        assertNull(MediaState.parse("[1,2]", 0));
        MediaState weird = MediaState.parse("{\"title\":\"x\",\"position\":\"soon\",\"duration\":-5,\"playing\":\"yes\"}", 0);
        assertNotNull(weird);
        assertEquals(0, weird.positionMs());
        assertEquals(0, weird.durationMs());
        assertEquals(0f, weird.progressAt(100));
    }

    @Test
    void appNames() {
        assertEquals("chrome", app("chrome.exe"));
        assertEquals("ZuneMusic", app("Microsoft.ZuneMusic_8wekyb3d8bbwe!Microsoft.ZuneMusic"));
        assertEquals("Spotify", app("SpotifyAB.SpotifyMusic_zpdnekdrzrea0!Spotify"));
        assertEquals("firefox", app("C:/Program Files/Mozilla Firefox/firefox.exe"));
    }

    private static String app(String id) {
        return new MediaState(id, "t", "", "", false, 0, 0, 0, null).appName();
    }

    @Test
    void times() {
        assertEquals("0:00", MediaState.time(0));
        assertEquals("0:00", MediaState.time(-10));
        assertEquals("3:07", MediaState.time(187_400));
        assertEquals("1:02:03", MediaState.time(3_723_000));
    }
}
