package dev.rclient.mods;

import java.util.ArrayList;
import java.util.List;

/** Resource pack display: the packs worth showing, top pack first, with readable names. */
public final class ResourcePackNames {
    private ResourcePackNames() {}

    /** A selected pack: its id ("file/Faithful.zip", "vanilla", ...) and title. */
    public record Pack(String id, String title) {}

    /**
     * True for packs every player has: the game's own and the mods' resources (Fabric gives each mod's resources a
     * pack). Only packs the player picked or a server or world sent count: files ("file/..."), "server", "world", and
     * the two optional vanilla packs.
     */
    public static boolean builtIn(String id) {
        if (id == null) return true;
        return !(id.startsWith("file/") || id.startsWith("server") || id.startsWith("world")
                || id.equals("programmer_art") || id.equals("high_contrast"));
    }

    /** "§6Faithful 32x.zip" -> "Faithful 32x". */
    public static String clean(String title) {
        if (title == null) return "";
        String s = title.replaceAll("§.", "").trim();
        if (s.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) s = s.substring(0, s.length() - 4).trim();
        return s;
    }

    /**
     * Names to show, top pack first. {@code selected} is in the game's order (lowest priority first); at most
     * {@code max} names.
     */
    public static List<String> shown(List<Pack> selected, int max) {
        List<String> out = new ArrayList<>();
        for (int i = selected.size() - 1; i >= 0 && out.size() < max; i--) {
            Pack p = selected.get(i);
            if (builtIn(p.id())) continue;
            String name = clean(p.title());
            if (!name.isEmpty()) out.add(name);
        }
        return out;
    }
}
