package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SurvivalInfo;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** A warning when your armour or the items in your hands are about to break. */
public final class LowDurability extends TextHudMod {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    public final Setting.Int percent = add(new Setting.Int("percent", "Warn below (%)", 10, 1, 50));

    public LowDurability() { super("lowdurability", "Wear Alert", Category.MECHANIC, true, false); }

    @Override public String description() { return "Warns you before your armour or tools break."; }

    @Override public String glyph() { return "DUR"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.BOTTOM, 0, 70, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("! Diamond Boots: 7% left");
        List<String> out = new ArrayList<>();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = mc.player.getItemBySlot(slot);
            if (s.isEmpty() || !s.isDamageableItem()) continue;
            int max = s.getMaxDamage();
            if (SurvivalInfo.lowDurability(max, s.getDamageValue(), percent.get())) {
                out.add("! " + s.getHoverName().getString() + ": " + (max - s.getDamageValue()) * 100 / max + "% left");
            }
        }
        return out;
    }
}
