package dev.rclient.mixin;

import dev.rclient.gui.ConnectionScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers which server is being joined, so the connecting screen can say "Joining Hypixel". */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenServerMixin {
    @Inject(method = "connect", at = @At("HEAD"))
    private void rclient$remember(Minecraft mc, ServerAddress address, ServerData data, TransferState transfer, CallbackInfo ci) {
        ConnectionScreens.connecting(data == null ? null : data.name, address.getHost());
    }
}
