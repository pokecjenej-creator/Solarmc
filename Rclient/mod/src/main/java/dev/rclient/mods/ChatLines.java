package dev.rclient.mods;

import java.util.function.IntPredicate;

/**
 * Where the mouse is in the open chat, worked out the same way vanilla's chat does (lines counted up from 40 pixels
 * above the bottom of the screen, newest line first), so a click can be matched to a message.
 */
public final class ChatLines {
    private ChatLines() {}

    /** Vanilla: chat lines start this far above the bottom of the screen. */
    public static final int BOTTOM_MARGIN = 40;

    /**
     * Index in the chat's wrapped lines (0 = newest, bottom) under the mouse, or -1 when the mouse isn't on a line.
     *
     * @param chatScale    the Chat Text Size option
     * @param chatWidthOpt the Chat Width option (0..1)
     * @param lineSpacing  the Line Spacing option (0..1)
     * @param scroll       how far the chat is scrolled up, in lines
     */
    public static int lineAt(double mouseX, double mouseY, int guiHeight, double chatScale, double chatWidthOpt,
                             double lineSpacing, int scroll, int linesPerPage, int lineCount) {
        if (chatScale <= 0) return -1;
        int lineHeight = (int) (9.0 * (lineSpacing + 1.0));
        int width = (int) Math.floor(chatWidthOpt * 280.0 + 40.0);
        double x = mouseX / chatScale - 4.0;
        double y = (guiHeight - mouseY - BOTTOM_MARGIN) / (chatScale * lineHeight);
        if (x < -4.0 || x > Math.floor(width / chatScale)) return -1;
        int visible = Math.min(linesPerPage, lineCount);
        if (y < 0.0 || y >= visible) return -1;
        int i = (int) Math.floor(y + scroll);
        return i >= 0 && i < lineCount ? i : -1;
    }

    /**
     * Message number (0 = newest) a wrapped line belongs to. {@code endOfEntry} tells for each line whether it is the
     * last (bottom) line of its message, which is the lowest index of that message's lines.
     */
    public static int messageOf(int line, IntPredicate endOfEntry) {
        int m = -1;
        for (int i = 0; i <= line; i++) if (endOfEntry.test(i)) m++;
        return Math.max(0, m);
    }
}
