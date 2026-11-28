package dev.rclient.solar;

import java.util.Locale;

/**
 * What the friends sync tells the Solar server about where you play (plain Java). Private and LAN addresses never
 * leave the game, and nothing but "hidden" is sent while "Hide my server" is on.
 */
public final class Presence {
    private Presence() {}

    /** where: menu, singleplayer, multiplayer, realms, private or hidden; server only for multiplayer. */
    public record Report(String where, String server) {}

    public static Report classify(boolean singleplayer, boolean realms, String address, boolean hide) {
        if (singleplayer) return new Report("singleplayer", null);
        if (realms) return new Report("realms", null);
        if (address == null || address.isBlank()) return new Report("menu", null);
        if (hide) return new Report("hidden", null);
        String normalized = normalize(address);
        if (normalized == null || isPrivate(host(normalized))) return new Report("private", null);
        return new Report("multiplayer", normalized);
    }

    /** Lower case, no trailing dots, default port 25565 dropped; null if empty. */
    public static String normalize(String address) {
        if (address == null) return null;
        String s = address.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return null;
        String host = s, port = "";
        if (s.startsWith("[")) {
            int end = s.indexOf(']');
            if (end < 0) return null;
            host = s.substring(1, end);
            if (s.length() > end + 1 && s.charAt(end + 1) == ':') port = s.substring(end + 2);
        } else if (s.indexOf(':') >= 0 && s.indexOf(':') == s.lastIndexOf(':')) {
            host = s.substring(0, s.indexOf(':'));
            port = s.substring(s.indexOf(':') + 1);
        }
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.isEmpty()) return null;
        if (port.equals("25565")) port = "";
        String shown = host.contains(":") ? "[" + host + "]" : host;
        return port.isEmpty() ? shown : shown + ":" + port;
    }

    /** The host part of a normalized address. */
    static String host(String normalized) {
        if (normalized.startsWith("[")) return normalized.substring(1, normalized.indexOf(']'));
        int colon = normalized.indexOf(':');
        return colon < 0 ? normalized : normalized.substring(0, colon);
    }

    /** True for addresses only reachable on your own network (LAN, localhost, private ranges, bare host names). */
    public static boolean isPrivate(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.equals("localhost") || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".lan")) return true;
        if (h.contains(":")) {
            return h.equals("::1") || h.equals("::") || h.matches("^fe[89ab].*") || h.matches("^f[cd].*");
        }
        if (!h.contains(".")) return true;
        String[] p = h.split("\\.");
        if (p.length == 4 && h.matches("[0-9.]+")) {
            int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
            return a == 0 || a == 10 || a == 127 || (a == 169 && b == 254) || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168) || (a == 100 && b >= 64 && b <= 127);
        }
        return false;
    }
}
