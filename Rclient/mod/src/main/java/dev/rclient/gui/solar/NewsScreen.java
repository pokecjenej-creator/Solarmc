package dev.rclient.gui.solar;

import dev.rclient.solar.Json;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Solar news (same posts as the launcher's News section): list, then a post's full text. */
public class NewsScreen extends Screen {
    private static final int ROW_H = 24, LIST_W = 300;

    private final Screen parent;
    private List<Json.NewsItem> news;
    private String error;
    private Json.NewsItem open;
    private int scroll;

    public NewsScreen(Screen parent) {
        super(Component.literal("News"));
        this.parent = parent;
        load();
    }

    private void load() {
        news = null;
        error = null;
        SolarApi.news().whenComplete((list, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (err != null) error = SolarApi.message(err);
                else news = list;
                scroll = 0;
                rebuildWidgets();
            });
        });
    }

    /** True once the news has loaded or failed (used by the game test). */
    public boolean settled() {
        return news != null || error != null;
    }

    @Override
    protected void init() {
        int x = (width - LIST_W) / 2;
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::back));
        if (error != null) {
            addRenderableWidget(new SolarButton(x + LIST_W - 98, height - 28, 98, 20, Icon.RETRY, Component.literal("Retry"), () -> {
                load();
                rebuildWidgets();
            }));
        }
        if (open != null || news == null) return;
        int y = 44;
        for (int i = scroll; i < news.size() && y + ROW_H <= height - 36; i++, y += ROW_H) {
            Json.NewsItem item = news.get(i);
            addRenderableWidget(new SolarButton(x, y, LIST_W, ROW_H - 4, Icon.NEWS, Component.literal(item.title()), () -> {
                open = item;
                scroll = 0;
                rebuildWidgets();
            }));
        }
    }

    private void back() {
        if (open != null) {
            open = null;
            scroll = 0;
            rebuildWidgets();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void onClose() {
        back();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = open != null ? 1000 : news == null ? 0 : Math.max(0, news.size() - 1);
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            if (open == null) rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - LIST_W) / 2;
        SolarUi.header(ctx, font, x, LIST_W, Icon.NEWS, open != null ? "News · post" : "News");
        if (error != null) {
            ctx.drawString(font, error, x, 44, 0xFFFF6B6B, true);
        } else if (news == null) {
            ctx.drawString(font, "Loading…", x, 44, Theme.TEXT_DIM, false);
        } else if (news.isEmpty()) {
            ctx.drawString(font, "No news yet.", x, 44, Theme.TEXT_DIM, false);
        } else if (open != null) {
            drawPost(ctx, x);
        }
    }

    private void drawPost(GuiGraphics ctx, int x) {
        int y = 36;
        for (FormattedCharSequence line : font.split(Component.literal(open.title()), LIST_W)) {
            ctx.drawString(font, line, x, y, Theme.TEXT, true);
            y += 10;
        }
        String meta = open.author() + (open.createdAt().length() >= 10 ? " · " + open.createdAt().substring(0, 10) : "");
        ctx.drawString(font, meta, x, y + 2, Theme.TEXT_DIM, false);
        y += 18;
        List<FormattedCharSequence> body = font.split(Component.literal(open.body()), LIST_W);
        scroll = Math.min(scroll, Math.max(0, body.size() - 1));
        for (int i = scroll; i < body.size() && y < height - 40; i++, y += 10) {
            ctx.drawString(font, body.get(i), x, y, Theme.TEXT, false);
        }
    }
}
