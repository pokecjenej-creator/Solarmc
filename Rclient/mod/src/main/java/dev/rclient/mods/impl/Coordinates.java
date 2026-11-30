package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Your position (the same numbers F3 shows), with optional facing, biome and chunk. */
public final class Coordinates extends TextHudMod {
    public final Setting.Int decimals = add(new Setting.Int("decimals", "Decimals", 0, 0, 2));
    public final Setting.Bool facing = add(new Setting.Bool("facing", "Show facing", true));
    public final Setting.Bool biome = add(new Setting.Bool("biome", "Show biome", false));
    public final Setting.Bool chunk = add(new Setting.Bool("chunk", "Show chunk", false));

    public Coordinates() { super("coordinates", "Coordinates", true); }

    @Override public String description() { return "Your X / Y / Z position, facing, biome and chunk."; }

    @Override public String glyph() { return "XYZ"; }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        List<String> l = new ArrayList<>();
        if (preview) {
            l.add("XYZ: " + HudFormat.coords(128.4, 64, -256.7, decimals.get()));
            if (facing.get()) l.add("Facing: North (-Z)");
            if (biome.get()) l.add("Biome: Plains");
            if (chunk.get()) l.add("Chunk: 8, -17");
            return l;
        }
        Player p = mc.player;
        l.add("XYZ: " + HudFormat.coords(p.getX(), p.getY(), p.getZ(), decimals.get()));
        if (facing.get()) l.add("Facing: " + HudFormat.compass(p.getYRot()) + " (" + HudFormat.axis(p.getYRot()) + ")");
        BlockPos pos = p.blockPosition();
        if (biome.get()) l.add("Biome: " + biomeName(mc, pos));
        if (chunk.get()) l.add("Chunk: " + (pos.getX() >> 4) + ", " + (pos.getZ() >> 4));
        return l;
    }

    private static String biomeName(Minecraft mc, BlockPos pos) {
        //? if >=1.21.11 {
        /*String path = mc.level.getBiome(pos).unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown");
        *///?} else {
        String path = mc.level.getBiome(pos).unwrapKey().map(k -> k.location()).map(id -> id.getPath()).orElse("unknown");
        //?}
        StringBuilder b = new StringBuilder();
        for (String w : path.split("_")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return b.toString();
    }
}
