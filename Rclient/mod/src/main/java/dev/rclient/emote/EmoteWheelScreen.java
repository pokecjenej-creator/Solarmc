package dev.rclient.emote;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.compat.Textures;
import dev.rclient.gui.solar.SolarUi;
import dev.rclient.solar.Json;
import dev.rclient.solar.SolarApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Emote wheel (key B by default): the emotes you own as slices of a ring, up to 8 per page, your character doing
 * the one you point at in the middle. Click (or press B again, or 1-8) to play it, F or middle click to star it
 * (favourites, then recently played ones, come first); scroll for the next page. Emotes are bought in the launcher's
 * Cosmetics Store. The game stays visible behind the wheel.
 */
public class EmoteWheelScreen extends Screen {
    private static final int PER_PAGE = 8, MIN_SLICES = 4;
    private static final long OPEN_MS = 140;
    /** Wheel pictures, by "slices:lit:pixels" (lit -1 = the ring itself); kept for the whole game session. */
    private static final Map<String, ResourceLocation> ART = new HashMap<>();
    private static boolean artFailed;

    private List<Json.StoreItem> owned;
    private String error;
    private int page, hovered = -1;
    private final long openedAt = System.currentTimeMillis();

    public EmoteWheelScreen() {
        super(Component.literal("Emotes"));
        SolarApi.wardrobe(Minecraft.getInstance().getUser().getAccessToken()).whenComplete((w, err) ->
                Minecraft.getInstance().execute(() -> {
                    if (err != null) error = SolarApi.message(err);
                    else {
                        List<Json.StoreItem> mine = new ArrayList<>();
                        for (Json.StoreItem i : w.items()) if ("emote".equals(i.slot()) && i.owned() && Emotes.def(i.id()) != null) mine.add(i);
                        owned = ordered(mine);
                    }
                }));
    }

    /** A wheel with these emotes, without asking the server (game tests). */
    public EmoteWheelScreen(List<Json.StoreItem> emotes) {
        super(Component.literal("Emotes"));
        owned = ordered(emotes);
    }

    /** Favourites first, then the ones you played last, then the rest. */
    private static List<Json.StoreItem> ordered(List<Json.StoreItem> items) {
        Map<String, Json.StoreItem> byId = new java.util.LinkedHashMap<>();
        for (Json.StoreItem i : items) byId.put(i.id(), i);
        List<Json.StoreItem> out = new ArrayList<>();
        for (String id : Emotes.prefs().order(new ArrayList<>(byId.keySet()))) out.add(byId.get(id));
        return out;
    }

    private int pages() {
        return owned == null ? 1 : Math.max(1, (owned.size() + PER_PAGE - 1) / PER_PAGE);
    }

    /** The emotes on the current page. */
    private List<Json.StoreItem> shown() {
        if (owned == null || owned.isEmpty()) return List.of();
        page = Math.min(page, pages() - 1);
        return owned.subList(page * PER_PAGE, Math.min(owned.size(), (page + 1) * PER_PAGE));
    }

    /** Slices on the ring: one per emote, at least 4 so the wheel keeps its shape. */
    private int slices() {
        return Math.max(MIN_SLICES, shown().size());
    }

    private void play(int slice) {
        List<Json.StoreItem> s = shown();
        if (slice < 0 || slice >= s.size()) return;
        String id = s.get(slice).id();
        onClose();
        Emotes.play(id);
    }

    // ---- drawing ----

    /** No blur: you see your character while you choose. */
    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x40000000);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2, cy = height / 2;
        List<Json.StoreItem> s = shown();
        int n = slices();
        // smaller on short windows, leaving room for the page line below
        float fit = Math.min(1f, (height - 36f) / EmoteWheelArt.SIZE);
        int pick = EmoteWheelArt.sliceAt(mouseX - cx, mouseY - cy, n, EmoteWheelArt.INNER * 0.6 * fit);
        hovered = pick < s.size() ? pick : -1;
        Emotes.preview(hovered >= 0 ? s.get(hovered).id() : null);

        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / (float) OPEN_MS);
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        int alpha = Math.max(5, Math.round(255 * ease));
        int white = alpha << 24 | 0xFFFFFF;

        Gfx.push(ctx);
        Gfx.translate(ctx, cx, cy);
        Gfx.scale(ctx, fit * (0.85f + 0.15f * ease));
        int half = EmoteWheelArt.SIZE / 2;
        int px = Math.min(1024, (int) Math.round(EmoteWheelArt.SIZE * fit * Minecraft.getInstance().getWindow().getGuiScale()));
        ResourceLocation ring = art(n, -1, px);
        if (ring != null) {
            Gfx.blit(ctx, ring, -half, -half, 0, 0, EmoteWheelArt.SIZE, EmoteWheelArt.SIZE, px, px, px, px, white);
            ResourceLocation lit = hovered >= 0 ? art(n, hovered, px) : null;
            if (lit != null) Gfx.blit(ctx, lit, -half, -half, 0, 0, EmoteWheelArt.SIZE, EmoteWheelArt.SIZE, px, px, px, px, white);
        }

        // slice labels: key number and emote name
        int mid = (EmoteWheelArt.OUTER + EmoteWheelArt.INNER) / 2;
        int maxW = (int) (2 * mid * Math.sin(Math.PI / n) * 0.92);
        for (int i = 0; i < s.size(); i++) {
            double a = EmoteWheelArt.angle(i, n);
            int x = (int) Math.round(Math.cos(a) * mid), y = (int) Math.round(Math.sin(a) * mid);
            boolean on = i == hovered;
            String name = SolarUi.fit(font, s.get(i).name(), Math.min(maxW, 70));
            int nameColor = alpha << 24 | (on ? 0x1A1405 : 0xFFF3C4);
            int numColor = alpha << 24 | (on ? 0x5A4510 : 0x8F8664);
            String num = (Emotes.prefs().favorite(s.get(i).id()) ? "★ " : "") + (i + 1);
            ctx.drawString(font, num, x - font.width(num) / 2, y - 10, numColor, false);
            ctx.drawString(font, name, x - font.width(name) / 2, y + 1, nameColor, !on);
        }

        Gfx.pop(ctx);

        // centre: your character doing the emote you point at (follows the mouse)
        Minecraft mc = Minecraft.getInstance();
        boolean preview = mc.player != null && t >= 1f && owned != null && !owned.isEmpty();
        if (preview) {
            int r = Math.round((EmoteWheelArt.INNER - 9) * fit);
            int size = Math.max(10, Math.round(r * 0.62f));
            net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(ctx,
                    cx - r, cy - r, cx + r, cy + Math.round(r * 0.42f), size, 0.0625f, mouseX, mouseY, mc.player);
        }

        Gfx.push(ctx);
        Gfx.translate(ctx, cx, cy);
        Gfx.scale(ctx, fit * (0.85f + 0.15f * ease));
        // centre text: what you point at, or what is going on
        String title, hint;
        if (error != null) { title = "Couldn't load"; hint = error; }
        else if (owned == null) { title = "Loading..."; hint = ""; }
        else if (owned.isEmpty()) { title = "No emotes yet"; hint = "Get them in the launcher"; }
        else if (hovered >= 0) { title = s.get(hovered).name(); hint = Emotes.prefs().favorite(s.get(hovered).id()) ? "F: unstar" : "F: favourite"; }
        else { title = "Emotes"; hint = pages() > 1 ? "Scroll: page " + (page + 1) + "/" + pages() : "Point at one"; }
        int inner = (EmoteWheelArt.INNER - 9) * 2;
        title = SolarUi.fit(font, title, inner);
        int ty = preview ? 22 : hint.isEmpty() ? -4 : -9;
        ctx.drawString(font, title, -font.width(title) / 2, ty, alpha << 24 | 0xFFC400, true);
        if (!hint.isEmpty()) {
            Gfx.push(ctx);
            Gfx.translate(ctx, 0, ty + 10);
            Gfx.scale(ctx, 0.75f);
            String h = SolarUi.fit(font, hint, (int) (inner / 0.75f));
            ctx.drawString(font, h, -font.width(h) / 2, 0, alpha << 24 | 0x8F8664, false);
            Gfx.pop(ctx);
        }
        Gfx.pop(ctx);

        if (pages() > 1) {
            String p = "Page " + (page + 1) + " / " + pages() + "   (scroll)";
            ctx.drawString(font, p, cx - font.width(p) / 2, cy + Math.round(half * fit) + 6, alpha << 24 | 0xFFF3C4, true);
        }
    }

    /** A wheel picture as a texture, drawn the first time it is needed; null if textures can't be made. */
    private static ResourceLocation art(int n, int lit, int px) {
        if (artFailed) return null;
        String key = n + ":" + lit + ":" + px;
        ResourceLocation id = ART.get(key);
        if (id != null) return id;
        try {
            id = Textures.register(lit < 0 ? EmoteWheelArt.base(n, px) : EmoteWheelArt.lit(lit, n, px), "emote_wheel");
            ART.put(key, id);
            return id;
        } catch (Exception | LinkageError e) {
            artFailed = true;
            RClient.LOG.warn("Solar emote wheel could not draw its ring: {}", e.toString());
            return null;
        }
    }

    // ---- input ----

    private boolean click(int button) {
        if (button == 1) { onClose(); return true; }
        if (button == 2) return toggleFavourite();
        if (button == 0 && hovered >= 0) { play(hovered); return true; }
        return false;
    }

    private boolean key(int keyCode, boolean emoteKey) {
        if (keyCode >= 49 && keyCode <= 56) { play(keyCode - 49); return true; } // 1-8
        if (keyCode == 70) return toggleFavourite(); // F
        if (emoteKey) {
            if (hovered >= 0) play(hovered); else onClose();
            return true;
        }
        return false;
    }

    /** Stars or unstars the emote you point at (favourites come first next time the wheel opens). */
    private boolean toggleFavourite() {
        List<Json.StoreItem> s = shown();
        if (hovered < 0 || hovered >= s.size()) return false;
        Emotes.prefs().toggleFavorite(s.get(hovered).id());
        return true;
    }

    @Override
    public void removed() {
        Emotes.preview(null);
        super.removed();
    }

    //? if >=1.21.9 {
    /*@Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
        return click(e.button()) || super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        return key(e.key(), EmoteKey.matches(e)) || super.keyPressed(e);
    }
    *///?} else {
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return click(button) || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int mods) {
        return key(keyCode, EmoteKey.matches(keyCode, scanCode)) || super.keyPressed(keyCode, scanCode, mods);
    }
    //?}

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int pages = pages();
        if (pages > 1 && scrollY != 0) {
            page = Math.floorMod(page + (scrollY < 0 ? 1 : -1), pages);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
