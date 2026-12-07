package dev.rclient.mods;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Chat timestamp formats. */
public enum ChatTime {
    H24("HH:mm", "14:05"),
    H24_SECONDS("HH:mm:ss", "14:05:09"),
    H12("h:mm a", "2:05 PM");

    private final DateTimeFormatter format;
    private final String label;

    ChatTime(String pattern, String label) {
        this.format = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH);
        this.label = label;
    }

    /** "[14:05] " for the start of a chat line. */
    public String prefix(LocalTime t) {
        return "[" + format.format(t) + "] ";
    }

    @Override public String toString() { return label; }
}
