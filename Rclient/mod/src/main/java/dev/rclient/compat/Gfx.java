package dev.rclient.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Version-independent 2D drawing helpers. All Minecraft-version differences in HUD/GUI
 * drawing live here (Stonecutter conditions), so modules can stay identical on every version.
 */
public final class Gfx {
    private Gfx() {}

    public static void push(GuiGraphics g) {
        //? if >=1.21.6 {
        /*g.pose().pushMatrix();
        *///?} else {
        g.pose().pushPose();
        //?}
    }

    public static void pop(GuiGraphics g) {
        //? if >=1.21.6 {
        /*g.pose().popMatrix();
        *///?} else {
        g.pose().popPose();
        //?}
    }

    public static void translate(GuiGraphics g, float x, float y) {
        //? if >=1.21.6 {
        /*g.pose().translate(x, y);
        *///?} else {
        g.pose().translate(x, y, 0);
        //?}
    }

    public static void scale(GuiGraphics g, float s) {
        //? if >=1.21.6 {
        /*g.pose().scale(s, s);
        *///?} else {
        g.pose().scale(s, s, 1f);
        //?}
    }

    /** Draw on top of other GUI layers (only needed before 1.21.6, which layers by draw order). */
    public static void liftZ(GuiGraphics g, float z) {
        //? if <1.21.6
        g.pose().translate(0, 0, z);
    }

    /** Textured quad: region (u,v,rw,rh) of a tw x th texture drawn at x,y with size w,h, tinted ARGB. */
    public static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, float u, float v, int w, int h,
                            int rw, int rh, int tw, int th, int argb) {
        //? if >=1.21.6 {
        /*g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, rw, rh, tw, th, argb);
        *///?} elif >=1.21.2 {
        g.blit(net.minecraft.client.renderer.RenderType::guiTextured, tex, x, y, u, v, w, h, rw, rh, tw, th, argb);
        //?} else {
        /*g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(tex, x, y, w, h, u, v, rw, rh, tw, th);
        g.setColor(1f, 1f, 1f, 1f);
        *///?}
    }

    /** 1px rectangle outline (renderOutline is gone in newer versions). */
    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** F1 pressed: HUD hidden. (26.2+ HUD elements are already skipped by the game.) */
    public static boolean hudHidden() {
        //? if >=26.2 {
        /*return false;
        *///?} else {
        return net.minecraft.client.Minecraft.getInstance().options.hideGui;
        //?}
    }

    /** Is this GLFW key held right now (works while a screen is open). */
    public static boolean keyDown(int key) {
        //? if >=26.3 {
        /*return com.mojang.blaze3d.platform.InputConstants.isKeyDown(key);
        *///?} elif >=1.21.9 {
        /*return com.mojang.blaze3d.platform.InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow(), key);
        *///?} else {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(), key);
        //?}
    }

    public static ResourceLocation id(String ns, String path) {
        return ResourceLocation.fromNamespaceAndPath(ns, path);
    }
}
