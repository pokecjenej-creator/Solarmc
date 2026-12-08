package dev.rclient.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MotionTest {
    @Test
    void aTransitionRunsFromStartToRestAndStays() {
        assertEquals(0f, Motion.transition(0), 0);
        float mid = Motion.transition(Motion.TRANSITION_MS / 2);
        assertTrue(mid > 0.5f && mid < 1f, "ease-out is past half way at half time: " + mid);
        assertEquals(1f, Motion.transition(Motion.TRANSITION_MS), 0);
        assertEquals(1f, Motion.transition(10_000), 0);
        assertEquals(0f, Motion.transition(-50), 0);
    }

    @Test
    void theNewScreenSettlesFromSlightlyBiggerUnderAFadingVeil() {
        assertTrue(Motion.screenScale(0f) > 1f, "never smaller than the window, so no edge shows");
        assertEquals(1f, Motion.screenScale(1f), 0);
        assertTrue(Motion.veilAlpha(0f) > 0.3f);
        assertEquals(0f, Motion.veilAlpha(1f), 0);
        assertTrue(Motion.veilAlpha(0.3f) > Motion.veilAlpha(0.6f));
    }

    @Test
    void onlyAMoveFromOneMenuToAnotherIsAnimated() {
        assertTrue(Motion.animates("TitleScreen", "JoinMultiplayerScreen", 5));
        assertFalse(Motion.animates(null, "PauseScreen", 5), "opening a menu from the game");
        assertFalse(Motion.animates("TitleScreen", "TitleScreen", 5), "a screen reopening itself to refresh");
        assertFalse(Motion.animates("TitleScreen", "OptionsScreen", 5_000), "the old one closed long ago");
        assertFalse(Motion.animates("TitleScreen", null, 5));
    }

    @Test
    void aWidgetSlidesInFromItsNearestEdge() {
        int sw = 400, sh = 300;
        // top left corner widget: nearest edge is the left one (x 2 < y 10)
        float[] d = Motion.slideFrom(2, 10, 50, 20, sw, sh, 0f);
        assertEquals(-52f, d[0], 0.01);
        assertEquals(0f, d[1], 0);
        // right side widget comes from the right
        d = Motion.slideFrom(340, 140, 50, 20, sw, sh, 0f);
        assertEquals(60f, d[0], 0.01);
        // bottom centre widget comes from below
        d = Motion.slideFrom(175, 270, 50, 20, sw, sh, 0f);
        assertEquals(0f, d[0], 0);
        assertEquals(30f, d[1], 0.01);
        // at rest no offset
        d = Motion.slideFrom(2, 10, 50, 20, sw, sh, 1f);
        assertEquals(0f, d[0], 0);
        assertEquals(0f, d[1], 0);
    }

    @Test
    void hudWidgetsComeInOneAfterAnotherWhenTheHudAppears() {
        Motion.HudIntro intro = new Motion.HudIntro();
        long t = 1_000_000;
        assertEquals(0f, intro.progress("fps", 0, t), 0);
        assertEquals(0f, intro.progress("cps", 1, t), 0);
        // one frame later the first one moves, the second waits for its turn
        t += 40;
        assertTrue(intro.progress("fps", 0, t) > 0);
        assertEquals(0f, intro.progress("cps", 1, t), 0);
        t += Motion.HUD_IN_MS + Motion.HUD_STAGGER_MS;
        assertEquals(1f, intro.progress("fps", 0, t), 0);
        assertEquals(1f, intro.progress("cps", 1, t), 0);
        // still drawn every frame: stays at rest
        for (int i = 0; i < 10; i++) {
            t += 16;
            assertEquals(1f, intro.progress("fps", 0, t), 0);
        }
    }

    @Test
    void aHiddenHudComesInAgainButAWidgetSeenEveryFrameDoesNot() {
        Motion.HudIntro intro = new Motion.HudIntro();
        long t = 5_000;
        t = frames(intro, "fps", t, 2_000);
        assertEquals(1f, intro.progress("fps", 0, t), 0);
        // F1 / world change: not drawn for a while
        t += Motion.HUD_GAP_MS + 1;
        assertEquals(0f, intro.progress("fps", 0, t), 0);
        // a widget turned on later starts on its own, the others stay put
        t = frames(intro, "fps", t, 2_000);
        assertEquals(0f, intro.progress("coords", 3, t), 0);
        assertEquals(1f, intro.progress("fps", 0, t), 0);
    }

    /** Draws widget {@code id} every 16 ms for {@code ms}; returns the time after. */
    private static long frames(Motion.HudIntro intro, String id, long t, long ms) {
        for (long end = t + ms; t < end; t += 16) intro.progress(id, 0, t);
        return t;
    }

    @Test
    void theSlideOvershootsALittleThenRests() {
        float max = 0;
        for (int i = 0; i <= 100; i++) max = Math.max(max, Motion.hudEase(i / 100f));
        assertTrue(max > 1f && max < 1.15f, "a small bounce: " + max);
        assertEquals(0f, Motion.hudEase(0f), 1e-6);
        assertEquals(1f, Motion.hudEase(1f), 1e-6);
    }

    @Test
    void theHotbarSelectorGlidesToTheNewSlotAndStops() {
        Motion.Glide g = new Motion.Glide();
        long t = 0;
        assertEquals(100, g.step(100, t), "starts where the slot is");
        t += 16_000_000L;
        int x = g.step(140, t);
        assertTrue(x > 100 && x < 140, "on its way: " + x);
        for (int i = 0; i < 30; i++) x = g.step(140, t += 16_000_000L);
        assertEquals(140, x, "arrives exactly");
    }

    @Test
    void aGlideAfterALongPauseJumpsInsteadOfCrawling() {
        Motion.Glide g = new Motion.Glide();
        g.step(100, 0);
        // the hotbar was not drawn for a second (a menu, F1): the selector is just where it should be
        assertEquals(160, g.step(160, 1_000_000_000L));
    }

    @Test
    void aNewChatLineRisesFromOneLineBelow() {
        assertEquals(9f, Motion.chatOffset(0, 9), 1e-4);
        float mid = Motion.chatOffset(Motion.CHAT_MS / 2, 9);
        assertTrue(mid > 0f && mid < 4.5f, "eased: " + mid);
        assertEquals(0f, Motion.chatOffset(Motion.CHAT_MS, 9), 0);
        assertEquals(0f, Motion.chatOffset(60_000, 9), 0);
    }
}
