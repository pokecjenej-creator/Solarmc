package dev.rclient.mods.impl;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.compat.Keys;
import dev.rclient.compat.Textures;
import dev.rclient.gui.solar.Icon;
import dev.rclient.gui.solar.SolarUi;
import dev.rclient.media.MediaSession;
import dev.rclient.media.MediaState;
import dev.rclient.mods.Category;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.util.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Music Player: the song Spotify (or any player in Windows' media controls) is playing, with its cover and progress, on
 * the HUD; play/pause, next and previous from its Solar Settings page or from keys (Controls, Solar Client, unbound by
 * default). Reads the system media controls (MediaSession), so it needs no Spotify account or API key.
 */
public final class MusicPlayer extends HudMod {
    public enum Layout { FULL, COMPACT }

    public static final MediaSession SESSION = new MediaSession();
    private static final MediaState SAMPLE = new MediaState("Spotify.exe", "Solar Sunrise", "Solar Client", "Game Test",
            true, 72_000, 200_000, 0, null);
    private static final int FULL_W = 172, FULL_H = 44, COVER = 36;

    public final Setting.Choice<Layout> layout = add(new Setting.Choice<>("layout", "Layout", Layout.FULL));
    public final Setting.Bool onlySpotify = add(new Setting.Bool("onlySpotify", "Only Spotify", false));
    public final Setting.Bool showCover = add(new Setting.Bool("showCover", "Album cover", true));
    public final Setting.Bool showProgress = add(new Setting.Bool("showProgress", "Progress bar", true));
    public final Setting.Bool hideIdle = add(new Setting.Bool("hideIdle", "Hide when nothing plays", true));
    public final Setting.Bool background = add(new Setting.Bool("background", "Background", true));
    public final Setting.Color accent = add(new Setting.Color("accent", "Accent color", Theme.YELLOW));

    private KeyMapping playKey, nextKey, prevKey;
    private ResourceLocation cover;

    public MusicPlayer() {
        super("musicplayer", "Music Player", Category.HUD, true, false);
        addAction(new Action("previous", "Previous track", "Previous", "", SESSION::previous));
        addAction(new Action("toggle", "Play or pause", "Play / Pause", "", SESSION::togglePlay));
        addAction(new Action("next", "Next track", "Next", "", SESSION::next));
    }

    @Override public String glyph() { return "MP"; }

    @Override public String description() { return "Now playing from Spotify or any media player, with controls."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.BOTTOM_RIGHT, 4, 4, 1f); }

    public void registerKeys() {
        playKey = Keys.register("key.rclient.music_toggle", Keys.UNBOUND);
        nextKey = Keys.register("key.rclient.music_next", Keys.UNBOUND);
        prevKey = Keys.register("key.rclient.music_previous", Keys.UNBOUND);
    }

    /** Every client tick: keeps the media reader running while the player is on, and handles its keys. */
    public void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (enabled()) SESSION.want(onlySpotify.get(), now);
        SESSION.tick(now);
        if (playKey == null) return;
        while (playKey.consumeClick()) SESSION.togglePlay();
        while (nextKey.consumeClick()) SESSION.next();
        while (prevKey.consumeClick()) SESSION.previous();
    }

    /** Keeps the reader running while something else shows the player (its Solar Settings page). */
    public void keepAlive() {
        SESSION.want(onlySpotify.get(), System.currentTimeMillis());
    }

    /** What to show: sample values in the HUD editor, otherwise the live state. */
    public MediaState shown(boolean preview) {
        MediaState s = SESSION.state();
        if (preview && !s.present()) return SAMPLE;
        return s;
    }

    /** The cover texture of the current track (null: none, draw the placeholder). Client thread. */
    public ResourceLocation cover() {
        byte[] art = SESSION.takeArt();
        if (art != null) {
            Textures.release(cover);
            cover = null;
            if (art.length > 0) {
                try {
                    cover = Textures.register(new Textures.Scaled(art, 96, 96));
                } catch (Exception e) {
                    RClient.LOG.debug("Music player cover failed: {}", e.toString());
                }
            }
        }
        return cover;
    }

    private boolean hidden() {
        return hideIdle.get() && !previewing && !SESSION.state().present();
    }

    @Override
    public int width() {
        if (hidden()) return 0;
        if (layout.get() == Layout.FULL) return showCover.get() ? FULL_W : FULL_W - COVER - 4;
        Font font = Minecraft.getInstance().font;
        return Math.min(220, font.width(compactText(shown(previewing))) + 22);
    }

    @Override
    public int height() {
        if (hidden()) return 0;
        return layout.get() == Layout.FULL ? FULL_H : 16;
    }

    private static String compactText(MediaState s) {
        if (!s.present()) return "Nothing playing";
        return s.artist().isEmpty() ? s.title() : s.title() + " - " + s.artist();
    }

    private int accent() {
        int a = accent.get();
        return a >>> 24 == 0 ? a | 0xFF000000 : a;
    }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        if (hidden()) return;
        Font font = Minecraft.getInstance().font;
        MediaState s = shown(preview);
        long now = s == SAMPLE ? 0 : System.currentTimeMillis();
        int w = width(), h = height();
        if (background.get()) SolarUi.round(ctx, 0, 0, w, h, 4, 0xB0101014);
        if (layout.get() == Layout.COMPACT) {
            (s.playing() ? Icon.PLAY : Icon.PAUSE).draw(ctx, 2, 0, accent());
            ctx.drawString(font, SolarUi.fit(font, compactText(s), w - 22), 19, 4, Theme.TEXT, true);
            if (showProgress.get() && s.durationMs() > 0) {
                ctx.fill(2, h - 1, 2 + Math.round((w - 4) * s.progressAt(now)), h, accent());
            }
            return;
        }
        int tx = 4;
        if (showCover.get()) {
            drawCover(ctx, 4, 4, COVER, s == SAMPLE ? null : cover(), accent());
            tx = COVER + 9;
        }
        int tw = w - tx - 5;
        if (!s.present()) {
            ctx.drawString(font, "Nothing playing", tx, 10, Theme.TEXT, true);
            ctx.drawString(font, SolarUi.fit(font, SESSION.problem().isEmpty() ? "Play a song in Spotify" : SESSION.problem(), tw),
                    tx, 22, Theme.TEXT_DIM, false);
            return;
        }
        ctx.drawString(font, SolarUi.fit(font, s.title(), tw - 10), tx, 5, Theme.TEXT, true);
        drawState(ctx, w - 10, 5, s.playing(), accent());
        ctx.drawString(font, SolarUi.fit(font, s.artist().isEmpty() ? s.appName() : s.artist(), tw), tx, 16, Theme.TEXT_DIM, false);
        if (showProgress.get() && s.durationMs() > 0) {
            String a = MediaState.time(s.positionAt(now)), b = MediaState.time(s.durationMs());
            int by = h - 9;
            ctx.fill(tx, by, tx + tw, by + 2, 0x40FFFFFF);
            ctx.fill(tx, by, tx + Math.round(tw * s.progressAt(now)), by + 2, accent());
            Gfx.push(ctx);
            Gfx.translate(ctx, tx, by - 9);
            Gfx.scale(ctx, 0.75f);
            ctx.drawString(font, a, 0, 0, Theme.TEXT_DIM, false);
            ctx.drawString(font, b, Math.round(tw / 0.75f) - font.width(b), 0, Theme.TEXT_DIM, false);
            Gfx.pop(ctx);
        }
    }

    /** A small play triangle or pause bars, drawn with fills (crisp at any HUD scale). */
    private static void drawState(GuiGraphics ctx, int x, int y, boolean playing, int color) {
        if (playing) {
            for (int i = 0; i < 4; i++) ctx.fill(x + i, y + i, x + i + 1, y + 7 - i, color);
        } else {
            ctx.fill(x, y, x + 2, y + 7, color);
            ctx.fill(x + 4, y, x + 6, y + 7, color);
        }
    }

    /** The album cover, or a Solar placeholder (gradient with a note) when the track has none. */
    public static void drawCover(GuiGraphics ctx, int x, int y, int size, ResourceLocation tex, int accent) {
        if (tex != null) {
            Gfx.blit(ctx, tex, x, y, 0, 0, size, size, 96, 96, 96, 96, 0xFFFFFFFF);
            return;
        }
        SolarUi.gradient(ctx, x, y, size, size, Theme.lerp(accent, 0xFF000000, 0.35f), Theme.lerp(accent, 0xFF000000, 0.8f));
        Icon.MUSIC.draw(ctx, x + (size - Icon.SIZE) / 2, y + (size - Icon.SIZE) / 2, 0xE0FFFFFF);
    }
}
