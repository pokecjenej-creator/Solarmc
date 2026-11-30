package dev.rclient.mixin;

import org.objectweb.asm.Opcodes;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.rclient.solar.PartnerRows;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the player's saved server list safe while Solar partner rows sit above it.
 * Vanilla uses a row's position in the whole list as its index in the saved ServerList (move up/down). With N
 * partner rows on top that index is N too high, so it is mapped back to the row's position among the saved servers.
 * Partner rows themselves never move, never save servers.dat, and show the admin's description on line 2.
 */
@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class OnlineServerEntryMixin implements PartnerRows.Row {
    //? if >=26.1 {
    /*@Unique private static final String RENDER = "extractContent";
    *///?} else if >=1.21.9 {
    /*@Unique private static final String RENDER = "renderContent";
    *///?} else {
    @Unique private static final String RENDER = "render";
    //?}

    @Shadow @Final private JoinMultiplayerScreen screen;
    @Shadow @Final private ServerData serverData;

    @Unique private boolean rclient$partner;
    @Unique private String rclient$description = "";

    @Override
    public boolean rclient$isPartner() {
        return rclient$partner;
    }

    @Override
    public String rclient$description() {
        return rclient$description;
    }

    @Override
    public void rclient$markPartner(String description) {
        rclient$partner = true;
        rclient$description = description == null ? "" : description;
    }

    @Unique
    private int rclient$offset() {
        ServerSelectionList list = ((JoinMultiplayerScreenAccessor) screen).rclient$list();
        return list instanceof PartnerRows.List p ? p.rclient$offset() : 0;
    }

    /** Partner rows get their own favicon texture so closing one never frees a saved server's icon with the same address. */
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/FaviconTexture;forServer(Lnet/minecraft/client/renderer/texture/TextureManager;Ljava/lang/String;)Lnet/minecraft/client/gui/screens/FaviconTexture;"),
            index = 1)
    private String rclient$partnerIcon(String address) {
        return PartnerRows.CREATING.get() ? "solar-partner." + address : address;
    }

    /** children().indexOf(row) -> index among the saved servers; partner rows report 0 (no "move up"). */
    @ModifyExpressionValue(method = {"keyPressed", "mouseClicked", RENDER},
            at = @At(value = "INVOKE", target = "Ljava/util/List;indexOf(Ljava/lang/Object;)I"))
    private int rclient$savedIndex(int index) {
        return rclient$partner ? 0 : index - rclient$offset();
    }

    //? if <1.21.9 {
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = RENDER, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int rclient$savedRenderIndex(int index) {
        return rclient$partner ? 0 : index - rclient$offset();
    }
    //?}

    /** ServerList.size() seen by partner rows is 1, so with index 0 they never offer "move down". */
    @ModifyExpressionValue(method = {"keyPressed", "mouseClicked", RENDER},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerList;size()I"))
    private int rclient$savedSize(int size) {
        return rclient$partner ? 1 : size;
    }

    /** Line 2 of a partner row: the admin's description, unless the server is unreachable or incompatible. */
    @ModifyExpressionValue(method = RENDER, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/client/multiplayer/ServerData;motd:Lnet/minecraft/network/chat/Component;"))
    private Component rclient$partnerMotd(Component motd) {
        if (!rclient$partner || rclient$description.isEmpty()) return motd;
        ServerData.State state = serverData.state();
        if (state == ServerData.State.UNREACHABLE || state == ServerData.State.INCOMPATIBLE) return motd;
        return Component.literal(rclient$description);
    }

    @Inject(method = "swap", at = @At("HEAD"), cancellable = true)
    private void rclient$swap(int a, int b, CallbackInfo ci) {
        if (rclient$partner) {
            ci.cancel();
            return;
        }
        int offset = rclient$offset();
        if (offset == 0) return;
        ci.cancel();
        ((PartnerRows.List) ((JoinMultiplayerScreenAccessor) screen).rclient$list()).rclient$moveSaved(a, b);
    }

    /** Vanilla saves servers.dat when a row's icon changes; partner rows aren't in it. */
    @Inject(method = "updateServerList", at = @At("HEAD"), cancellable = true)
    private void rclient$noSave(CallbackInfo ci) {
        if (rclient$partner) ci.cancel();
    }
}
