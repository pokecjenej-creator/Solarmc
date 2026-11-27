package dev.rclient.cosmetic;

import dev.rclient.compat.Gfx;
import net.minecraft.client.resources.PlayerSkin;

import java.util.Map;

/** Builds a copy of a player's skin with the Rclient cape (and matching elytra) texture. */
public final class CapeSkins {
    private CapeSkins() {}

    /** Animated capes: id -> frame count (textures capes/<id>_<n>.png, made by cosmetics/make-anim-capes.py). */
    static final Map<String, Integer> ANIMATED = java.util.stream.Stream.of(
            "anim_plasma", "anim_pulse", "anim_rain", "anim_inferno", "anim_aurora", "anim_galaxy", "anim_waves",
            "anim_fireworks", "anim_lava_lamp", "anim_storm", "anim_warp", "anim_rainbow", "anim_winter",
            "anim_heartbeat", "anim_swirl").collect(java.util.stream.Collectors.toUnmodifiableMap(id -> id, id -> 8));
    private static final long FRAME_MS = 125;

    /** The skin without any cape or elytra texture (wings and backpacks take the back). */
    public static PlayerSkin withoutCape(PlayerSkin s) {
        //? if >=1.21.9 {
        /*return new PlayerSkin(s.body(), null, null, s.model(), s.secure());
        *///?} else {
        return new PlayerSkin(s.texture(), s.textureUrl(), null, null, s.model(), s.secure());
        //?}
    }

    public static PlayerSkin withCape(PlayerSkin s, String capeId) {
        // getSkin is asked every frame, so an animated cape simply points at the frame for the current time
        Integer frames = ANIMATED.get(capeId);
        String tex = frames == null ? capeId : capeId + "_" + (System.currentTimeMillis() / FRAME_MS) % frames;
        var path = Gfx.id("rclient", "textures/capes/" + tex + ".png");
        //? if >=1.21.9 {
        /*var asset = new net.minecraft.core.ClientAsset.ResourceTexture(Gfx.id("rclient", "capes/" + tex), path);
        return new PlayerSkin(s.body(), asset, asset, s.model(), s.secure());
        *///?} else {
        return new PlayerSkin(s.texture(), s.textureUrl(), path, path, s.model(), s.secure());
        //?}
    }
}
