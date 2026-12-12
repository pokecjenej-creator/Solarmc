package dev.rclient.gui;

import dev.rclient.compat.Gfx;
import dev.rclient.mods.SolarMods;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * Smooth moves between menus (switch "Screen transitions" in SolarConfig settings): when one menu opens another, the
 * new one settles from slightly bigger under a dark veil that fades away, instead of cutting. Menus opened from the
 * game, inventories and chat stay instant. The numbers are in {@link Motion}.
 */
public final class ScreenTransitions {
    private ScreenTransitions() {}

    private static Screen current;
    private static String closedClass;
    private static long closedAt;
    /** Waiting for the new screen's first frame (init can take a while); then the time it was first drawn. */
    private static boolean pending;
    private static long startedAt;
    private static boolean pushed;

    public static void init() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            // per-screen listeners are cleared on every init (also a resize), so they are added again each time
            if (screen != current) {
                String name = screen.getClass().getName();
                pending = SolarMods.GLOBAL.screenTransitions.get() && !instant(screen)
                        && Motion.animates(closedClass, name, System.currentTimeMillis() - closedAt);
                startedAt = 0;
                current = screen;
            }
            ScreenEvents.remove(screen).register(ScreenTransitions::closed);
            ScreenEvents.beforeRender(screen).register((s, ctx, mx, my, delta) -> before(s, ctx));
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> after(s, ctx));
        });
    }

    private static boolean instant(Screen s) {
        return s instanceof AbstractContainerScreen<?> || s instanceof ChatScreen;
    }

    private static void closed(Screen s) {
        closedClass = s.getClass().getName();
        closedAt = System.currentTimeMillis();
        if (s == current) current = null;
    }

    private static float progress(Screen s) {
        if (s != current) return 1f;
        long now = System.currentTimeMillis();
        if (pending) {
            pending = false;
            startedAt = now;
        }
        return startedAt == 0 ? 1f : Motion.transition(now - startedAt);
    }

    private static void before(Screen s, GuiGraphics ctx) {
        float p = progress(s);
        pushed = p < 1f;
        if (!pushed) return;
        float cx = s.width / 2f, cy = s.height / 2f;
        Gfx.push(ctx);
        Gfx.translate(ctx, cx, cy);
        Gfx.scale(ctx, Motion.screenScale(p));
        Gfx.translate(ctx, -cx, -cy);
    }

    private static void after(Screen s, GuiGraphics ctx) {
        if (!pushed) return;
        pushed = false;
        Gfx.pop(ctx);
        float p = s == current && startedAt != 0 ? Motion.transition(System.currentTimeMillis() - startedAt) : 1f;
        int a = Math.round(255 * Motion.veilAlpha(p));
        if (a > 0) ctx.fill(0, 0, s.width, s.height, a << 24 | 0x07070B);
    }
}
