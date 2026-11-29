package dev.rclient.mods;

import java.util.List;
import java.util.Locale;

/** The Mods tab's search box and category chips. */
public final class ModFilter {
    public static final String[] CHIPS = {"ALL", "NEW", "HUD", "PVP", "MECHANIC"};

    private ModFilter() {}

    public static List<SolarMod> filter(List<? extends SolarMod> mods, String query, String chip) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return mods.stream()
                .filter(m -> q.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(q))
                .filter(m -> chip == null || chip.equals("ALL") || (chip.equals("NEW") ? m.isNew : m.category.name().equals(chip)))
                .map(m -> (SolarMod) m)
                .toList();
    }
}
