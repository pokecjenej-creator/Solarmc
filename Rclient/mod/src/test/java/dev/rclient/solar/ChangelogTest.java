package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangelogTest {
    private static final String MD = """
            # Solar Client changelog

            ## 1.0.16 (2026-11-27)

            ### New
            - Icons on every menu button.
            - What's new screen.

            ### Fixed
            * Privacy link.

            ## 1.0.15 (2026-11-26)
            - Loose entry without a section.
            """;

    @Test
    void parsesReleasesSectionsAndEntries() {
        List<Changelog.Release> r = Changelog.parse(MD);
        assertEquals(2, r.size());
        assertEquals("1.0.16", r.get(0).version());
        assertEquals("1.0.16 (2026-11-27)", r.get(0).title());
        assertEquals(2, r.get(0).sections().size());
        assertEquals("New", r.get(0).sections().get(0).title());
        assertEquals(List.of("Icons on every menu button.", "What's new screen."), r.get(0).sections().get(0).entries());
        assertEquals(List.of("Privacy link."), r.get(0).sections().get(1).entries());
        assertEquals(3, r.get(0).allEntries().size());
    }

    @Test
    void entriesWithoutSectionGetAnUntitledOne() {
        Changelog.Release old = Changelog.parse(MD).get(1);
        assertEquals("", old.sections().get(0).title());
        assertEquals(List.of("Loose entry without a section."), old.allEntries());
    }

    @Test
    void emptyOrGarbageGivesNoReleases() {
        assertTrue(Changelog.parse("").isEmpty());
        assertTrue(Changelog.parse("- entry before any release\n### Section").isEmpty());
    }
}
