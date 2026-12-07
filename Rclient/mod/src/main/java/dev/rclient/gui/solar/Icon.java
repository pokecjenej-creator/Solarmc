package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** 16x16 white pixel icons from textures/gui_icons.png (one row, same order as here), tinted when drawn. */
public enum Icon {
    SINGLEPLAYER, MULTIPLAYER, WARDROBE, NEWS, ACCOUNTS, WEBSITE, MODS, OPTIONS,
    QUIT, BACK, RETRY, CHANGELOG, DISCORD, SCREENSHOTS, FOLDER, COIN,
    FRIENDS, PARTY, CROWN, CLUBS, CHAT, TROPHY, GIFT, WAYPOINT,
    // tools/gen_media_icons.py
    MUSIC, PLAY, PAUSE, PREV, NEXT, SEARCH, HUD, PROFILE;

    public static final int SIZE = 16;
    private static final ResourceLocation ATLAS = Gfx.id("rclient", "textures/gui_icons.png");

    public void draw(GuiGraphics ctx, int x, int y, int argb) {
        Gfx.blit(ctx, ATLAS, x, y, ordinal() * SIZE, 0, SIZE, SIZE, SIZE, SIZE, values().length * SIZE, SIZE, argb);
    }
}
