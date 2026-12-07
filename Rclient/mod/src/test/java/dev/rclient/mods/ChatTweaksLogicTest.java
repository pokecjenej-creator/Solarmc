package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class ChatTweaksLogicTest {
    @Test
    void repeatedMessagesCountUp() {
        ChatStack s = new ChatStack();
        assertEquals(1, s.add("hi"));
        assertEquals(2, s.add("hi"));
        assertEquals(3, s.add("hi"));
        assertEquals(1, s.add("bye"));
        assertEquals(1, s.add("hi"));
    }

    @Test
    void blankLinesNeverStack() {
        ChatStack s = new ChatStack();
        assertEquals(1, s.add(""));
        assertEquals(1, s.add(" "));
        assertEquals(1, s.add("a"));
        assertEquals(1, s.add(""));
        assertEquals(1, s.add("a"));
    }

    @Test
    void resetStartsOver() {
        ChatStack s = new ChatStack();
        s.add("x");
        s.add("x");
        s.reset();
        assertEquals(1, s.add("x"));
    }

    @Test
    void suffixOnlyForRepeats() {
        assertEquals("", ChatStack.suffix(1));
        assertEquals(" (x3)", ChatStack.suffix(3));
    }

    @Test
    void timestampFormats() {
        LocalTime t = LocalTime.of(14, 5, 9);
        assertEquals("[14:05] ", ChatTime.H24.prefix(t));
        assertEquals("[14:05:09] ", ChatTime.H24_SECONDS.prefix(t));
        assertEquals("[2:05 PM] ", ChatTime.H12.prefix(t));
        assertEquals("[9:00 AM] ", ChatTime.H12.prefix(LocalTime.of(9, 0)));
    }

    // a 480 px high screen, chat scale 1, width option 1 (320 px), spacing 0 (9 px lines), 20 lines a page
    private static int line(double x, double y, int scroll, int count) {
        return ChatLines.lineAt(x, y, 480, 1.0, 1.0, 0.0, scroll, 20, count);
    }

    @Test
    void bottomLineIsJustAboveTheInputBox() {
        assertEquals(0, line(10, 480 - 40 - 1, 0, 5));
        assertEquals(0, line(10, 480 - 40 - 8, 0, 5));
        assertEquals(1, line(10, 480 - 40 - 10, 0, 5));
        assertEquals(-1, line(10, 480 - 39, 0, 5)); // the input box
    }

    @Test
    void noLineAboveTheMessagesOrRightOfTheChat() {
        assertEquals(-1, line(10, 480 - 40 - 9 * 5 - 1, 0, 5));
        assertEquals(-1, line(400, 480 - 41, 0, 5));
    }

    @Test
    void scrollingShiftsTheLine() {
        assertEquals(7, line(10, 480 - 41, 7, 30));
    }

    @Test
    void chatScaleAndSpacingCount() {
        // scale 0.5: 4.5 px per line on screen
        assertEquals(2, ChatLines.lineAt(10, 480 - 40 - 10, 480, 0.5, 1.0, 0.0, 0, 20, 10));
        // spacing 1: 18 px lines
        assertEquals(0, ChatLines.lineAt(10, 480 - 40 - 17, 480, 1.0, 1.0, 1.0, 0, 20, 10));
    }

    @Test
    void linesMapToTheirMessage() {
        // newest message has 2 lines (0 bottom, 1), then a 1-line message (2), then a 3-line one (3 bottom, 4, 5)
        boolean[] end = {true, false, true, true, false, false};
        assertEquals(0, ChatLines.messageOf(0, i -> end[i]));
        assertEquals(0, ChatLines.messageOf(1, i -> end[i]));
        assertEquals(1, ChatLines.messageOf(2, i -> end[i]));
        assertEquals(2, ChatLines.messageOf(3, i -> end[i]));
        assertEquals(2, ChatLines.messageOf(5, i -> end[i]));
    }
}
