package dev.rclient.mods.impl;

import dev.rclient.compat.Keys;
import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;

import java.util.List;

/**
 * Toggle Sprint / Toggle Sneak: the same toggle the vanilla Accessibility options give the sprint and sneak keys
 * (ToggleKeyMappingMixin switches the vanilla key into toggle mode), plus a small HUD line. The toggle pauses while
 * flying, like a released key; nothing is pressed for the player.
 */
public final class ToggleSprint extends TextHudMod {
    public final Setting.Bool toggleSprint = add(new Setting.Bool("toggleSprint", "Toggle sprint", true));
    public final Setting.Bool toggleSneak = add(new Setting.Bool("toggleSneak", "Toggle sneak", false));
    public final Setting.Bool showHud = add(new Setting.Bool("showHud", "Show HUD text", true));

    private boolean sprintWas, sneakWas;

    public ToggleSprint() {
        super("togglesprint", "Toggle Sprint", Category.MECHANIC, true);
        brackets.set(true);
    }

    @Override public String description() { return "Press sprint or sneak once to keep it on."; }

    @Override public String glyph() { return "TS"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.BOTTOM_LEFT, 4, 4, 1f); }

    @Override
    public void resetSettings() {
        super.resetSettings();
        brackets.set(true);
    }

    /** Called from ToggleKeyMapping: should this vanilla key act as a toggle now (besides vanilla's own option)? */
    public boolean wantsToggle(KeyMapping k) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.options == null) return false;
        if (k == mc.options.keySprint) return toggleSprint.get() && !paused(mc);
        if (k == mc.options.keyShift) return toggleSneak.get() && !paused(mc);
        return false;
    }

    /** Flying (creative or spectator): sprint/sneak toggles pause so you don't race or sink while flying. */
    private static boolean paused(Minecraft mc) {
        LocalPlayer p = mc.player;
        return p != null && p.getAbilities().flying;
    }

    /**
     * Once a tick: when our toggle stops applying (flying, option or mod turned off) while the key was left toggled
     * on, the key is let go, unless it's really held or the vanilla toggle option is on.
     */
    public void tick(Minecraft mc) {
        if (mc.options == null) return;
        sprintWas = release(mc.options.keySprint, sprintWas, mc.options.toggleSprint().get());
        sneakWas = release(mc.options.keyShift, sneakWas, mc.options.toggleCrouch().get());
    }

    private boolean release(KeyMapping k, boolean was, boolean vanillaToggle) {
        boolean now = wantsToggle(k);
        if (was && !now && !vanillaToggle && k.isDown() && !Keys.physicallyDown(k)) k.setDown(false);
        return now;
    }

    private boolean toggled(KeyMapping k, boolean vanillaToggle) {
        return k.isDown() && (vanillaToggle || wantsToggle(k));
    }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("Sprinting (Toggled)");
        LocalPlayer p = mc.player;
        if (p == null || p.getAbilities().flying) return List.of();
        KeyMapping sneak = mc.options.keyShift, sprint = mc.options.keySprint;
        if (sneak.isDown()) return List.of(toggled(sneak, mc.options.toggleCrouch().get()) && !Keys.physicallyDown(sneak)
                ? "Sneaking (Toggled)" : "Sneaking (Key held)");
        if (sprint.isDown()) return List.of(toggled(sprint, mc.options.toggleSprint().get()) && !Keys.physicallyDown(sprint)
                ? "Sprinting (Toggled)" : "Sprinting (Key held)");
        if (p.isSprinting()) return List.of("Sprinting");
        return List.of();
    }

    @Override
    public int width() {
        return showing() ? super.width() : 0;
    }

    @Override
    public int height() {
        return showing() ? super.height() : 0;
    }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        if (preview || showing()) super.draw(ctx, preview);
    }

    /** Something to show now (the HUD editor always shows the sample). */
    private boolean showing() {
        if (previewing) return true;
        Minecraft mc = Minecraft.getInstance();
        if (!showHud.get() || mc.player == null) return false;
        return !lines(mc, false).isEmpty();
    }
}
