package dev.rclient.mods;

/** Tiny mods for the model tests (no Minecraft classes). */
final class TestMods {
    private TestMods() {}

    enum Style { A, B, C }

    static final class Coords extends SolarMod {
        final Setting.Int decimals = add(new Setting.Int("decimals", "Decimals", 0, 0, 2));
        final Setting.Color color = add(new Setting.Color("color", "Color", 0xFFFFFFFF));
        final Setting.Choice<Style> style = add(new Setting.Choice<>("style", "Style", Style.A));
        final Setting.Bool biome = add(new Setting.Bool("biome", "Biome", false));
        final Setting.Float size = add(new Setting.Float("size", "Size", 1f, 0.5f, 2f));
        Coords() { super("coordinates", "Coordinates", Category.HUD, false, true); }
    }

    static final class Reach extends SolarMod {
        Reach() { super("reach", "Reach Display", Category.PVP, true, false); }
    }
}
