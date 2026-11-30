package dev.rclient.emote;

import dev.rclient.gui.solar.SolarButton;
import dev.rclient.solar.Json;
import dev.rclient.solar.SolarApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Emote wheel (key B by default): the emotes you own, 8 per page in a circle; pick one to play it. Emotes are bought
 * in the launcher's Cosmetics Store.
 */
public class EmoteWheelScreen extends Screen {
    private static final int PER_PAGE = 8;
    private static final int RADIUS = 78;
    private List<Json.StoreItem> owned;
    private String error;
    private int page;

    public EmoteWheelScreen() {
        super(Component.literal("Emotes"));
        SolarApi.wardrobe(Minecraft.getInstance().getUser().getAccessToken()).whenComplete((w, err) ->
                Minecraft.getInstance().execute(() -> {
                    if (err != null) error = SolarApi.message(err);
                    else {
                        owned = new ArrayList<>();
                        for (Json.StoreItem i : w.items()) if ("emote".equals(i.slot()) && i.owned() && Emotes.def(i.id()) != null) owned.add(i);
                    }
                    rebuildWidgets();
                }));
    }

    @Override
    protected void init() {
        if (owned == null) return;
        int cx = width / 2, cy = height / 2;
        int pages = Math.max(1, (owned.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        List<Json.StoreItem> shown = owned.subList(page * PER_PAGE, Math.min(owned.size(), (page + 1) * PER_PAGE));
        for (int i = 0; i < shown.size(); i++) {
            Json.StoreItem item = shown.get(i);
            double a = -Math.PI / 2 + i * Math.PI * 2 / PER_PAGE;
            int x = cx + (int) Math.round(Math.cos(a) * RADIUS) - 45, y = cy + (int) Math.round(Math.sin(a) * RADIUS) - 10;
            addRenderableWidget(new SolarButton(x, y, 90, 20, Component.literal(item.name()), () -> {
                onClose();
                Emotes.play(item.id());
            }));
        }
        if (pages > 1) {
            addRenderableWidget(new SolarButton(cx - 50, cy - 10, 100, 20,
                    Component.literal("Page " + (page + 1) + " / " + pages), () -> {
                page = (page + 1) % pages;
                rebuildWidgets();
            }));
        }
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        String msg = error != null ? error
                : owned == null ? "Loading your emotes..."
                : owned.isEmpty() ? "You have no emotes yet. Get them in the launcher's Cosmetics Store." : null;
        if (msg != null) ctx.drawString(font, msg, width / 2 - font.width(msg) / 2, height / 2 - 4, 0xFFFFFFFF, true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
