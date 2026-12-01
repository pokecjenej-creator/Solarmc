package dev.rclient.gui.solar;

import dev.rclient.crash.CrashWatcher;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

/**
 * Shown once after a crash: asks whether to send the crash report. Nothing is sent unless the player clicks Send
 * (or ticked "remember" with Send before, then CrashWatcher sends without asking).
 */
public class CrashReportScreen extends Screen {
    private static final int W = 320, H = 150;
    private static final String[] LINES = {
            "Send the crash report to Solar Client so we can fix it?",
            "It has the error, your Minecraft and Solar versions and",
            "your mod list. Your name and home folder are removed first.",
    };

    private final Screen parent;
    private final Path report;
    private boolean remember;
    private boolean answered;

    public CrashReportScreen(Screen parent, Path report) {
        super(Component.literal("Minecraft crashed last time"));
        this.parent = parent;
        this.report = report;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        addRenderableWidget(new SolarButton(x + 10, y + 82, W - 20, 18,
                Component.literal((remember ? "[x] " : "[ ] ") + "Remember my choice (always send / never ask)"), () -> {
            remember = !remember;
            rebuildWidgets();
        }));
        int bw = (W - 20 - 8) / 3;
        addRenderableWidget(new SolarButton(x + 10, y + H - 30, bw, 20, Component.literal("Send"), () -> finish(true)));
        addRenderableWidget(new SolarButton(x + 10 + bw + 4, y + H - 30, bw, 20, Component.literal("Don't send"), () -> finish(false)));
        addRenderableWidget(new SolarButton(x + 10 + 2 * (bw + 4), y + H - 30, bw, 20, Icon.FOLDER, Component.literal("View"),
                () -> SolarUi.openPath(report)));
    }

    private void finish(boolean send) {
        if (!answered) {
            answered = true;
            CrashWatcher.answer(report, send, remember);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void onClose() {
        // Esc: don't send, ask again next time there's a new crash
        finish(false);
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        SolarUi.panel(ctx, (width - W) / 2, (height - H) / 2, W, H);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - W) / 2, y = (height - H) / 2;
        Icon.NEWS.draw(ctx, x + 10, y + 10, Theme.YELLOW);
        ctx.drawString(font, "Minecraft crashed last time", x + 10 + Icon.SIZE + 5, y + 14, Theme.YELLOW, true);
        for (int i = 0; i < LINES.length; i++) {
            ctx.drawString(font, LINES[i], x + 10, y + 36 + i * 11, i == 0 ? Theme.TEXT : Theme.TEXT_DIM, false);
        }
    }
}
