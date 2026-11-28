package dev.rclient.mixin;

import dev.rclient.solar.PartnerRows;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Edit and Delete stay off while a Solar partner row is selected: those rows aren't the player's saved servers. */
@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin {
    @Shadow protected ServerSelectionList serverSelectionList;
    @Shadow private Button editButton;
    @Shadow private Button deleteButton;

    @Inject(method = "onSelectedChange", at = @At("TAIL"))
    private void rclient$partnerButtons(CallbackInfo ci) {
        if (serverSelectionList == null || !PartnerRows.isPartner(serverSelectionList.getSelected())) return;
        if (editButton != null) editButton.active = false;
        if (deleteButton != null) deleteButton.active = false;
    }
}
