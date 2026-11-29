package net.minecraft.client.gui.screens.multiplayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Solar Client: the gold "SOLAR PARTNERS" header above the partner server rows (see dev.rclient.mixin.ServerSelectionListMixin).
 * It lives in Minecraft's package because ServerSelectionList.Entry#matches is package-private from 1.21.9.
 */
public class SolarPartnersHeader extends ServerSelectionList.Entry {
    private static final Component TEXT = Component.literal("★ SOLAR PARTNERS");
    private static final int GOLD = 0xFFFFC400;

    private void draw(GuiGraphics ctx, int left, int top, int width, int height) {
        Font font = Minecraft.getInstance().font;
        int tw = font.width(TEXT);
        int cx = left + width / 2;
        int y = top + (height - 8) / 2;
        ctx.drawString(font, TEXT, cx - tw / 2, y, GOLD, true);
        int lineY = y + 4;
        ctx.fill(left + 4, lineY, cx - tw / 2 - 6, lineY + 1, 0x80FFC400);
        ctx.fill(cx + tw / 2 + 6, lineY, left + width - 4, lineY + 1, 0x80FFC400);
    }

    //? if >=1.21.9 {
    /*@Override
    //? if >=26.1 {
    /^public void extractContent(GuiGraphics ctx, int mouseX, int mouseY, boolean hovered, float partialTick) {
    ^///?} else {
    public void renderContent(GuiGraphics ctx, int mouseX, int mouseY, boolean hovered, float partialTick) {
    //?}
        draw(ctx, getContentX(), getContentY(), getContentWidth(), getContentHeight());
    }

    @Override
    //? if >=26.2 {
    /^protected boolean matches(ServerSelectionList.Entry other) {
    ^///?} else {
    boolean matches(ServerSelectionList.Entry other) {
    //?}
        return other instanceof SolarPartnersHeader;
    }

    @Override
    public void join() {}
    *///?} else {
    @Override
    public void render(GuiGraphics ctx, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
        draw(ctx, left, top, width, height);
    }
    //?}

    @Override
    public Component getNarration() {
        return TEXT;
    }
}
