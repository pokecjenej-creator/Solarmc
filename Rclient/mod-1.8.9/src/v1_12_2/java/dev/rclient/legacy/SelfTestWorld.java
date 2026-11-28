package dev.rclient.legacy;

import net.minecraft.world.GameMode;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;

/** Self-test world settings: from 1.12 GameMode is its own class. */
final class SelfTestWorld {
    private SelfTestWorld() {}

    static WorldSettings flatCreative() {
        return new WorldSettings(1L, GameMode.CREATIVE, false, false, WorldGeneratorType.FLAT);
    }
}
