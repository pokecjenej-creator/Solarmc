package dev.rclient.gui.solar;

import dev.rclient.solar.Changelog;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** "What's new": the changelog bundled with this build, newest release first, scrollable. */
public class ChangelogScreen extends Screen {
    private static final int LIST_W = 320, PAD = 8;

    /** One drawn line: text, colour, left indent, whether it starts an entry (gets a bullet), extra space above. */
    private record Line(FormattedCharSequence text, int color, int indent, boolean bullet, int gapAbove, boolean heading) {}

    private final Screen parent;
    private final List<Line> lines = new ArrayList<>();
    private int scroll;

    public ChangelogScreen(Screen parent) {
        super(Component.literal("What's new"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        lines.clear();
        int textW = LIST_W - PAD * 2;
        for (Changelog.Release r : Changelog.bundled()) {
            lines.add(new Line(Component.literal(r.title()).getVisualOrderText(), Theme.YELLOW, 0, false, lines.isEmpty() ? 0 : 12, true));
            for (Changelog.Section s : r.sections()) {
                if (!s.title().isEmpty()) {
                    lines.add(new Line(Component.literal(s.title().toUpperCase()).getVisualOrderText(), Theme.YELLOW_DARK | 0xFF000000, 0, false, 6, false));
                }
                for (String e : s.entries()) {
                    boolean first = true;
                    for (FormattedCharSequence part : font.split(Component.literal(e), textW - 10)) {
                        lines.add(new Line(part, Theme.TEXT, 10, first, first ? 3 : 0, false));
                        first = false;
                    }
                }
            }
        }
        int x = (width - LIST_W) / 2;
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(Math.max(0, lines.size() - 3), scroll - (int) Math.signum(scrollY) * 2));
        return true;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - LIST_W) / 2;
        SolarUi.header(ctx, font, x, LIST_W, Icon.CHANGELOG, "What's new");
        int top = 38, bottom = height - 36;
        SolarUi.panel(ctx, x, top, LIST_W, bottom - top);
        if (lines.isEmpty()) {
            ctx.drawString(font, "No changelog in this build.", x + PAD, top + PAD, Theme.TEXT_DIM, false);
            return;
        }
        int y = top + PAD;
        for (int i = scroll; i < lines.size() && y < bottom - 10; i++) {
            Line l = lines.get(i);
            if (i > scroll) y += l.gapAbove();
            if (l.heading()) {
                ctx.fill(x + PAD, y - 2, x + PAD + 2, y + 9, Theme.YELLOW);
                ctx.drawString(font, l.text(), x + PAD + 6, y, l.color(), true);
            } else {
                if (l.bullet()) ctx.fill(x + PAD + 3, y + 3, x + PAD + 6, y + 6, Theme.YELLOW);
                ctx.drawString(font, l.text(), x + PAD + l.indent(), y, l.color(), false);
            }
            y += 10;
        }
        if (lines.size() > 3) {
            float f = (float) scroll / Math.max(1, lines.size() - 3);
            int track = bottom - top - 8, knob = Math.max(12, track / 5);
            int ky = top + 4 + (int) ((track - knob) * f);
            ctx.fill(x + LIST_W - 4, ky, x + LIST_W - 2, ky + knob, 0x88FFC400);
        }
    }
}
