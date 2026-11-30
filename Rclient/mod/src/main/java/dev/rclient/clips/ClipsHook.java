package dev.rclient.clips;

import net.minecraft.client.Minecraft;

/** Entry point for the frame-end mixin (GpuApi stays package-private). */
public final class ClipsHook {
    private ClipsHook() {}

    public static void frameEnd(Minecraft mc) {
        Clips.onFrameEnd(GpuApi.mainTarget(mc));
    }
}
