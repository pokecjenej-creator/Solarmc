package dev.rclient.legacy;

import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;

/** Self-test world settings: 1.8 - 1.11 keep GameMode inside WorldSettings. */
final class SelfTestWorld {
    private SelfTestWorld() {}

    static WorldSettings flatCreative() {
        return new WorldSettings(1L, WorldSettings.GameMode.CREATIVE, false, false, WorldGeneratorType.FLAT);
    }
}
