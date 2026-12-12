package dev.rclient.gui.solar;

import dev.rclient.RClient;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;

import java.io.File;
import java.net.URI;
import java.util.Locale;

/** Shared look and actions for the Solar menu screens. */
public final class SolarUi {
    public static final String WEBSITE = "https://solarmc.fun";
    public static final String DISCORD = "https://discord.gg/E5XSaURdcv";

    private SolarUi() {}

    /** Screen heading: yellow icon and title, then a line that fades out to the right. */
    public static void header(GuiGraphics ctx, Font font, int x, int w, Icon icon, String title) {
        icon.draw(ctx, x, 10, Theme.YELLOW);
        ctx.drawString(font, title, x + Icon.SIZE + 5, 14, Theme.YELLOW, true);
        fadeLine(ctx, x, 30, w);
    }

    public static void fadeLine(GuiGraphics ctx, int x, int y, int w) {
        int steps = Math.max(1, w / 4);
        for (int i = 0; i < steps; i++) {
            int x0 = x + i * w / steps, x1 = x + (i + 1) * w / steps;
            ctx.fill(x0, y, x1, y + 1, Theme.withAlpha(Theme.YELLOW, 0.8f * (1f - (float) i / steps)));
        }
    }

    /** Translucent panel with a thin yellow top edge. */
    public static void panel(GuiGraphics ctx, int x, int y, int w, int h) {
        ctx.fill(x, y, x + w, y + h, 0x99000000);
        ctx.fill(x, y, x + w, y + 1, 0xAAFFC400);
        ctx.fill(x, y + h - 1, x + w, y + h, 0x22FFFFFF);
    }

    /** Filled rectangle with rounded corners (radius r, drawn as pixel rows). */
    public static void round(GuiGraphics ctx, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
            ctx.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
            ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            ctx.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
        ctx.fill(x, y + r, x + w, y + h - r, color);
    }

    /** Rounded rectangle with a 1px border: the border colour under a fill inset by one pixel. */
    public static void roundBorder(GuiGraphics ctx, int x, int y, int w, int h, int r, int fill, int border) {
        round(ctx, x, y, w, h, r, border);
        round(ctx, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
    }

    /** Vertical gradient (top colour to bottom colour), as rows; for small areas. */
    public static void gradient(GuiGraphics ctx, int x, int y, int w, int h, int top, int bottom) {
        for (int i = 0; i < h; i++) {
            ctx.fill(x, y + i, x + w, y + i + 1, dev.rclient.util.Theme.lerp(top, bottom, h <= 1 ? 0 : (float) i / (h - 1)));
        }
    }

    /** Moves {@code current} toward {@code target} smoothly; {@code speed} per second (frame-rate independent). */
    public static float approach(float current, float target, float dtSeconds, float speed) {
        float k = 1f - (float) Math.exp(-speed * Math.max(0f, Math.min(0.25f, dtSeconds)));
        float v = current + (target - current) * k;
        return Math.abs(v - target) < 0.002f ? target : v;
    }

    /** {@code s} cut to {@code max} pixels with an ellipsis. */
    public static String fit(Font font, String s, int max) {
        if (font.width(s) <= max) return s;
        int end = s.length();
        while (end > 0 && font.width(s.substring(0, end)) + font.width("…") > max) end--;
        return s.substring(0, end) + "…";
    }

    /** Like {@link #fit} for text drawn in bold, which is a pixel wider per letter. */
    public static String fitBold(Font font, String s, int max) {
        return fit(font, s, max - s.length());
    }

    public static void openLink(Screen from, String url) {
        ConfirmLinkScreen.confirmLinkNow(from, URI.create(url));
    }

    /** Opens the game's screenshots folder in the system file manager (created if missing). */
    public static void openScreenshots() {
        openPath(new File(Minecraft.getInstance().gameDirectory, "screenshots").toPath());
    }

    /** Opens a folder (created if missing) in the file manager, or a file in its default app. */
    public static void openPath(java.nio.file.Path path) {
        File dir = path.toFile();
        //noinspection ResultOfMethodCallIgnored
        if (!dir.isFile()) dir.mkdirs();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String[] cmd = os.contains("win") ? new String[] {"explorer", dir.getAbsolutePath()}
                : os.contains("mac") ? new String[] {"open", dir.getAbsolutePath()}
                : new String[] {"xdg-open", dir.getAbsolutePath()};
        try {
            new ProcessBuilder(cmd).start();
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't open {}: {}", dir, e.toString());
        }
    }
}
