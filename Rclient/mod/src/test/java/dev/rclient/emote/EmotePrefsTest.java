package dev.rclient.emote;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmotePrefsTest {
    private static final List<String> OWNED = List.of("wave", "dab", "clap", "bow", "spin");

    @Test
    void favouritesComeFirstThenRecentThenTheRest() {
        EmotePrefs p = new EmotePrefs();
        p.toggleFavorite("bow");
        p.played("clap");
        p.played("spin");
        assertEquals(List.of("bow", "spin", "clap", "wave", "dab"), p.order(OWNED));
    }

    @Test
    void togglingAFavouriteTwiceUnstarsIt() {
        EmotePrefs p = new EmotePrefs();
        p.toggleFavorite("dab");
        assertTrue(p.favorite("dab"));
        p.toggleFavorite("dab");
        assertFalse(p.favorite("dab"));
        assertEquals(OWNED, p.order(OWNED));
    }

    @Test
    void recentKeepsTheLastEightWithoutDuplicates() {
        EmotePrefs p = new EmotePrefs();
        for (int i = 0; i < 12; i++) p.played("e" + i);
        p.played("e5");
        assertEquals(EmotePrefs.RECENT_MAX, p.recent.size());
        assertEquals("e5", p.recent.get(0));
        assertEquals(1, p.recent.stream().filter("e5"::equals).count());
    }

    @Test
    void emotesYouNoLongerOwnAreSkipped() {
        EmotePrefs p = EmotePrefs.parse("{\"favorites\":[\"gone\",\"wave\"],\"recent\":[\"gone2\"]}");
        assertEquals(List.of("wave", "dab", "clap", "bow", "spin"), p.order(OWNED));
    }

    @Test
    void aBrokenFileGivesEmptyPrefs() {
        EmotePrefs p = EmotePrefs.parse("{not json");
        assertTrue(p.favorites.isEmpty());
        assertTrue(p.recent.isEmpty());
    }
}
