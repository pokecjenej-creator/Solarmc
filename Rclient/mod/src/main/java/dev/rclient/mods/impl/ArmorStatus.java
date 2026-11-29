package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Your armour and held item, with durability. */
public final class ArmorStatus extends HudMod {
    public enum Durability { PERCENT, NUMBER, NONE }

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    private static final int ROW = 17;

    public final Setting.Choice<Durability> durability = add(new Setting.Choice<>("durability", "Durability", Durability.PERCENT));
    public final Setting.Bool heldItem = add(new Setting.Bool("heldItem", "Show held item", true));
    public final Setting.Color textColor = add(new Setting.Color("textColor", "Text color", 0xFFFFFFFF));

    public ArmorStatus() { super("armorstatus", "Armor Status", Category.PVP, false, false); }

    @Override public String glyph() { return "ARM"; }

    @Override public String description() { return "Your armor and held item with durability."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.RIGHT, 4, -16, 1f); }

    private List<ItemStack> items(boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        List<ItemStack> l = new ArrayList<>();
        if (preview || mc.player == null) {
            l.add(damaged(new ItemStack(Items.DIAMOND_HELMET), 40));
            l.add(damaged(new ItemStack(Items.DIAMOND_CHESTPLATE), 120));
            l.add(new ItemStack(Items.DIAMOND_LEGGINGS));
            l.add(damaged(new ItemStack(Items.DIAMOND_BOOTS), 300));
            if (heldItem.get()) l.add(damaged(new ItemStack(Items.DIAMOND_SWORD), 500));
            return l;
        }
        for (EquipmentSlot s : SLOTS) {
            if (s == EquipmentSlot.MAINHAND && !heldItem.get()) continue;
            ItemStack st = mc.player.getItemBySlot(s);
            if (!st.isEmpty()) l.add(st);
        }
        return l;
    }

    private static ItemStack damaged(ItemStack s, int dmg) {
        s.setDamageValue(dmg);
        return s;
    }

    private String text(ItemStack s) {
        if (s.isDamageableItem() && s.getMaxDamage() > 0) {
            int left = s.getMaxDamage() - s.getDamageValue();
            return switch (durability.get()) {
                case PERCENT -> left * 100 / s.getMaxDamage() + "%";
                case NUMBER -> String.valueOf(left);
                case NONE -> "";
            };
        }
        return s.getCount() > 1 ? String.valueOf(s.getCount()) : "";
    }


    @Override
    public int width() {
        Font font = Minecraft.getInstance().font;
        int w = 0;
        for (ItemStack s : items(previewing)) w = Math.max(w, font.width(text(s)));
        return 16 + (w > 0 ? w + 4 : 0);
    }

    @Override
    public int height() { return Math.max(ROW, items(previewing).size() * ROW); }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        Font font = Minecraft.getInstance().font;
        int y = 0;
        for (ItemStack s : items(preview)) {
            ctx.renderItem(s, 0, y);
            String t = text(s);
            if (!t.isEmpty()) ctx.drawString(font, t, 20, y + 4, color(s), true);
            y += ROW;
        }
    }

    /** Text colour, turning red as the item wears out. */
    private int color(ItemStack s) {
        if (!s.isDamageableItem() || s.getMaxDamage() <= 0) return textColor.get();
        float left = 1f - (float) s.getDamageValue() / s.getMaxDamage();
        return left < 0.15f ? 0xFFFF5555 : left < 0.4f ? 0xFFFFAA00 : textColor.get();
    }
}
