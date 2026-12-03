package dev.rclient.compat;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** The camera (position, yaw, pitch) and the current dimension id, on every version. */
public final class CameraView {
    private CameraView() {}

    public static Camera camera() {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26.2 {
        /*return mc.gameRenderer.mainCamera();
        *///?} else {
        return mc.gameRenderer.getMainCamera();
        //?}
    }

    public static Vec3 position(Camera c) {
        //? if >=1.21.11 {
        /*return c.position();
        *///?} else {
        return c.getPosition();
        //?}
    }

    public static float yaw(Camera c) {
        //? if >=1.21.11 {
        /*return c.yRot();
        *///?} else {
        return c.getYRot();
        //?}
    }

    public static float pitch(Camera c) {
        //? if >=1.21.11 {
        /*return c.xRot();
        *///?} else {
        return c.getXRot();
        //?}
    }

    /** "minecraft:overworld", or "" without a world. */
    public static String dimension() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "";
        //? if >=1.21.11 {
        /*return mc.level.dimension().identifier().toString();
        *///?} else {
        return mc.level.dimension().location().toString();
        //?}
    }
}
