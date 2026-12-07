package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.HudProfiles;
import dev.rclient.mods.SolarMods;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Edit HUD Layout: every enabled Solar HUD widget with sample values. Drag to move (snaps to a 4px grid, the screen
 * edges and the centre lines), drag the corner handle or scroll to resize.
 * The widgets' options are on their cards in SolarConfig.
 */
public class HudEditorScreen extends Screen {
    private static final int HANDLE = 6, SNAP = 4;

    private final Screen parent;
    private HudMod dragging;
    private boolean resizing;
    private int offX, offY, startX, startY, startW;
    private float startScale;
    private boolean guideX, guideY;

    public HudEditorScreen(Screen parent) {
        this(parent, Component.literal("Edit HUD Layout"));
    }

    protected HudEditorScreen(Screen parent, Component title) {
        super(title);
        this.parent = parent;
    }

    @Override
    protected void init() {
        SolarMods.editing = true;
        addButtons();
    }

    /** The buttons at the bottom (the Right Shift screen has its own, see {@link SolarHomeScreen}). */
    protected void addButtons() {
        int bw = 100, y = height - 28;
        addRenderableWidget(new SolarButton(width / 2 - bw - 2, y, bw, 18, Component.literal("Reset positions"), () -> {
            SolarMods.resetPositions();
            for (HudMod m : SolarMods.hudMods()) SolarMods.setPosition(m, m.defaultPosition());
        }));
        addRenderableWidget(new SolarButton(width / 2 + 2, y, bw, 18, Component.literal("Done"), this::onClose));
    }

    private List<HudMod> shown() {
        return SolarMods.hudMods().stream().filter(HudMod::enabled).toList();
    }

    private HudMod at(double mx, double my) {
        List<HudMod> l = shown();
        for (int i = l.size() - 1; i >= 0; i--) {
            int[] b = SolarMods.box(l.get(i), width, height, true);
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return l.get(i);
        }
        return null;
    }

    private boolean onHandle(HudMod m, double mx, double my) {
        int[] b = SolarMods.box(m, width, height, true);
        return mx >= b[0] + b[2] - HANDLE && my >= b[1] + b[3] - HANDLE;
    }

    // ---- mouse (signatures differ before / after 1.21.9) ----

    //? if >=1.21.9 {
    /*@Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        return press(e.x(), e.y(), e.button());
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) {
        if (dragging != null) { drag(e.x(), e.y()); return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) {
        release();
        return super.mouseReleased(e);
    }
    *///?} else {
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        return press(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging != null) { drag(mx, my); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        release();
        return super.mouseReleased(mx, my, button);
    }
    //?}

    private boolean press(double mx, double my, int button) {
        HudMod m = at(mx, my);
        if (m == null) return false;
        if (button != 0) return false;
        int[] b = SolarMods.box(m, width, height, true);
        dragging = m;
        resizing = onHandle(m, mx, my);
        offX = (int) mx - b[0];
        offY = (int) my - b[1];
        startX = b[0];
        startY = b[1];
        startW = Math.max(1, b[2]);
        startScale = m.position().scale;
        return true;
    }

    private void drag(double mx, double my) {
        HudMod m = dragging;
        if (resizing) {
            float s = startScale * (startW + ((float) mx - (startX + startW))) / startW;
            place(m, startX, startY, s, false);
            return;
        }
        place(m, (int) mx - offX, (int) my - offY, m.position().scale, true);
    }

    /** Stores the widget with its top-left at x,y, snapping when moving. */
    private void place(HudMod m, int x, int y, float scale, boolean snap) {
        float s = Math.max(HudPosition.MIN_SCALE, Math.min(HudPosition.MAX_SCALE, scale));
        SolarMods.setPosition(m, m.position().withScale(s));
        int[] b = SolarMods.box(m, width, height, true);
        int w = b[2], h = b[3];
        guideX = guideY = false;
        if (snap) {
            x = HudPosition.snap(x);
            y = HudPosition.snap(y);
            if (Math.abs(x) < SNAP) x = 0;
            if (Math.abs(x + w - width) < SNAP) x = width - w;
            if (Math.abs(x + w / 2 - width / 2) < SNAP) { x = width / 2 - w / 2; guideX = true; }
            if (Math.abs(y) < SNAP) y = 0;
            if (Math.abs(y + h - height) < SNAP) y = height - h;
            if (Math.abs(y + h / 2 - height / 2) < SNAP) { y = height / 2 - h / 2; guideY = true; }
        }
        x = Math.max(0, Math.min(width - w, x));
        y = Math.max(0, Math.min(height - h, y));
        SolarMods.setPosition(m, HudPosition.fromPixel(x, y, w, h, width, height, s));
    }

    private void release() {
        dragging = null;
        resizing = false;
        guideX = guideY = false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        HudMod m = at(mx, my);
        if (m == null) return super.mouseScrolled(mx, my, scrollX, scrollY);
        int[] b = SolarMods.box(m, width, height, true);
        place(m, b[0], b[1], m.position().scale + (float) Math.signum(scrollY) * 0.1f, false);
        return true;
    }

    @Override
    public void onClose() {
        SolarMods.save();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void removed() {
        SolarMods.editing = false;
        super.removed();
    }

    /** True: the game is blurred behind the widgets (the Right Shift screen); false: it stays sharp (the editor). */
    protected boolean blurGame() {
        return false;
    }

    /** Drawn over the background and under the widgets (the Right Shift screen's logo). */
    protected void drawBackdrop(GuiGraphics ctx, int mouseX, int mouseY) {}

    protected Screen parent() {
        return parent;
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (blurGame()) super.renderBackground(ctx, mouseX, mouseY, delta);
        else ctx.fill(0, 0, width, height, mc.level == null ? 0xFF101010 : 0x50000000);
        for (int gx = 0; gx < width; gx += 16) ctx.fill(gx, 0, gx + 1, height, 0x0DFFFFFF);
        for (int gy = 0; gy < height; gy += 16) ctx.fill(0, gy, width, gy + 1, 0x0DFFFFFF);
        if (guideX) ctx.fill(width / 2, 0, width / 2 + 1, height, 0xAAFFC400);
        if (guideY) ctx.fill(0, height / 2, width, height / 2 + 1, 0xAAFFC400);
        drawBackdrop(ctx, mouseX, mouseY);

        if (SolarMods.CROSSHAIR.enabled()) SolarMods.CROSSHAIR.drawAt(ctx, (width - 1) / 2, (height - 1) / 2);
        HudMod hover = dragging != null ? dragging : at(mouseX, mouseY);
        for (HudMod m : shown()) {
            SolarMods.drawWidget(ctx, m, true, width, height);
            int[] b = SolarMods.box(m, width, height, true);
            boolean hot = m == hover;
            dashed(ctx, b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, hot ? Theme.YELLOW : 0x88FFFFFF);
            if (hot) {
                ctx.fill(b[0] + b[2] - HANDLE + 1, b[1] + b[3] - HANDLE + 1, b[0] + b[2] + 1, b[1] + b[3] + 1, Theme.YELLOW);
                String label = m.name + "  " + Math.round(m.position().scale * 100) + "%";
                int ly = b[1] > 12 ? b[1] - 11 : b[1] + b[3] + 3;
                ctx.drawString(font, label, b[0], ly, Theme.YELLOW, true);
            }
        }
        String hint = shown().isEmpty() ? "Turn on a Solar HUD mod in Solar Settings to place it here."
                : "Drag to move  •  drag the corner or scroll to resize";
        int hy = height - 46;
        ctx.fill(width / 2 - font.width(hint) / 2 - 6, hy - 3, width / 2 + font.width(hint) / 2 + 6, hy + 11, 0xAA000000);
        ctx.drawString(font, hint, (width - font.width(hint)) / 2, hy, Theme.TEXT, false);
        // which layout this is: each server can have its own
        String layout = SolarMods.GLOBAL.hudPerServer.get()
                ? (HudProfiles.DEFAULT.equals(SolarMods.layoutName()) ? "Layout: singleplayer & menus" : "Layout for " + SolarMods.layoutName())
                : "One layout for every server";
        ctx.fill(width / 2 - font.width(layout) / 2 - 6, 6, width / 2 + font.width(layout) / 2 + 6, 20, 0xAA000000);
        ctx.drawString(font, layout, (width - font.width(layout)) / 2, 9, Theme.YELLOW, false);
    }

    private static void dashed(GuiGraphics ctx, int x, int y, int w, int h, int color) {
        for (int i = 0; i < w; i += 4) {
            ctx.fill(x + i, y, x + Math.min(w, i + 2), y + 1, color);
            ctx.fill(x + i, y + h - 1, x + Math.min(w, i + 2), y + h, color);
        }
        for (int i = 0; i < h; i += 4) {
            ctx.fill(x, y + i, x + 1, y + Math.min(h, i + 2), color);
            ctx.fill(x + w - 1, y + i, x + w, y + Math.min(h, i + 2), color);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
