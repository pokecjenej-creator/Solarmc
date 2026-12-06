package dev.rclient.mods;

/**
 * Stacking of repeated chat messages: a message that repeats the one just before it replaces it with a count,
 * "Hello (x3)". Blank lines (servers use them as spacers) never stack.
 */
public final class ChatStack {
    private String last;
    private int count;

    /** The count for this message: 1 for a new message, 2 or more when it repeats the previous one. */
    public int add(String text) {
        if (text == null || text.isBlank()) {
            reset();
            return 1;
        }
        if (text.equals(last)) {
            count++;
        } else {
            last = text;
            count = 1;
        }
        return count;
    }

    /** Forget the last message (chat cleared, or the stacked line was deleted). */
    public void reset() {
        last = null;
        count = 0;
    }

    /** " (x3)" for a count above 1, otherwise "". */
    public static String suffix(int count) {
        return count > 1 ? " (x" + count + ")" : "";
    }
}
