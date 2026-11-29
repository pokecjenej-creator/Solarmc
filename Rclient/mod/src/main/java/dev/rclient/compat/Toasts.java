package dev.rclient.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/** Vanilla system toasts (top right) on every version. Call on the client thread. */
public final class Toasts {
    private Toasts() {}

    private static final SystemToast.SystemToastId ID = new SystemToast.SystemToastId(6000L);

    public static void show(String title, String body) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26.2 {
        /*SystemToast.add(mc.gui.toastManager(), ID, Component.literal(title), Component.literal(body));
        *///?} elif >=1.21.2 {
        SystemToast.add(mc.getToastManager(), ID, Component.literal(title), Component.literal(body));
        //?} else {
        /*SystemToast.add(mc.getToasts(), ID, Component.literal(title), Component.literal(body));
        *///?}
    }
}
