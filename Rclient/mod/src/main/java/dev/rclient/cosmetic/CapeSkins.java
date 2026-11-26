package dev.rclient.cosmetic;

import dev.rclient.compat.Gfx;
import net.minecraft.client.resources.PlayerSkin;

/** Builds a copy of a player's skin with the Rclient cape (and matching elytra) texture. */
public final class CapeSkins {
    private CapeSkins() {}

    public static PlayerSkin withCape(PlayerSkin s, String capeId) {
        var path = Gfx.id("rclient", "textures/capes/" + capeId + ".png");
        //? if >=1.21.9 {
        /*var tex = new net.minecraft.core.ClientAsset.ResourceTexture(Gfx.id("rclient", "capes/" + capeId), path);
        return new PlayerSkin(s.body(), tex, tex, s.model(), s.secure());
        *///?} else {
        return new PlayerSkin(s.texture(), s.textureUrl(), path, path, s.model(), s.secure());
        //?}
    }
}
