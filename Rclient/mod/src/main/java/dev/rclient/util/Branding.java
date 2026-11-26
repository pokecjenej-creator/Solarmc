package dev.rclient.util;

import dev.rclient.compat.Gfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** The logged-in player's own name and skin face, shown on the loading and title screens. */
public final class Branding {
    private Branding() {}

    //? if >=1.21.9 {
    /*private static java.util.concurrent.CompletableFuture<java.util.Optional<net.minecraft.world.entity.player.PlayerSkin>> lookup;
    private static java.util.UUID lookupFor;
    *///?}

    /** The account name of whoever is playing (not hard-coded). */
    public static String playerName() {
        return Minecraft.getInstance().getUser().getName();
    }

    /** Skin texture of the logged-in player; the default skin until it has loaded. */
    public static ResourceLocation playerSkin() {
        Minecraft mc = Minecraft.getInstance();
        var profile = mc.getGameProfile();
        //? if >=1.21.9 {
        /*// re-fetch after an in-game account switch
        java.util.UUID id = mc.getUser().getProfileId();
        if (lookup == null || !id.equals(lookupFor)) {
            lookup = mc.getSkinManager().get(profile);
            lookupFor = id;
        }
        var loaded = lookup.getNow(java.util.Optional.empty());
        var skin = loaded.orElseGet(() -> DefaultPlayerSkin.get(profile));
        return skin.body().texturePath();
        *///?} else {
        return mc.getSkinManager().getInsecureSkin(profile).texture();
        //?}
    }

    /** Draws the player's skin face (base + hat layer) at size px. */
    public static void drawHead(GuiGraphics ctx, int x, int y, int size) {
        ResourceLocation skin;
        try {
            skin = playerSkin();
        } catch (Throwable t) {
            return; // skin system not ready yet (very early loading screen)
        }
        Gfx.blit(ctx, skin, x, y, 8, 8, size, size, 8, 8, 64, 64, 0xFFFFFFFF);
        Gfx.blit(ctx, skin, x, y, 40, 8, size, size, 8, 8, 64, 64, 0xFFFFFFFF);
    }
}
