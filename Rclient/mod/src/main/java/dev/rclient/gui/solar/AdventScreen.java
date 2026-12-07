package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.solar.Json;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Solar advent calendar: 24 doors (1-24 December), coins behind most, a winter cosmetic behind 6, 12, 18 and 24.
 * Missed doors stay openable (catch-up). The server decides which doors open and pays them; this screen shows the
 * doors and asks to open one.
 */
public class AdventScreen extends Screen {
    private static final int COLS = 6, ROWS = 4, DOOR_W = 46, GAP = 4;
    private static final int W = COLS * DOOR_W + (COLS - 1) * GAP;
    private static final int GREEN = 0xFF6BE36B, RED = 0xFFFF6B6B;

    private final Screen parent;
    private Json.Advent advent;
    private String error;
    private String message;
    private boolean messageGood;
    private int opening;           // the door being opened (0 = none)
    private int justOpened;        // for the flash
    private long justOpenedAt;

    public AdventScreen(Screen parent) {
        super(Component.literal("Advent calendar"));
        this.parent = parent;
        load();
    }

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private void load() {
        advent = null;
        error = null;
        SolarApi.advent(token()).whenComplete((a, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) error = SolarApi.message(err);
            else advent = a;
            rebuildWidgets();
        }));
    }

    /** True once the calendar has loaded or failed (used by the game test). */
    public boolean settled() {
        return advent != null || error != null;
    }

    private void open(int day) {
        opening = day;
        message = null;
        rebuildWidgets();
        SolarApi.openAdventDoor(token(), day).whenComplete((a, err) -> Minecraft.getInstance().execute(() -> {
            opening = 0;
            if (err != null) {
                message = SolarApi.message(err);
                messageGood = false;
            } else {
                advent = a;
                Json.AdventDoor d = a.claimed();
                if (d != null) {
                    justOpened = d.day();
                    justOpenedAt = System.currentTimeMillis();
                    message = d.hasItem() ? "Door " + d.day() + ": " + d.itemName() + "! Wear it from the Wardrobe."
                            : "Door " + d.day() + ": +" + d.coins() + " Solar coins!";
                    messageGood = true;
                }
            }
            rebuildWidgets();
        }));
    }

    private int doorH() {
        // 40 px header, then the grid, a status line and the buttons at the bottom
        return Math.max(22, Math.min(34, (height - 40 - 52 - (ROWS - 1) * GAP) / ROWS));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2;
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
        if (error != null) {
            addRenderableWidget(new SolarButton(x + W - 98, height - 28, 98, 20, Icon.RETRY, Component.literal("Retry"), () -> {
                load();
                rebuildWidgets();
            }));
        } else {
            addRenderableWidget(new SolarButton(x + W - 98, height - 28, 98, 20, Icon.WARDROBE, Component.literal("Wardrobe"), () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(SolarScreens.wardrobe(this));
            }));
        }
        if (advent == null) return;
        int dh = doorH();
        for (Json.AdventDoor d : advent.doors()) {
            int i = d.day() - 1;
            if (i < 0 || i >= COLS * ROWS) continue;
            int dx = x + (i % COLS) * (DOOR_W + GAP), dy = 40 + (i / COLS) * (dh + GAP);
            addRenderableWidget(new Door(dx, dy, dh, d));
        }
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - W) / 2;
        SolarUi.header(ctx, font, x, W, Icon.GIFT, "Advent calendar");
        if (error != null) {
            ctx.drawString(font, error, x, 44, RED, true);
            return;
        }
        if (advent == null) {
            ctx.drawString(font, "Loading…", x, 44, Theme.TEXT_DIM, false);
            return;
        }
        String coins = String.valueOf(advent.coins());
        int cx = x + W - font.width(coins);
        Icon.COIN.draw(ctx, cx - Icon.SIZE - 3, 10, Theme.YELLOW);
        ctx.drawString(font, coins, cx, 14, Theme.YELLOW_LIGHT, true);

        int statusY = 40 + ROWS * (doorH() + GAP) + 4;
        String status;
        int color = Theme.TEXT_DIM;
        long ready = advent.doors().stream().filter(Json.AdventDoor::openable).count();
        if (message != null) {
            status = message;
            color = messageGood ? GREEN : RED;
        } else if (!advent.active()) {
            status = advent.open() == 0 ? "The calendar opens on 1 December." : "The advent calendar is over. See you next winter!";
        } else if (advent.needMinutes() > 0) {
            status = "Play " + advent.needMinutes() + " more minute" + (advent.needMinutes() == 1 ? "" : "s") + " today to open doors";
        } else if (ready > 0) {
            status = ready == 1 ? "1 door is ready. Click it!" : ready + " doors are ready. Click them!";
            color = Theme.YELLOW_LIGHT;
        } else if (advent.open() < 24) {
            status = "Next door in " + untilReset();
        } else {
            status = "You opened every door. Merry Christmas!";
            color = GREEN;
        }
        ctx.drawString(font, SolarUi.fit(font, status, width - 20), (width - Math.min(font.width(status), width - 20)) / 2, statusY, color, true);
        String hint = "Missed a day? Earlier doors stay open until " + prettyLastDay() + ".";
        ctx.drawString(font, SolarUi.fit(font, hint, width - 20), (width - Math.min(font.width(hint), width - 20)) / 2, statusY + 11, Theme.TEXT_DIM, false);
    }

    private String prettyLastDay() {
        return advent.lastDay().endsWith("-01-06") ? "6 January" : advent.lastDay();
    }

    private String untilReset() {
        try {
            long m = Math.max(0, Duration.between(Instant.now(), Instant.parse(advent.resetAt())).toMinutes());
            return m >= 60 ? (m / 60) + "h " + (m % 60) + "m" : Math.max(1, m) + "m";
        } catch (RuntimeException e) {
            return "a while";
        }
    }

    /** One door of the calendar: red with a gold ribbon while closed, its reward once opened. */
    private final class Door extends SolarButton {
        private final Json.AdventDoor door;

        Door(int x, int y, int h, Json.AdventDoor door) {
            super(x, y, DOOR_W, h, Component.literal("Door " + door.day()), () -> open(door.day()));
            this.door = door;
            active = door.openable() && opening == 0;
            String what = door.hasItem() ? door.itemName() + " (winter cosmetic)" : "+" + door.coins() + " Solar coins";
            String tip = door.claimed() ? "Door " + door.day() + ": " + what
                    : door.openable() ? "Door " + door.day() + ": click to open"
                    : advent.active() && door.day() > advent.open() ? "Opens on " + door.day() + " December"
                    : "Door " + door.day();
            setTooltip(Tooltip.create(Component.literal(tip)));
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hot = hot();
            if (door.claimed()) {
                ctx.fill(x, y, x + w, y + h, 0xCC0E2418);
                Gfx.outline(ctx, x, y, w, h, 0x664FBF6B);
                if (door.hasItem()) {
                    Icon.GIFT.draw(ctx, x + (w - Icon.SIZE) / 2, y + 2, GREEN);
                    String name = SolarUi.fit(font, door.itemName(), w - 4);
                    ctx.drawString(font, name, x + (w - font.width(name)) / 2, y + h - 10, GREEN, false);
                } else {
                    String c = "+" + door.coins();
                    int tw = font.width(c) + Icon.SIZE;
                    Icon.COIN.draw(ctx, x + (w - tw) / 2, y + (h - Icon.SIZE) / 2, Theme.YELLOW);
                    ctx.drawString(font, c, x + (w - tw) / 2 + Icon.SIZE, y + (h - 8) / 2, GREEN, true);
                }
                ctx.drawString(font, String.valueOf(door.day()), x + 3, y + 2, 0xFF8FCF9F, false);
                long since = System.currentTimeMillis() - justOpenedAt;
                if (door.day() == justOpened && since < 700) {
                    ctx.fill(x, y, x + w, y + h, Theme.withAlpha(0xFFE27A, 0.75f * (1f - since / 700f)));
                }
                return;
            }
            boolean ready = door.openable();
            int fill = ready ? (hot ? 0xF0C82A34 : 0xE0A01C28) : 0xCC161A26;
            ctx.fill(x, y, x + w, y + h, fill);
            // gold ribbon around the door
            int ribbon = ready ? (hot ? 0xFFFFE27A : 0xFFE8B43A) : 0x55E8B43A;
            ctx.fill(x + w / 2 - 1, y, x + w / 2 + 1, y + h, ribbon);
            ctx.fill(x, y + h / 2 - 1, x + w, y + h / 2 + 1, ribbon);
            int border = ready ? (opening == door.day() ? Theme.YELLOW : Theme.wave(door.day() * 90L)) : 0x40FFFFFF;
            Gfx.outline(ctx, x, y, w, h, border);
            // the day number on a small tag, a gift mark on the cosmetic doors
            String n = String.valueOf(door.day());
            int tagW = font.width(n) + 4;
            ctx.fill(x + 2, y + 2, x + 2 + tagW, y + 12, ready ? 0xE0F6F0E0 : 0x88303444);
            ctx.drawString(font, n, x + 4, y + 3, ready ? 0xFF7A1018 : Theme.TEXT_DIM, false);
            if (door.hasItem()) Icon.GIFT.draw(ctx, x + w - Icon.SIZE - 1, y + h - Icon.SIZE - 1, ready ? 0xFFFFE27A : 0x66E8B43A);
        }
    }
}
