package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.compat.Textures;
import dev.rclient.screenshots.ScreenshotFiles;
import dev.rclient.screenshots.ScreenshotFiles.Shot;
import dev.rclient.screenshots.ScreenshotUpload;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Screenshot gallery: a grid of the PNGs in .minecraft/screenshots (newest first), and a big view with
 * newer/older, open folder, share link and delete. Thumbnails are decoded on a background thread only for the rows
 * on screen (plus a page around them) and every texture is freed when the screen closes.
 */
public class ScreenshotsScreen extends Screen {
    private static final int GAP = 6, LABEL_H = 12, THUMB_W = 256, THUMB_H = 144, BIG_W = 1600, BIG_H = 900;
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Solar screenshots");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private record Tex(ResourceLocation id, int w, int h) {}

    private final Screen parent;
    private List<Shot> shots = List.of();
    private final Map<Path, Tex> thumbs = new HashMap<>();
    private final Set<Path> failed = new HashSet<>();
    private final Set<Path> pending = new HashSet<>();
    private volatile Set<Path> wanted = Set.of();
    private volatile boolean closed;
    private boolean confirming;
    private int scroll; // first visible row
    private int viewing = -1; // index in shots, -1 = grid
    private Tex big;
    private Path bigPath;
    private boolean busy;
    private String message;
    private int messageColor = Theme.TEXT_DIM;

    public ScreenshotsScreen(Screen parent) {
        super(Component.literal("Screenshots"));
        this.parent = parent;
    }

    private static Path dir() {
        return new File(Minecraft.getInstance().gameDirectory, "screenshots").toPath();
    }

    // ---------------- layout ----------------

    private int gridW() {
        return Math.min(width - 32, 620);
    }

    private int cols() {
        return Math.max(2, (gridW() + GAP) / (120 + GAP));
    }

    private int cellW() {
        return (gridW() - (cols() - 1) * GAP) / cols();
    }

    private int cellH() {
        return cellW() * 9 / 16 + LABEL_H;
    }

    private int gridTop() {
        return 64;
    }

    private int visibleRows() {
        return Math.max(1, (height - 36 - gridTop() + GAP) / (cellH() + GAP));
    }

    private int totalRows() {
        return (shots.size() + cols() - 1) / cols();
    }

    @Override
    protected void init() {
        closed = false;
        confirming = false;
        shots = ScreenshotFiles.list(dir());
        if (viewing >= shots.size()) viewing = shots.size() - 1;
        scroll = Math.max(0, Math.min(scroll, totalRows() - visibleRows()));
        if (viewing >= 0) initViewer();
        else initGrid();
        addRenderableWidget(new SolarButton((width - gridW()) / 2, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), () -> {
            if (viewing >= 0) {
                viewing = -1;
                rebuildWidgets();
            } else {
                onClose();
            }
        }));
    }

    private void initGrid() {
        int x = (width - gridW()) / 2;
        addRenderableWidget(new SolarButton(x, 38, 110, 20, Icon.FOLDER, Component.literal("Open folder"), SolarUi::openScreenshots));
        int cols = cols(), cw = cellW(), ch = cellH();
        int first = scroll * cols, last = Math.min(shots.size(), (scroll + visibleRows()) * cols);
        for (int i = first; i < last; i++) {
            int r = (i - first) / cols, c = (i - first) % cols;
            int index = i;
            addRenderableWidget(new ThumbButton(x + c * (cw + GAP), gridTop() + r * (ch + GAP), cw, ch, shots.get(i), () -> open(index)));
        }
        // keep a page around the visible rows, free the rest
        int page = visibleRows() * cols;
        Set<Path> keep = new HashSet<>();
        for (int i = Math.max(0, first - page); i < Math.min(shots.size(), last + page); i++) keep.add(shots.get(i).path());
        wanted = keep;
        thumbs.entrySet().removeIf(e -> {
            if (keep.contains(e.getKey())) return false;
            Textures.release(e.getValue().id());
            return true;
        });
        releaseBig();
    }

    private void initViewer() {
        Shot s = shots.get(viewing);
        if (!s.path().equals(bigPath)) {
            releaseBig();
            bigPath = s.path();
            Path p = s.path();
            load(p, BIG_W, BIG_H, tex -> {
                if (p.equals(bigPath) && viewing >= 0) big = tex;
                else if (tex != null) Textures.release(tex.id());
            });
        }
        int w = gridW(), x = (width - w) / 2, y = height - 54;
        int bw = (w - 4 * 4) / 5;
        SolarButton newer = new SolarButton(x, y, bw, 20, Component.literal("< Newer"), () -> step(-1));
        newer.active = viewing > 0;
        addRenderableWidget(newer);
        SolarButton older = new SolarButton(x + (bw + 4), y, bw, 20, Component.literal("Older >"), () -> step(1));
        older.active = viewing < shots.size() - 1;
        addRenderableWidget(older);
        addRenderableWidget(new SolarButton(x + 2 * (bw + 4), y, bw, 20, Icon.FOLDER, Component.literal("Folder"), SolarUi::openScreenshots));
        String shareLabel = busy ? "Working…" : ScreenshotUpload.shared(s.path()) != null ? "Copy link" : "Share link";
        SolarButton share = new SolarButton(x + 3 * (bw + 4), y, bw, 20, Component.literal(shareLabel), () -> share(s.path()));
        share.active = !busy;
        addRenderableWidget(share);
        SolarButton delete = new SolarButton(x + 4 * (bw + 4), y, bw, 20, Component.literal("Delete"), () -> confirmDelete(s));
        delete.active = !busy;
        addRenderableWidget(delete);
    }

    private void open(int index) {
        viewing = index;
        rebuildWidgets();
    }

    private void step(int d) {
        int next = viewing + d;
        if (next < 0 || next >= shots.size()) return;
        viewing = next;
        message = null;
        rebuildWidgets();
    }

    // ---------------- textures ----------------

    /** Decodes off-thread, uploads on the client thread; done gets null if it failed or the screen closed. */
    private void load(Path p, int maxW, int maxH, Consumer<Tex> done) {
        Minecraft mc = Minecraft.getInstance();
        LOADER.execute(() -> {
            if (closed) return;
            Textures.Scaled img;
            try {
                img = Textures.loadScaled(p, maxW, maxH);
            } catch (Exception | OutOfMemoryError e) {
                mc.execute(() -> done.accept(null));
                return;
            }
            mc.execute(() -> {
                if (closed) return;
                try {
                    done.accept(new Tex(Textures.register(img), img.width(), img.height()));
                } catch (IOException e) {
                    done.accept(null);
                }
            });
        });
    }

    private void requestThumb(Path p) {
        if (thumbs.containsKey(p) || failed.contains(p) || !pending.add(p)) return;
        Minecraft mc = Minecraft.getInstance();
        LOADER.execute(() -> {
            if (closed || !wanted.contains(p)) {
                mc.execute(() -> pending.remove(p));
                return;
            }
            Textures.Scaled img;
            try {
                img = Textures.loadScaled(p, THUMB_W, THUMB_H);
            } catch (Exception | OutOfMemoryError e) {
                mc.execute(() -> {
                    pending.remove(p);
                    failed.add(p);
                });
                return;
            }
            mc.execute(() -> {
                pending.remove(p);
                if (closed || !wanted.contains(p)) return;
                try {
                    thumbs.put(p, new Tex(Textures.register(img), img.width(), img.height()));
                } catch (IOException e) {
                    failed.add(p);
                }
            });
        });
    }

    private void releaseBig() {
        if (big != null) Textures.release(big.id());
        big = null;
        bigPath = null;
    }

    private void releaseAll() {
        closed = true;
        for (Tex t : thumbs.values()) Textures.release(t.id());
        thumbs.clear();
        pending.clear();
        releaseBig();
    }

    @Override
    public void removed() {
        // the delete confirmation comes back here, so keep the textures for it
        if (!confirming) releaseAll();
        super.removed();
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    // ---------------- actions ----------------

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private void share(Path p) {
        ScreenshotUpload.Shared shared = ScreenshotUpload.shared(p);
        if (shared != null) {
            copy(shared.url());
            return;
        }
        busy = true;
        say("Uploading…", Theme.TEXT_DIM);
        rebuildWidgets();
        ScreenshotUpload.upload(p, token()).whenComplete((s, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy = false;
                if (err != null) say(SolarApi.message(err), 0xFFFF6B6B);
                else copy(s.url());
                if (!closed) rebuildWidgets();
            });
        });
    }

    private void copy(String url) {
        Minecraft mc = Minecraft.getInstance();
        mc.keyboardHandler.setClipboard(url);
        say("Link copied: " + url, Theme.YELLOW);
    }

    private void confirmDelete(Shot s) {
        Minecraft mc = Minecraft.getInstance();
        boolean shared = ScreenshotUpload.shared(s.path()) != null;
        confirming = true;
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) delete(s.path());
            mc.setScreen(this);
        }, Component.literal("Delete this screenshot?"),
                Component.literal(s.name() + (shared ? "\nIts share link will stop working too." : "") + "\nThis can't be undone."),
                Component.literal("Delete"), Component.literal("Cancel")));
    }

    private void delete(Path p) {
        Runnable local = () -> {
            try {
                Files.deleteIfExists(p);
                Tex t = thumbs.remove(p);
                if (t != null) Textures.release(t.id());
                if (p.equals(bigPath)) releaseBig();
                say("Deleted.", Theme.TEXT_DIM);
            } catch (IOException e) {
                say("Couldn't delete it: is it open somewhere?", 0xFFFF6B6B);
            }
            if (!closed) rebuildWidgets();
        };
        if (ScreenshotUpload.shared(p) == null) {
            local.run();
            return;
        }
        busy = true;
        ScreenshotUpload.unshare(p, token()).whenComplete((v, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy = false;
                String m = err == null ? null : SolarApi.message(err);
                if (m != null && !m.contains("isn't shared any more")) {
                    say(m, 0xFFFF6B6B);
                    if (!closed) rebuildWidgets();
                    return;
                }
                if (m != null) ScreenshotUpload.forget(p);
                local.run();
            });
        });
    }

    private void say(String text, int color) {
        message = text;
        messageColor = color;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (viewing >= 0) {
            step(scrollY > 0 ? -1 : 1);
            return true;
        }
        int next = Math.max(0, Math.min(Math.max(0, totalRows() - visibleRows()), scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    // ---------------- drawing ----------------

    private static String when(long ms) {
        return new SimpleDateFormat("d MMM yyyy, HH:mm").format(new Date(ms));
    }

    private static void drawTex(GuiGraphics ctx, Tex t, int x, int y, int maxW, int maxH) {
        int[] s = ScreenshotFiles.fit(t.w(), t.h(), maxW, maxH);
        // allow scaling up in the big view so small screenshots still fill the space
        if (s[0] < maxW && s[1] < maxH) {
            double k = Math.min((double) maxW / t.w(), (double) maxH / t.h());
            s = new int[] {Math.max(1, (int) (t.w() * k)), Math.max(1, (int) (t.h() * k))};
        }
        Gfx.blit(ctx, t.id(), x + (maxW - s[0]) / 2, y + (maxH - s[1]) / 2, 0, 0, s[0], s[1], t.w(), t.h(), t.w(), t.h(), 0xFFFFFFFF);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int w = gridW(), x = (width - w) / 2;
        SolarUi.header(ctx, font, x, w, Icon.SCREENSHOTS, "Screenshots");
        if (viewing < 0) {
            String count = shots.isEmpty() ? "" : shots.size() + (shots.size() == 1 ? " screenshot" : " screenshots");
            ctx.drawString(font, count, x + w - font.width(count), 44, Theme.TEXT_DIM, false);
            if (shots.isEmpty()) {
                ctx.drawString(font, "No screenshots yet. Press F2 in game to take one.", x, gridTop() + 6, Theme.TEXT_DIM, false);
            }
            if (totalRows() > visibleRows()) {
                String pos = "Rows " + (scroll + 1) + "–" + Math.min(totalRows(), scroll + visibleRows()) + " of " + totalRows() + " (scroll)";
                ctx.drawString(font, pos, x + w - font.width(pos), height - 22, Theme.TEXT_DIM, false);
            }
        } else if (viewing < shots.size()) {
            Shot s = shots.get(viewing);
            int top = 38, h = height - 60 - top - 14;
            SolarUi.panel(ctx, x, top, w, h);
            if (big != null) drawTex(ctx, big, x + 2, top + 2, w - 4, h - 4);
            else ctx.drawString(font, "Loading…", x + (w - font.width("Loading…")) / 2, top + h / 2 - 4, Theme.TEXT_DIM, false);
            String info = s.name() + " · " + when(s.modified()) + " · " + String.format("%.1f MB", s.size() / 1048576.0)
                    + (ScreenshotUpload.shared(s.path()) != null ? " · shared" : "")
                    + "   " + (viewing + 1) + "/" + shots.size();
            ctx.drawString(font, font.plainSubstrByWidth(info, w), x, top + h + 4, Theme.TEXT_DIM, false);
        }
        if (message != null) ctx.drawString(font, font.plainSubstrByWidth(message, w - 104), x + 104, height - 22, messageColor, false);
    }

    /** One grid cell: the thumbnail (loaded when first drawn) and the date under it. */
    private final class ThumbButton extends SolarButton {
        private final Shot shot;

        ThumbButton(int x, int y, int w, int h, Shot shot, Runnable onPress) {
            super(x, y, w, h, Component.literal(shot.name()), onPress);
            this.shot = shot;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            drawFrame(ctx);
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int imgH = h - LABEL_H;
            Tex t = thumbs.get(shot.path());
            if (t != null) {
                drawTex(ctx, t, x + 1, y + 1, w - 2, imgH - 1);
            } else {
                requestThumb(shot.path());
                String s = failed.contains(shot.path()) ? "Can't open" : "…";
                ctx.drawString(font, s, x + (w - font.width(s)) / 2, y + imgH / 2 - 4, Theme.TEXT_DIM, false);
            }
            String label = new SimpleDateFormat("d MMM HH:mm").format(new Date(shot.modified()));
            if (ScreenshotUpload.shared(shot.path()) != null) label += " · shared";
            ctx.drawString(font, font.plainSubstrByWidth(label, w - 6), x + 4, y + h - LABEL_H + 2, hot() ? Theme.YELLOW_LIGHT : Theme.TEXT_DIM, false);
        }
    }
}
