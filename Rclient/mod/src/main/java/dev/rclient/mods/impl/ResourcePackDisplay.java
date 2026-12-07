package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.ResourcePackNames;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.Pack;

import java.util.ArrayList;
import java.util.List;

/** The resource packs you are using, top pack first. */
public final class ResourcePackDisplay extends TextHudMod {
    public final Setting.Int maxPacks = add(new Setting.Int("maxPacks", "Packs shown", 1, 1, 5));
    public final Setting.Bool label = add(new Setting.Bool("label", "\"Pack:\" label", true));

    public ResourcePackDisplay() { super("resourcepack", "Resource Pack Display", Category.HUD, true, false); }

    @Override public String description() { return "Shows the resource pack you are using."; }

    @Override public String glyph() { return "RP"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.BOTTOM_RIGHT, 4, 4, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        List<String> names;
        if (preview) {
            names = List.of("Faithful 32x", "Default Dark Mode").subList(0, Math.min(2, maxPacks.get()));
        } else {
            List<ResourcePackNames.Pack> selected = new ArrayList<>();
            for (Pack p : mc.getResourcePackRepository().getSelectedPacks()) {
                selected.add(new ResourcePackNames.Pack(p.getId(), p.getTitle().getString()));
            }
            names = ResourcePackNames.shown(selected, maxPacks.get());
            if (names.isEmpty()) names = List.of("Default");
        }
        if (!label.get()) return names;
        List<String> out = new ArrayList<>(names);
        out.set(0, "Pack: " + out.get(0));
        return out;
    }
}
