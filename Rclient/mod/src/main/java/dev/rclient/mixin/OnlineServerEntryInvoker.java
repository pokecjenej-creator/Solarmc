package dev.rclient.mixin;

import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Builds vanilla server rows for the Solar partner servers (constructor of the inner class, outer list first). */
@Mixin(ServerSelectionList.OnlineServerEntry.class)
public interface OnlineServerEntryInvoker {
    @Invoker("<init>")
    static ServerSelectionList.OnlineServerEntry rclient$create(ServerSelectionList list, JoinMultiplayerScreen screen, ServerData data) {
        throw new AssertionError();
    }
}
