package dev.rclient.cosmetic;

import dev.rclient.compat.Gfx;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The small Solar Client sun shown before the names of Solar Client players (tab list and name tags).
 * It is one glyph (U+E000) of the bitmap font rclient:badge (textures/font/solar_badge.png, made by
 * tools/gen_solar_badge.py), so it renders inline wherever the game draws a name. Client-side only.
 */
public final class SolarBadge {
    private SolarBadge() {}

    private static final String GLYPH = "";
    /** One badge component per colour (the glyph is white; the text colour tints it, see {@link BadgeColors}). */
    private static final java.util.Map<Integer, Component> BADGES = new java.util.concurrent.ConcurrentHashMap<>();
    /** Characters the small tag font (rclient:small, tools/gen_small_font.py) has; others use the normal font. */
    private static final String SMALL_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?.,-_':/+&#()[]*\u2605\u2665 ";
    private static final int MAX_TAGS = 3;

    private static Component badge(int rgb) {
        return BADGES.computeIfAbsent(rgb, c -> {
            Style style = Style.EMPTY.withColor(c)
                    //? if >=1.21.9 {
                    /*.withFont(new net.minecraft.network.chat.FontDescription.Resource(Gfx.id("rclient", "badge")));
                    *///?} else {
                    .withFont(Gfx.id("rclient", "badge"));
                    //?}
            return Component.literal(GLYPH).setStyle(style);
        });
    }

    /** name with the badge in front if this player uses Solar Client (returns name unchanged otherwise). */
    public static Component decorate(UUID uuid, Component name) {
        if (name == null || !CapeManager.isSolar(uuid) || has(name)) return name;
        MutableComponent out = Component.empty().append(badge(BadgeColors.rgb(CapeManager.badgeFor(uuid)))).append(" ");
        return out.append(name);
    }

    /** Name tags: the badge in front and the player's Solar club tag after the name ("<sun> LilReaper6 [SUN]"). */
    public static Component decorateNameTag(UUID uuid, Component name) {
        Component out = decorate(uuid, name);
        dev.rclient.solar.ClubsJson.Tag club = CapeManager.clubFor(uuid);
        if (out == null || club == null) return out;
        return Component.empty().append(out).append(" ").append(clubTag(club));
    }

    /**
     * Tab list: the badge in front, then the name, the player's Solar club tag and their tags, in small coloured
     * capitals (e.g. "<sun> LilReaper6 [SUN] OWNER"). Tags show for every player the server lists, Solar badge or not.
     */
    public static Component decorateTab(UUID uuid, Component name) {
        Component out = decorate(uuid, name);
        List<CapeManager.Tag> tags = CapeManager.tagsFor(uuid);
        dev.rclient.solar.ClubsJson.Tag club = CapeManager.clubFor(uuid);
        if (out == null || (tags.isEmpty() && club == null)) return out;
        MutableComponent full = Component.empty().append(out);
        if (club != null) full.append(" ").append(clubTag(club));
        for (int i = 0; i < Math.min(MAX_TAGS, tags.size()); i++) {
            full.append(" ").append(tag(tags.get(i)));
        }
        return full;
    }

    private static Component clubTag(dev.rclient.solar.ClubsJson.Tag club) {
        return tag(new CapeManager.Tag("[" + club.tag() + "]", club.rgb()));
    }

    /** One tag in small capitals; letters the small font lacks fall back to the normal font, same colour. */
    private static Component tag(CapeManager.Tag tag) {
        String text = Normalizer.normalize(tag.text(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
        Style small = smallStyle().withColor(tag.rgb());
        Style normal = Style.EMPTY.withColor(tag.rgb());
        MutableComponent out = Component.empty();
        StringBuilder run = new StringBuilder();
        boolean runSmall = true;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            boolean s = SMALL_CHARS.indexOf(cp) >= 0;
            if (run.length() > 0 && s != runSmall) {
                out.append(Component.literal(run.toString()).setStyle(runSmall ? small : normal));
                run.setLength(0);
            }
            runSmall = s;
            run.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        if (run.length() > 0) out.append(Component.literal(run.toString()).setStyle(runSmall ? small : normal));
        return out;
    }

    private static Style smallStyle() {
        return Style.EMPTY
                //? if >=1.21.9 {
                /*.withFont(new net.minecraft.network.chat.FontDescription.Resource(Gfx.id("rclient", "small")));
                *///?} else {
                .withFont(Gfx.id("rclient", "small"));
                //?}
    }

    /** Already decorated (e.g. a name built from another decorated name). */
    private static boolean has(Component name) {
        return name.getString().startsWith(GLYPH);
    }
}
