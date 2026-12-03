package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.cosmetic.CapeManager;
import dev.rclient.solar.Json;
import dev.rclient.solar.SocialJson;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Branding;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Wardrobe: equip your cape, hat, aura, boots, wings, pet and face item, and play emotes, without leaving the game (buying stays in the launcher). Hovering an
 * item previews it on your player: live 3D in a world, a flat skin view on the title screen. Outfits save what you wear
 * in every slot under a name and put it back on with one click; "Gift" buys an item for a friend.
 */
public class WardrobeScreen extends Screen {
    private static final String[] SLOTS = {"cape", "hat", "aura", "boots", "back", "pet", "face", "emote", "outfits"};
    private static final String[] SLOT_NAMES = {"Cape", "Hat", "Aura", "Boots", "Wings", "Pet", "Face", "Emotes", "Outfits"};
    private static final String OUTFITS = "outfits";
    private static final int TABS_PER_ROW = 4;
    private static final int PANEL_W = 360;

    /** One choice in the current slot. */
    private record Choice(String id, String name, boolean available, String locked) {}

    private final Screen parent;
    private Json.Wardrobe wardrobe;
    private String error;
    private String status;
    private boolean busy;
    private int tab = 1;
    private final List<SolarButton> itemButtons = new ArrayList<>();
    private final List<Choice> itemChoices = new ArrayList<>();
    private SocialJson.Outfits outfits;
    private String outfitsError;
    private String outfitName = "";
    private long pendingDelete;

    public WardrobeScreen(Screen parent) {
        super(Component.literal("Wardrobe"));
        this.parent = parent;
        load();
    }

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private void load() {
        wardrobe = null;
        error = null;
        SolarApi.wardrobe(token()).whenComplete((w, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (err != null) error = SolarApi.message(err);
                else wardrobe = w;
                rebuildWidgets();
            });
        });
    }

    /** Reloads the wardrobe without blanking the screen (after applying an outfit or sending a gift). */
    private void refresh() {
        SolarApi.wardrobe(token()).whenComplete((w, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (err == null) wardrobe = w;
                rebuildWidgets();
            });
        });
    }

    /** True once the wardrobe has loaded or failed (used by the game test). */
    public boolean settled() {
        return wardrobe != null || error != null;
    }

    @Override
    protected void init() {
        itemButtons.clear();
        itemChoices.clear();
        int left = (width - PANEL_W) / 2;
        int gridX = left + 130;
        addRenderableWidget(new SolarButton(left, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
        if (error != null) {
            addRenderableWidget(new SolarButton(left + PANEL_W - 98, height - 28, 98, 20, Icon.RETRY, Component.literal("Retry"), () -> {
                load();
                rebuildWidgets();
            }));
            return;
        }
        if (wardrobe == null) return;
        int tw = (PANEL_W - 130 - 3 * 4) / TABS_PER_ROW;
        for (int i = 0; i < SLOTS.length; i++) {
            int t = i;
            String label = (i == tab ? "» " : "") + SLOT_NAMES[i];
            int tx = gridX + (i % TABS_PER_ROW) * (tw + 4), ty = 40 + (i / TABS_PER_ROW) * 20;
            addRenderableWidget(new SolarButton(tx, ty, tw, 18, Component.literal(label), () -> {
                tab = t;
                CapeManager.clearPreview();
                rebuildWidgets();
            }));
        }
        String slot = SLOTS[tab];
        if (slot.equals(OUTFITS)) {
            outfitsTab(gridX, 40 + ((SLOTS.length + TABS_PER_ROW - 1) / TABS_PER_ROW) * 20 + 4);
            return;
        }
        addRenderableWidget(new SolarButton(left + PANEL_W - 98, height - 28, 98, 20, Icon.GIFT, Component.literal("Gift"), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SocialScreens.gift(this, slotItems(slot), wardrobe.coins(), null, this::refresh));
        }));
        String equipped = wardrobe.equipped().getOrDefault(slot, "none");
        int y = 40 + ((SLOTS.length + TABS_PER_ROW - 1) / TABS_PER_ROW) * 20 + 4, colW = (PANEL_W - 130 - 4) / 2;
        int col = 0;
        for (Choice c : choices(slot)) {
            String label = (c.id().equals(equipped) ? "✔ " : "") + c.name();
            Runnable press = slot.equals("emote") ? () -> playEmote(c) : () -> equip(slot, c);
            SolarButton b = new SolarButton(gridX + col * (colW + 4), y, colW, 18, Component.literal(label), press);
            b.active = c.available() && !busy;
            addRenderableWidget(b);
            itemButtons.add(b);
            itemChoices.add(c);
            col++;
            if (col == 2) {
                col = 0;
                y += 22;
            }
            if (y > height - 60) break;
        }
    }

    private List<Json.StoreItem> slotItems(String slot) {
        List<Json.StoreItem> out = new ArrayList<>();
        for (Json.StoreItem item : wardrobe.items()) if (item.slot().equals(slot)) out.add(item);
        return out;
    }

    // ---- outfits ----

    private void outfitsTab(int x, int y) {
        int w = PANEL_W - 130;
        if (outfits == null) {
            if (outfitsError == null) {
                if (!busy) loadOutfits(null, null);
            } else {
                addRenderableWidget(new SolarButton(x, y, 98, 18, Icon.RETRY, Component.literal("Retry"), () -> {
                    outfitsError = null;
                    rebuildWidgets();
                }));
            }
            return;
        }
        EditBox box = new EditBox(font, x + 1, y + 1, w - 66, 16, Component.literal("Outfit name"));
        box.setMaxLength(20);
        box.setHint(Component.literal("Name, e.g. PvP"));
        box.setValue(outfitName);
        box.setResponder(v -> outfitName = v);
        addRenderableWidget(box);
        SolarButton save = new SolarButton(x + w - 62, y, 62, 18, Component.literal("Save"), this::saveOutfit);
        save.active = !busy;
        addRenderableWidget(save);
        y += 24;
        for (SocialJson.Outfit o : outfits.outfits()) {
            if (y > height - 60) break;
            SolarButton apply = new SolarButton(x, y, w - 22, 18, Component.literal(o.name()), () -> applyOutfit(o));
            apply.active = !busy;
            addRenderableWidget(apply);
            String del = pendingDelete == o.id() ? "?" : "✖";
            SolarButton remove = new SolarButton(x + w - 18, y, 18, 18, Component.literal(del), () -> deleteOutfit(o));
            remove.active = !busy;
            addRenderableWidget(remove);
            y += 22;
        }
    }

    /** Runs an outfit action (null: just load the list) and shows what happened. */
    private void loadOutfits(String action, com.google.gson.JsonObject extra) {
        outfitsError = null;
        busy = true;
        SolarApi.outfits(action == null ? "outfits" : action, token(), extra).whenComplete((o, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy = false;
                if (err != null) {
                    if (outfits == null) outfitsError = SolarApi.message(err);
                    status = SolarApi.message(err);
                } else {
                    outfits = o;
                    if ("outfit_apply".equals(action)) wearing(o);
                    else if ("outfit_save".equals(action)) status = "Saved your outfit";
                    else if ("outfit_delete".equals(action)) status = "Outfit deleted";
                }
                rebuildWidgets();
            });
        });
    }

    private void wearing(SocialJson.Outfits o) {
        o.applied().forEach(CapeManager::setSelf);
        status = o.skipped().isEmpty() ? "Outfit on!" : "Outfit on! You don't own: " + String.join(", ", o.skipped());
        refresh();
    }

    private void saveOutfit() {
        String name = outfitName.trim();
        if (name.isEmpty()) name = "Outfit " + (outfits.outfits().size() + 1);
        com.google.gson.JsonObject extra = new com.google.gson.JsonObject();
        extra.addProperty("name", name);
        outfitName = "";
        pendingDelete = 0;
        status = "Saving…";
        loadOutfits("outfit_save", extra);
        rebuildWidgets();
    }

    private void applyOutfit(SocialJson.Outfit o) {
        com.google.gson.JsonObject extra = new com.google.gson.JsonObject();
        extra.addProperty("id", o.id());
        pendingDelete = 0;
        status = "Putting on " + o.name() + "…";
        loadOutfits("outfit_apply", extra);
        rebuildWidgets();
    }

    /** First press asks, second press deletes. */
    private void deleteOutfit(SocialJson.Outfit o) {
        if (pendingDelete != o.id()) {
            pendingDelete = o.id();
            status = "Press ? again to delete " + o.name();
            rebuildWidgets();
            return;
        }
        pendingDelete = 0;
        com.google.gson.JsonObject extra = new com.google.gson.JsonObject();
        extra.addProperty("id", o.id());
        loadOutfits("outfit_delete", extra);
        rebuildWidgets();
    }

    private List<Choice> choices(String slot) {
        List<Choice> out = new ArrayList<>();
        if (!slot.equals("emote")) out.add(new Choice("none", "None", true, null));
        if (slot.equals("cape")) {
            for (Json.Cape cape : wardrobe.solarCapes()) {
                out.add(new Choice(cape.id(), cape.name(), cape.unlocked(), cape.requirement()));
            }
        }
        for (Json.StoreItem item : wardrobe.items()) {
            if (!item.slot().equals(slot)) continue;
            out.add(new Choice(item.id(), item.name(), item.owned(), item.price() + " coins - buy it in the launcher"));
        }
        return out;
    }

    /** Emotes are not equipped: pressing one closes the wardrobe and plays it (in a world). */
    private void playEmote(Choice c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            status = "Join a world to play emotes (key B)";
            return;
        }
        onClose();
        if (mc.screen != null) mc.setScreen(null);
        dev.rclient.emote.Emotes.play(c.id());
    }

    private void equip(String slot, Choice c) {
        busy = true;
        status = "Equipping " + c.name() + "…";
        rebuildWidgets();
        SolarApi.equip(token(), slot, c.id()).whenComplete((w, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy = false;
                if (err != null) {
                    status = SolarApi.message(err);
                } else {
                    wardrobe = w;
                    CapeManager.setSelf(slot, c.id());
                    status = c.id().equals("none") ? "Removed your " + slot : "Equipped " + c.name();
                }
                rebuildWidgets();
            });
        });
    }

    @Override
    public void onClose() {
        CapeManager.clearPreview();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        updatePreview();
        super.render(ctx, mouseX, mouseY, delta);
        int left = (width - PANEL_W) / 2;
        SolarUi.header(ctx, font, left, PANEL_W, Icon.WARDROBE, "Wardrobe");
        if (wardrobe != null) {
            String coins = String.valueOf(wardrobe.coins());
            int cx = left + PANEL_W - font.width(coins);
            Icon.COIN.draw(ctx, cx - Icon.SIZE - 3, 10, Theme.YELLOW);
            ctx.drawString(font, coins, cx, 14, Theme.YELLOW_LIGHT, true);
        }
        drawPreview(ctx, left, mouseX, mouseY);
        if (error != null) {
            ctx.drawString(font, error, left + 130, 44, 0xFFFF6B6B, true);
        } else if (wardrobe == null) {
            ctx.drawString(font, "Loading…", left + 130, 44, Theme.TEXT_DIM, false);
        } else if (SLOTS[tab].equals(OUTFITS)) {
            int y = 40 + ((SLOTS.length + TABS_PER_ROW - 1) / TABS_PER_ROW) * 20 + 4;
            if (outfits == null) {
                String msg = outfitsError != null ? outfitsError : "Loading…";
                ctx.drawString(font, msg, left + 130, y + 24, outfitsError != null ? 0xFFFF6B6B : Theme.TEXT_DIM, false);
            } else if (outfits.outfits().isEmpty()) {
                ctx.drawString(font, "Save what you wear now as an outfit.", left + 130, y + 28, Theme.TEXT_DIM, false);
            }
        }
        String hint = hoveredHint();
        if (hint != null) ctx.drawString(font, hint, left + 130, height - 44, Theme.TEXT_DIM, false);
        else if (status != null) ctx.drawString(font, status, left + 130, height - 44, Theme.TEXT, false);
    }

    /** Hovered item previews on your player; otherwise what you have equipped. */
    private void updatePreview() {
        String slot = SLOTS[tab];
        if (slot.equals("emote") || slot.equals(OUTFITS)) {
            CapeManager.clearPreview();
            return;
        }
        for (int i = 0; i < itemButtons.size(); i++) {
            if (itemButtons.get(i).isHovered()) {
                CapeManager.preview(slot, itemChoices.get(i).id());
                return;
            }
        }
        CapeManager.clearPreview();
    }

    private String hoveredHint() {
        for (int i = 0; i < itemButtons.size(); i++) {
            Choice c = itemChoices.get(i);
            if (itemButtons.get(i).isHovered() && !c.available() && c.locked() != null) return "Locked: " + c.locked();
        }
        return null;
    }

    private void drawPreview(GuiGraphics ctx, int left, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int x1 = left, y1 = 40, x2 = left + 120, y2 = height - 40;
        ctx.fill(x1, y1, x2, y2, 0x66000000);
        if (mc.player != null) {
            int size = Math.max(30, Math.min(60, (y2 - y1) / 3));
            InventoryScreen.renderEntityInInventoryFollowsMouse(ctx, x1, y1, x2, y2, size, 0.0625f, mouseX, mouseY, mc.player);
            return;
        }
        // title screen: no player entity, so a flat front view of your skin
        ResourceLocation skin;
        try {
            skin = Branding.playerSkin();
        } catch (Throwable t) {
            return;
        }
        int s = 4, w = 16 * s, cx = (x1 + x2) / 2 - w / 2, cy = y1 + 14;
        Gfx.blit(ctx, skin, cx + 4 * s, cy, 8, 8, 8 * s, 8 * s, 8, 8, 64, 64, -1);            // head
        Gfx.blit(ctx, skin, cx + 4 * s, cy, 40, 8, 8 * s, 8 * s, 8, 8, 64, 64, -1);           // hat layer
        Gfx.blit(ctx, skin, cx + 4 * s, cy + 8 * s, 20, 20, 8 * s, 12 * s, 8, 12, 64, 64, -1); // body
        Gfx.blit(ctx, skin, cx, cy + 8 * s, 44, 20, 4 * s, 12 * s, 4, 12, 64, 64, -1);         // right arm
        Gfx.blit(ctx, skin, cx + 12 * s, cy + 8 * s, 36, 52, 4 * s, 12 * s, 4, 12, 64, 64, -1); // left arm
        Gfx.blit(ctx, skin, cx + 4 * s, cy + 20 * s, 4, 20, 4 * s, 12 * s, 4, 12, 64, 64, -1);  // right leg
        Gfx.blit(ctx, skin, cx + 8 * s, cy + 20 * s, 20, 52, 4 * s, 12 * s, 4, 12, 64, 64, -1); // left leg
        String note = "3D preview in a world";
        ctx.drawString(font, note, (x1 + x2 - font.width(note)) / 2, y2 - 12, Theme.TEXT_DIM, false);
    }
}
