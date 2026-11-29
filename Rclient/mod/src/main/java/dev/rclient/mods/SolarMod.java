package dev.rclient.mods;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A built-in Solar Client mod: a card in the Solar Mods menu with an on/off toggle and options. */
public abstract class SolarMod {
    public final String id, name;
    public final Category category;
    /** Shown under the NEW filter chip. */
    public final boolean isNew;
    private final boolean defaultEnabled;
    private boolean enabled;
    private final List<Setting<?>> settings = new ArrayList<>();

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
