package dev.rclient.emote;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * config/solar-emotes.json: your favourite emotes (starred in the wheel) and the ones you played last. The wheel
 * shows favourites first, then recent ones, then the rest, so what you use is on the first page.
 */
public final class EmotePrefs {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** How many recently played emotes are remembered. */
    public static final int RECENT_MAX = 8;

    public List<String> favorites = new ArrayList<>();
    public List<String> recent = new ArrayList<>();
    private transient Path file;

    public static EmotePrefs parse(String json) {
        EmotePrefs p = null;
        try {
            p = GSON.fromJson(json, EmotePrefs.class);
        } catch (RuntimeException ignored) {
            // broken file: start empty
        }
        if (p == null) p = new EmotePrefs();
        if (p.favorites == null) p.favorites = new ArrayList<>();
        if (p.recent == null) p.recent = new ArrayList<>();
        p.favorites.removeIf(id -> id == null || id.isBlank());
        p.recent.removeIf(id -> id == null || id.isBlank());
        return p;
    }

    public static EmotePrefs load(Path file) {
        EmotePrefs p;
        try {
            p = Files.isRegularFile(file) ? parse(Files.readString(file, StandardCharsets.UTF_8)) : new EmotePrefs();
        } catch (IOException e) {
            p = new EmotePrefs();
        }
        p.file = file;
        return p;
    }

    public boolean favorite(String id) {
        return favorites.contains(id);
    }

    /** Stars or unstars an emote. */
    public void toggleFavorite(String id) {
        if (!favorites.remove(id)) favorites.add(id);
        save();
    }

    /** An emote was played: it moves to the front of the recent list. */
    public void played(String id) {
        recent.remove(id);
        recent.add(0, id);
        while (recent.size() > RECENT_MAX) recent.remove(recent.size() - 1);
        save();
    }

    /** The owned emotes in wheel order: favourites, then recently played, then the rest as they came. */
    public List<String> order(List<String> owned) {
        Set<String> out = new LinkedHashSet<>();
        for (String id : favorites) if (owned.contains(id)) out.add(id);
        for (String id : recent) if (owned.contains(id)) out.add(id);
        out.addAll(owned);
        return new ArrayList<>(out);
    }

    private void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // read-only config: the order just isn't kept
        }
    }
}
