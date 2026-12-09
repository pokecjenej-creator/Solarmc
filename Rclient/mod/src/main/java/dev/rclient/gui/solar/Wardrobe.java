package dev.rclient.gui.solar;

import com.google.gson.JsonObject;
import dev.rclient.cosmetic.CapeManager;
import dev.rclient.solar.Json;
import dev.rclient.solar.SocialJson;
import dev.rclient.solar.SolarApi;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Cosmetics tab of Solar Settings shows and does: your cape, hat, aura, boots, wings, pet and face item, emotes
 * and saved outfits (buying stays in the launcher). Loads from the Solar server and tells the screen to redraw through
 * {@code changed} whenever something arrives; every call happens on the game thread.
 */
final class Wardrobe {
    static final String[] SLOTS = {"cape", "hat", "aura", "boots", "back", "pet", "face", "emote", "outfits"};
    static final String[] SLOT_NAMES = {"Cape", "Hat", "Aura", "Boots", "Wings", "Pet", "Face", "Emotes", "Outfits"};
    static final String OUTFITS = "outfits";

    /** One choice in a slot. {@code locked}: why it can't be worn yet (null when it can). */
    record Choice(String id, String name, boolean available, String locked) {}

    private final Runnable changed;
    Json.Wardrobe wardrobe;
    String error;
    String status;
    boolean busy;
    int slot = 0;
    SocialJson.Outfits outfits;
    String outfitsError;
    String outfitName = "";
    long pendingDelete;

    Wardrobe(Runnable changed) {
        this.changed = changed;
    }

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private static void onGameThread(Runnable r) {
        Minecraft.getInstance().execute(r);
    }

    /** True once the wardrobe has loaded or failed (game tests). */
    boolean settled() {
        return wardrobe != null || error != null;
    }

    String slotId() {
        return SLOTS[slot];
    }

    void load() {
        wardrobe = null;
        error = null;
        SolarApi.wardrobe(token()).whenComplete((w, err) -> onGameThread(() -> {
            if (err != null) error = SolarApi.message(err);
            else wardrobe = w;
            changed.run();
        }));
    }

    /** Reloads without blanking the page (after an outfit or a gift). */
    void refresh() {
        SolarApi.wardrobe(token()).whenComplete((w, err) -> onGameThread(() -> {
            if (err == null) wardrobe = w;
            changed.run();
        }));
    }

    String equipped(String slot) {
        return wardrobe == null ? "none" : wardrobe.equipped().getOrDefault(slot, "none");
    }

    List<Json.StoreItem> slotItems(String slot) {
        List<Json.StoreItem> out = new ArrayList<>();
        for (Json.StoreItem item : wardrobe.items()) if (item.slot().equals(slot)) out.add(item);
        return out;
    }

    List<Choice> choices(String slot) {
        List<Choice> out = new ArrayList<>();
        if (wardrobe == null) return out;
        if (!slot.equals("emote")) out.add(new Choice("none", "None", true, null));
        if (slot.equals("cape")) {
            for (Json.Cape cape : wardrobe.solarCapes()) out.add(new Choice(cape.id(), cape.name(), cape.unlocked(), cape.requirement()));
        }
        for (Json.StoreItem item : wardrobe.items()) {
            if (!item.slot().equals(slot)) continue;
            out.add(new Choice(item.id(), item.name(), item.owned(), item.price() + " coins - buy it in the launcher"));
        }
        return out;
    }

    /** Pressing an item: emotes play (in a world), everything else is put on. Returns true when the screen should close. */
    boolean press(Choice c) {
        String slot = slotId();
        if (slot.equals("emote")) return playEmote(c);
        equip(slot, c);
        return false;
    }

    private boolean playEmote(Choice c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            status = "Join a world to play emotes (key B)";
            changed.run();
            return false;
        }
        dev.rclient.emote.Emotes.play(c.id());
        return true;
    }

    private void equip(String slot, Choice c) {
        busy = true;
        status = "Equipping " + c.name() + "…";
        changed.run();
        SolarApi.equip(token(), slot, c.id()).whenComplete((w, err) -> onGameThread(() -> {
            busy = false;
            if (err != null) {
                status = SolarApi.message(err);
            } else {
                wardrobe = w;
                CapeManager.setSelf(slot, c.id());
                status = c.id().equals("none") ? "Removed your " + slot : "Equipped " + c.name();
            }
            changed.run();
        }));
    }

    // ---- outfits

    /** Runs an outfit action (null: just load the list) and shows what happened. */
    void outfits(String action, JsonObject extra) {
        outfitsError = null;
        busy = true;
        SolarApi.outfits(action == null ? "outfits" : action, token(), extra).whenComplete((o, err) -> onGameThread(() -> {
            busy = false;
            if (err != null) {
                if (outfits == null) outfitsError = SolarApi.message(err);
                status = SolarApi.message(err);
            } else {
                outfits = o;
                if ("outfit_apply".equals(action)) {
                    o.applied().forEach(CapeManager::setSelf);
                    status = o.skipped().isEmpty() ? "Outfit on!" : "Outfit on! You don't own: " + String.join(", ", o.skipped());
                    refresh();
                } else if ("outfit_save".equals(action)) status = "Saved your outfit";
                else if ("outfit_delete".equals(action)) status = "Outfit deleted";
            }
            changed.run();
        }));
    }

    void saveOutfit() {
        String name = outfitName.trim();
        if (name.isEmpty()) name = "Outfit " + (outfits.outfits().size() + 1);
        JsonObject extra = new JsonObject();
        extra.addProperty("name", name);
        outfitName = "";
        pendingDelete = 0;
        status = "Saving…";
        outfits("outfit_save", extra);
    }

    void applyOutfit(SocialJson.Outfit o) {
        JsonObject extra = new JsonObject();
        extra.addProperty("id", o.id());
        pendingDelete = 0;
        status = "Putting on " + o.name() + "…";
        outfits("outfit_apply", extra);
    }

    /** First press asks, second press deletes. */
    void deleteOutfit(SocialJson.Outfit o) {
        if (pendingDelete != o.id()) {
            pendingDelete = o.id();
            status = "Press ? again to delete " + o.name();
            changed.run();
            return;
        }
        pendingDelete = 0;
        JsonObject extra = new JsonObject();
        extra.addProperty("id", o.id());
        outfits("outfit_delete", extra);
    }
}
