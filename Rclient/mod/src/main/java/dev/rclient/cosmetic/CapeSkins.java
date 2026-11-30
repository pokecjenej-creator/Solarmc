package dev.rclient.cosmetic;

import dev.rclient.compat.Gfx;
import net.minecraft.client.resources.PlayerSkin;

import java.util.Map;

/** Builds a copy of a player's skin with the Rclient cape (and matching elytra) texture. */
public final class CapeSkins {
    private CapeSkins() {}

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
        String tex = CapeCatalog.frameTexture(capeId, System.currentTimeMillis());
        var path = Gfx.id("rclient", "textures/capes/" + tex + ".png");
        //? if >=1.21.9 {
        /*var asset = new net.minecraft.core.ClientAsset.ResourceTexture(Gfx.id("rclient", "capes/" + tex), path);
        return new PlayerSkin(s.body(), asset, asset, s.model(), s.secure());
        *///?} else {
        return new PlayerSkin(s.texture(), s.textureUrl(), path, path, s.model(), s.secure());
        //?}
    }
}
