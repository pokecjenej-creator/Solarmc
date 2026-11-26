package dev.rclient.cosmetic;

import dev.rclient.compat.Gfx;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.UUID;

/**
 * The small Solar Client sun shown before the names of Solar Client players (tab list and name tags).
 * It is one glyph (U+E000) of the bitmap font rclient:badge (textures/font/solar_badge.png, made by
 * tools/gen_solar_badge.py), so it renders inline wherever the game draws a name. Client-side only.
 */
public final class SolarBadge {
    private SolarBadge() {}

    private static final String GLYPH = "";
    private static Component badge;

    private static Component badge() {
        if (badge == null) {
            Style style = Style.EMPTY.withColor(0xFFFFFF)
                    //? if >=1.21.9 {
                    /*.withFont(new net.minecraft.network.chat.FontDescription.Resource(Gfx.id("rclient", "badge")));
                    *///?} else {
                    .withFont(Gfx.id("rclient", "badge"));
                    //?}
            badge = Component.literal(GLYPH).setStyle(style);
        }
        return badge;
    }

    /** name with the badge in front if this player uses Solar Client (returns name unchanged otherwise). */
    public static Component decorate(UUID uuid, Component name) {
        if (name == null || !CapeManager.isSolar(uuid) || has(name)) return name;
        MutableComponent out = Component.empty().append(badge()).append(" ");
        return out.append(name);
    }

    /** Already decorated (e.g. a name built from another decorated name). */
    private static boolean has(Component name) {
        return name.getString().startsWith(GLYPH);
    }
}
