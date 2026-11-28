package dev.rclient.gui.solar;

import dev.rclient.clips.ClipSettings;
import dev.rclient.clips.ClipUpload;
import dev.rclient.clips.Clips;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Solar Clips: turn the recorder on/off, pick quality and length, and browse saved clips (open, share link,
 * delete). Saving a clip is the clip key (F8 by default).
 */
public class ClipsScreen extends Screen {
    private static final int W = 340, ROW_H = 30, BTN = 54;

    private final Screen parent;
    private List<Path> clips = List.of();
    private int scroll;
    private String message;
    private int messageColor = Theme.TEXT_DIM;
    private final Map<Path, String> busy = new HashMap<>();

    public ClipsScreen(Screen parent) {
        super(Component.literal("Clips"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        clips = Clips.list();
        scroll = Math.max(0, Math.min(scroll, clips.size() - 1));
        int x = (width - W) / 2;
        ClipSettings s = Clips.settings();
        int y = 38;
        int bw = (W - 12) / 4;
        addRenderableWidget(new SolarButton(x, y, bw, 20, Component.literal(s.enabled ? "Recording: On" : "Recording: Off"), () -> {
            Clips.setEnabled(!s.enabled);
            rebuildWidgets();
        }));
        addRenderableWidget(new SolarButton(x + bw + 4, y, bw, 20, Component.literal(s.quality), () -> {
            s.quality = next(ClipSettings.QUALITIES, s.quality);
            Clips.settingsChanged();
            rebuildWidgets();
        }));
        addRenderableWidget(new SolarButton(x + 2 * (bw + 4), y, bw, 20, Component.literal("Last " + s.length() + " s"), () -> {
            int i = 0;
            while (i < ClipSettings.LENGTHS.length && ClipSettings.LENGTHS[i] != s.length()) i++;
            s.lengthSeconds = ClipSettings.LENGTHS[(i + 1) % ClipSettings.LENGTHS.length];
            Clips.settingsChanged();
            rebuildWidgets();
        }));
        addRenderableWidget(new SolarButton(x + 3 * (bw + 4), y, bw, 20, Icon.FOLDER, Component.literal("Folder"), () -> SolarUi.openPath(Clips.clipsDir())));

        int listTop = 86;
        int rows = Math.max(1, (height - 36 - listTop) / ROW_H);
        for (int i = scroll; i < clips.size() && i < scroll + rows; i++) {
            Path clip = clips.get(i);
            int ry = listTop + (i - scroll) * ROW_H;
            int bx = x + W - 3 * BTN - 8;
            addRenderableWidget(new SolarButton(bx, ry + 4, BTN - 4, 20, Component.literal("Open"), () -> SolarUi.openPath(clip)));
            ClipUpload.Shared shared = ClipUpload.shared(clip);
            String label = busy.containsKey(clip) ? busy.get(clip) : shared != null ? "Copy link" : "Share";
            SolarButton share = new SolarButton(bx + BTN, ry + 4, BTN - 4, 20, Component.literal(label), () -> share(clip));
            share.active = !busy.containsKey(clip);
            addRenderableWidget(share);
            SolarButton delete = new SolarButton(bx + 2 * BTN, ry + 4, BTN - 4, 20, Component.literal("Delete"), () -> delete(clip));
            delete.active = !busy.containsKey(clip);
            addRenderableWidget(delete);
        }
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
    }

    private static String next(String[] values, String current) {
        for (int i = 0; i < values.length; i++) if (values[i].equals(current)) return values[(i + 1) % values.length];
        return values[0];
    }

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private void share(Path clip) {
        ClipUpload.Shared shared = ClipUpload.shared(clip);
        if (shared != null) {
            copy(shared.url());
            return;
        }
        busy.put(clip, "Uploading…");
        say("Uploading " + clip.getFileName() + "…", Theme.TEXT_DIM);
        rebuildWidgets();
        ClipUpload.upload(clip, token()).whenComplete((s, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy.remove(clip);
                if (err != null) say(SolarApi.message(err), 0xFFFF6B6B);
                else copy(s.url());
                rebuildWidgets();
            });
        });
    }

    private void copy(String url) {
        Minecraft mc = Minecraft.getInstance();
        mc.keyboardHandler.setClipboard(url);
        say("Link copied: " + url, Theme.YELLOW);
    }

    private void delete(Path clip) {
        Runnable local = () -> {
            try {
                Files.deleteIfExists(clip);
                say("Deleted " + clip.getFileName() + ".", Theme.TEXT_DIM);
            } catch (IOException e) {
                say("Couldn't delete it: is it open somewhere?", 0xFFFF6B6B);
            }
            rebuildWidgets();
        };
        if (ClipUpload.shared(clip) == null) {
            local.run();
            return;
        }
        busy.put(clip, "Deleting…");
        rebuildWidgets();
        ClipUpload.unshare(clip, token()).whenComplete((v, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy.remove(clip);
                if (err != null) {
                    say(SolarApi.message(err), 0xFFFF6B6B);
                    rebuildWidgets();
                } else {
                    local.run();
                }
            });
        });
    }

    private void say(String text, int color) {
        message = text;
        messageColor = color;
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int next = Math.max(0, Math.min(Math.max(0, clips.size() - 1), scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - W) / 2;
        SolarUi.header(ctx, font, x, W, Icon.SCREENSHOTS, "Clips");
        String key = "F8";
        ctx.drawString(font, Clips.status(), x, 64, Clips.recording() ? Theme.TEXT : Theme.TEXT_DIM, false);
        ctx.drawString(font, Clips.recording() ? "Press " + key + " in game to save the last " + Clips.settings().length() + " s." : "",
                x, 74, Theme.TEXT_DIM, false);
        int listTop = 86;
        if (clips.isEmpty()) {
            ctx.drawString(font, "No clips yet.", x, listTop + 6, Theme.TEXT_DIM, false);
        }
        int rows = Math.max(1, (height - 36 - listTop) / ROW_H);
        SimpleDateFormat when = new SimpleDateFormat("d MMM HH:mm");
        for (int i = scroll; i < clips.size() && i < scroll + rows; i++) {
            Path clip = clips.get(i);
            int ry = listTop + (i - scroll) * ROW_H;
            SolarUi.panel(ctx, x, ry, W, ROW_H - 2);
            String name = clip.getFileName().toString();
            if (name.endsWith(".mp4")) name = name.substring(0, name.length() - 4);
            if (name.startsWith("Solar ")) name = name.substring(6);
            int nameW = W - 3 * BTN - 16;
            if (font.width(name) > nameW) name = font.plainSubstrByWidth(name, nameW - font.width("…")) + "…";
            ctx.drawString(font, name, x + 6, ry + 5, Theme.TEXT, true);
            long size;
            try {
                size = Files.size(clip);
            } catch (IOException e) {
                size = 0;
            }
            String info = when.format(new Date(clip.toFile().lastModified())) + " · " + String.format("%.1f MB", size / 1048576.0)
                    + (ClipUpload.shared(clip) != null ? " · shared" : "");
            ctx.drawString(font, info, x + 6, ry + 16, Theme.TEXT_DIM, false);
        }
        if (message != null) ctx.drawString(font, font.plainSubstrByWidth(message, W - 104), x + 104, height - 22, messageColor, false);
    }
}
