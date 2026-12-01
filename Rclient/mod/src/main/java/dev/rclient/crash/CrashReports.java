package dev.rclient.crash;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Crash report logic with no Minecraft classes (unit-tested): which report is new since the last start, removing
 * the player's name and home folder from the text, the size cap and the mod list.
 */
public final class CrashReports {
    private CrashReports() {}

    public static final String USER = "<user>";
    public static final int MAX_BYTES = 256 * 1024;
    public static final int MAX_MODS_CHARS = 32 * 1024;
    /** On the very first start with this feature, only crashes from the last day are offered. */
    public static final long FIRST_RUN_MAX_AGE_MS = 24L * 60 * 60 * 1000;

    /** A vanilla crash report file name: crash-2026-11-30_12.34.56-client.txt (these sort by time). */
    public static boolean isReportName(String name) {
        return name != null && name.startsWith("crash-") && name.endsWith(".txt");
    }

    /** The newest report name, or null. */
    public static String newest(Collection<String> names) {
        String best = null;
        for (String n : names) if (isReportName(n) && (best == null || n.compareTo(best) > 0)) best = n;
        return best;
    }

    /**
     * Whether to offer sending the newest report. lastSeen is the newest name seen at an earlier start (null if
     * there was none). On the first start with this feature (firstRun) only a report younger than a day counts, so
     * old crashes aren't brought up.
     */
    public static boolean isNew(String lastSeen, boolean firstRun, String newest, long newestModifiedMs, long nowMs) {
        if (newest == null) return false;
        if (firstRun) return nowMs - newestModifiedMs <= FIRST_RUN_MAX_AGE_MS;
        return lastSeen == null || newest.compareTo(lastSeen) > 0;
    }

    /**
     * Removes the home folder path (any slash style), the OS user name inside Users/home paths, the Minecraft name
     * and the player's UUID, replacing each with {@code <user>}. Also hides an access token if one slipped in.
     */
    public static String redact(String text, String playerName, String uuid, String home, String osUser) {
        String s = text;
        if (home != null && home.length() >= 3) {
            String h = home.replaceAll("[\\\\/]+$", "");
            String back = h.replace('/', '\\'), fwd = h.replace('\\', '/'), escaped = back.replace("\\", "\\\\");
            for (String form : new String[] {escaped, back, fwd}) {
                s = Pattern.compile(Pattern.quote(form), Pattern.CASE_INSENSITIVE).matcher(s).replaceAll(Matcher.quoteReplacement(USER));
            }
        }
        if (osUser != null && !osUser.isBlank()) {
            s = Pattern.compile("([\\\\/]+(?:Users|home)[\\\\/]+)" + Pattern.quote(osUser) + "(?=[\\\\/\\s\"':;,)]|$)",
                    Pattern.CASE_INSENSITIVE | Pattern.MULTILINE).matcher(s).replaceAll("$1" + Matcher.quoteReplacement(USER));
        }
        if (playerName != null && playerName.length() >= 3) {
            s = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(playerName) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE)
                    .matcher(s).replaceAll(Matcher.quoteReplacement(USER));
        }
        if (uuid != null && !uuid.isBlank()) {
            String dashed = uuid.toLowerCase(Locale.ROOT), plain = dashed.replace("-", "");
            for (String form : new String[] {dashed, plain}) {
                if (form.length() >= 32) {
                    s = Pattern.compile(Pattern.quote(form), Pattern.CASE_INSENSITIVE).matcher(s).replaceAll(Matcher.quoteReplacement(USER));
                }
            }
        }
        s = s.replaceAll("(?i)(--accessToken\\s+)\\S+", "$1<hidden>");
        return s;
    }

    /** Cuts the text to at most maxBytes of UTF-8 (on a character boundary) and says so at the end. */
    public static String cap(String text, int maxBytes) {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        if (b.length <= maxBytes) return text;
        String note = "\n[cut: the report was too long]";
        int limit = maxBytes - note.getBytes(StandardCharsets.UTF_8).length;
        int end = 0, bytes = 0;
        while (end < text.length()) {
            int cp = text.codePointAt(end);
            int n = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + n > limit) break;
            bytes += n;
            end += Character.charCount(cp);
        }
        return text.substring(0, end) + note;
    }

    /** The "Fabric Mods:" list from the report's system details, one mod per line ("" if there is none). */
    public static String mods(String report) {
        String[] lines = report.split("\\r?\\n");
        StringBuilder out = new StringBuilder();
        int base = -1;
        for (String line : lines) {
            if (base < 0) {
                if (line.trim().startsWith("Fabric Mods:")) base = indent(line);
                continue;
            }
            if (line.isBlank()) continue;
            if (indent(line) <= base) break;
            if (out.length() + line.length() > MAX_MODS_CHARS) break;
            out.append(line.trim()).append('\n');
        }
        return out.toString().trim();
    }

    private static int indent(String line) {
        int n = 0;
        while (n < line.length() && (line.charAt(n) == ' ' || line.charAt(n) == '\t')) n++;
        return n;
    }
}
