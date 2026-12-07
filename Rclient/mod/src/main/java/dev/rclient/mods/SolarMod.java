package dev.rclient.mods;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A built-in Solar Client mod: a card in SolarConfig with an on/off switch and options. */
public abstract class SolarMod {
    public final String id, name;
    public final Category category;
    /** Shown under the NEW filter chip. */
    public final boolean isNew;
    private final boolean defaultEnabled;
    private boolean enabled;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final List<Action> actions = new ArrayList<>();

    /** A button on the mod's SolarConfig page (e.g. "Apply" for a performance preset). Never saved. */
    public record Action(String id, String title, String button, String description, Runnable run) {}

    protected SolarMod(String id, String name, Category category, boolean isNew, boolean defaultEnabled) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.isNew = isNew;
        this.defaultEnabled = defaultEnabled;
        this.enabled = defaultEnabled;
    }

    public boolean enabled() { return enabled; }
    public void setEnabled(boolean on) { enabled = on; }
    public boolean defaultEnabled() { return defaultEnabled; }
    public List<Setting<?>> settings() { return Collections.unmodifiableList(settings); }

    public List<Action> actions() { return Collections.unmodifiableList(actions); }

    protected Action addAction(Action a) {
        actions.add(a);
        return a;
    }

    /** False for cards that only hold buttons (no on/off switch on the card). */
    public boolean hasSwitch() { return true; }

    protected <S extends Setting<?>> S add(S s) {
        settings.add(s);
        return s;
    }

    /** One-line description under the name in the Options screen. */
    public String description() { return ""; }

    /** Short card icon text until the mod has art. */
    public String glyph() {
        String[] w = name.split(" ");
        return w.length > 1 ? "" + w[0].charAt(0) + w[1].charAt(0) : name.substring(0, Math.min(2, name.length()));
    }

    /** Settings back to their defaults (the enabled flag is kept). */
    public void resetSettings() {
        for (Setting<?> s : settings) s.reset();
    }
}
