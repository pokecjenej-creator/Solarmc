package dev.rclient.mods;

import net.minecraft.client.gui.GuiGraphics;

/**
 * A Solar mod that draws a movable widget on the HUD. {@link #draw} paints at 0,0 in unscaled pixels; the caller
 * translates and scales it to the widget's {@link HudPosition}. Never name a method here {@code render(} (the 26.x
 * build renames those).
 */
public abstract class HudMod extends SolarMod {
    protected HudMod(String id, String name, Category category, boolean isNew, boolean defaultEnabled) {
        super(id, name, category, isNew, defaultEnabled);
    }

    /** Set before width()/height()/draw(): true in the HUD editor (sample values). */
    protected boolean previewing;

    public void previewing(boolean p) { previewing = p; }

    /** Unscaled size of the widget as it will be drawn now. */
    public abstract int width();

    public abstract int height();

    /** Draws the widget at 0,0. {@code preview}: the HUD editor or no world, so show sample values. */
    public abstract void draw(GuiGraphics ctx, boolean preview);

    /** Where the widget starts before the player moves it. */
    public HudPosition defaultPosition() {
        return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 4, 1f);
    }

    /** Current position (saved, or the default). */
    public HudPosition position() {
        return SolarMods.position(this);
    }
}
