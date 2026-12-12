package dev.rclient.cosmetic;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Every Solar cape id and how animated capes pick their frame. Plain Java (no Minecraft classes), so the 1.8.9 mod
 * shares it. Textures are assets/rclient/textures/capes/&lt;texture&gt;.png.
 */
public final class CapeCatalog {
    private CapeCatalog() {}

    private static final Set<String> KNOWN = Set.of(
            "classic", "bronze", "silver", "gold", "reaper", "legend", "recruiter", "ambassador",
            // Cosmetics Store capes
            "aurora", "ember", "ocean", "nebula", "sakura", "obsidian",
            // Corrupted Universe community event capes
            "cu_rift", "cu_core",
            // animated store capes (frames in ANIMATED)
            "anim_plasma", "anim_pulse", "anim_rain", "anim_inferno",
            // 1.0.20
            "thunder", "forest", "royal", "checker", "honey", "anim_aurora", "anim_galaxy", "anim_waves",
            // 1.0.22
            "cape_sunrise", "cape_desert", "cape_circuit", "cape_mountain", "cape_coral", "cape_camo", "cape_stripes",
            "cape_paw", "cape_moon", "cape_blue_fire", "cape_maple", "cape_pixel", "cape_marble", "cape_glacier",
            "cape_dragon_scale", "cape_mushroom", "cape_hearts", "anim_fireworks", "anim_lava_lamp", "anim_storm",
            "anim_warp", "anim_rainbow", "anim_winter", "anim_heartbeat", "anim_swirl",
            // special capes, never sold: unlocked by a player tag or for one player (cosmetics/make-special-capes.py)
            "cape_beta", "cape_admin", "cape_owner", "cape_myval",
            // 1.0.37 owner + admins: LilReaper6 and VETRIXX build a snowman (Rclient/launcher/home-scene/make_scene.py)
            "cape_snowman",
            // 1.0.39 Solar+ from 300 Kč a month (cosmetics/make-solar-plus.py)
            "cape_solar_plus",
            // 1.0.40 Wexro's own cape (his 64x32 texture; server special-capes.ts lets only him wear it)
            "cape_wexro",
            // 1.0.35 advent calendar, door 24 (cosmetics/make-winter-cape.py)
            "xmas_snow_cape",
            // 1.0.45 (cosmetics/make-anim-capes.py)
            "anim_xmas_lights", "anim_snow_night", "anim_fireplace", "anim_tree_lights", "anim_shooting_star",
            "anim_matrix", "anim_bubbles", "anim_disco", "anim_candle", "anim_lighthouse",
            "cape_xmas_tree", "cape_gingerbread", "cape_candy_cane", "cape_present", "cape_reindeer", "cape_snowflake",
            "cape_ornaments", "cape_north_pole", "cape_sweater", "cape_holly", "cape_palms", "cape_cherry_tree",
            "cape_volcano", "cape_deep_sea", "cape_neon_grid", "cape_tiger", "cape_skyline", "cape_ice_cream",
            "cape_lemon", "cape_chess");

    /** Animated capes: id -> frame count (textures capes/&lt;id&gt;_&lt;n&gt;.png, made by cosmetics/make-anim-capes.py). */
    public static final Map<String, Integer> ANIMATED = Stream.concat(
            Stream.of("anim_plasma", "anim_pulse", "anim_rain", "anim_inferno", "anim_aurora", "anim_galaxy", "anim_waves",
                    "anim_fireworks", "anim_lava_lamp", "anim_storm", "anim_warp", "anim_rainbow", "anim_winter",
                    "anim_heartbeat", "anim_swirl", "anim_xmas_lights", "anim_snow_night", "anim_fireplace",
                    "anim_tree_lights", "anim_shooting_star", "anim_matrix", "anim_bubbles", "anim_disco", "anim_candle",
                    "anim_lighthouse").map(id -> Map.entry(id, 8)),
            // the special capes are HD (640x320) with 16 frames, a 2 second loop
            Stream.concat(
                    Stream.of("cape_beta", "cape_admin", "cape_owner", "cape_myval", "xmas_snow_cape", "cape_solar_plus").map(id -> Map.entry(id, 16)),
                    // the snowman cape tells a 12 second story: 60 frames, 200 ms each (FRAME_MS_OF)
                    Stream.of(Map.entry("cape_snowman", 60))))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    private static final long FRAME_MS = 125;
    /** Animated capes whose frames last longer than {@link #FRAME_MS}. */
    private static final Map<String, Long> FRAME_MS_OF = Map.of("cape_snowman", 200L);

    public static boolean isKnown(String capeId) {
        return capeId != null && KNOWN.contains(capeId);
    }

    /** Texture name (without .png) to draw for a cape at time {@code nowMs}: animated capes switch frame every 125 ms (or their own FRAME_MS_OF). */
    public static String frameTexture(String capeId, long nowMs) {
        Integer frames = ANIMATED.get(capeId);
        if (frames == null) return capeId;
        long frameMs = FRAME_MS_OF.getOrDefault(capeId, FRAME_MS);
        return capeId + "_" + (nowMs / frameMs) % frames;
    }
}
