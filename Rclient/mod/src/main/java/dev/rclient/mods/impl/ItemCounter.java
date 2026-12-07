package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.ItemCounts;
import dev.rclient.mods.ItemCounts.Group;
import dev.rclient.mods.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Item counter: arrows, ender pearls, golden apples and more, counted from your own inventory. */
public final class ItemCounter extends HudMod {
    public enum Layout { VERTICAL, HORIZONTAL }

    private static final int ROW = 17, CELL_GAP = 6;

    private final Map<Group, Setting.Bool> show = new EnumMap<>(Group.class);
    public final Setting.Choice<Layout> layout;
    public final Setting.Bool hideEmpty;
    public final Setting.Color textColor;

    /** Counted once a tick, not every frame. */
    private Map<Group, Integer> counts = ItemCounts.tally(List.of());

    public ItemCounter() {
        super("itemcounter", "Item Counter", Category.PVP, true, false);
        show.put(Group.ARROWS, add(new Setting.Bool("arrows", "Arrows", true)));
        show.put(Group.ENDER_PEARLS, add(new Setting.Bool("pearls", "Ender pearls", true)));
        show.put(Group.GOLDEN_APPLES, add(new Setting.Bool("gapples", "Golden apples", true)));
        show.put(Group.TOTEMS, add(new Setting.Bool("totems", "Totems", false)));
        show.put(Group.SPLASH_POTIONS, add(new Setting.Bool("splashPotions", "Splash potions", false)));
        show.put(Group.FIREWORKS, add(new Setting.Bool("fireworks", "Firework rockets", false)));
        show.put(Group.WIND_CHARGES, add(new Setting.Bool("windCharges", "Wind charges", false)));
        layout = add(new Setting.Choice<>("layout", "Layout", Layout.VERTICAL));
        hideEmpty = add(new Setting.Bool("hideEmpty", "Hide items you don't have", true));
        textColor = add(new Setting.Color("textColor", "Text color", 0xFFFFFFFF));
    }

    @Override public String description() { return "Counts arrows, pearls, golden apples and more in your inventory."; }

    @Override public String glyph() { return "ITM"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.RIGHT, 4, 60, 1f); }

    private static Item icon(Group g) {
        return switch (g) {
            case ARROWS -> Items.ARROW;
            case ENDER_PEARLS -> Items.ENDER_PEARL;
            case GOLDEN_APPLES -> Items.GOLDEN_APPLE;
            case TOTEMS -> Items.TOTEM_OF_UNDYING;
            case SPLASH_POTIONS -> Items.SPLASH_POTION;
            case FIREWORKS -> Items.FIREWORK_ROCKET;
            case WIND_CHARGES -> Items.WIND_CHARGE;
        };
    }

    /** Recounts your inventory (called every client tick while the mod is on). */
    public void tick(Minecraft mc) {
        if (!enabled() || mc.player == null) return;
        Inventory inv = mc.player.getInventory();
        List<ItemCounts.Stack> stacks = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) stacks.add(new ItemCounts.Stack(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getCount()));
        }
        counts = ItemCounts.tally(stacks);
    }

    /** Groups to draw now with their counts. */
    private List<Map.Entry<Group, Integer>> rows(boolean preview) {
        boolean sample = preview || Minecraft.getInstance().player == null;
        List<Map.Entry<Group, Integer>> l = new ArrayList<>();
        for (Group g : Group.values()) {
            if (!show.get(g).get()) continue;
            int n = sample ? sample(g) : counts.getOrDefault(g, 0);
            if (n == 0 && hideEmpty.get() && !sample) continue;
            l.add(Map.entry(g, n));
        }
        return l;
    }

    private static int sample(Group g) {
        return switch (g) {
            case ARROWS -> 64;
            case ENDER_PEARLS -> 16;
            case GOLDEN_APPLES -> 8;
            default -> 2;
        };
    }

    private int cellWidth(Font font, int n) {
        return 16 + 2 + font.width(String.valueOf(n));
    }

    @Override
    public int width() {
        Font font = Minecraft.getInstance().font;
        List<Map.Entry<Group, Integer>> l = rows(previewing);
        if (l.isEmpty()) return previewing ? 16 : 0;
        int w = 0;
        for (var e : l) {
            int c = cellWidth(font, e.getValue());
            w = layout.get() == Layout.VERTICAL ? Math.max(w, c) : w + c + CELL_GAP;
        }
        return layout.get() == Layout.VERTICAL ? w : w - CELL_GAP;
    }

    @Override
    public int height() {
        int n = rows(previewing).size();
        if (n == 0) return previewing ? ROW : 0;
        return layout.get() == Layout.VERTICAL ? n * ROW - 1 : 16;
    }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        Font font = Minecraft.getInstance().font;
        int x = 0, y = 0;
        for (var e : rows(preview)) {
            ctx.renderItem(new ItemStack(icon(e.getKey())), x, y);
            String t = String.valueOf(e.getValue());
            ctx.drawString(font, t, x + 18, y + 4, e.getValue() == 0 ? 0xFFFF5555 : textColor.get(), true);
            if (layout.get() == Layout.VERTICAL) y += ROW;
            else x += cellWidth(font, e.getValue()) + CELL_GAP;
        }
    }
}
