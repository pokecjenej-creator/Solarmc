package dev.rclient.mixin;

import dev.rclient.mods.impl.ChatCopy;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Click-to-copy: a left click on a chat message that nothing else used (links, the text box) copies the message. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    //? if >=1.21.9 {
    /*@Inject(method = "mouseClicked", at = @At("RETURN"), cancellable = true)
    private void rclient$copy(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && e.button() == 0 && ChatCopy.copyAt(e.x(), e.y())) cir.setReturnValue(true);
    }
    *///?} else {
    @Inject(method = "mouseClicked", at = @At("RETURN"), cancellable = true)
    private void rclient$copy(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && button == 0 && ChatCopy.copyAt(x, y)) cir.setReturnValue(true);
    }
    //?}
}
