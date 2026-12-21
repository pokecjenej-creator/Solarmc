package dev.rclient.mixin;

import dev.rclient.solar.Json;
import dev.rclient.solar.PartnerRows;
import dev.rclient.solar.Partners;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.multiplayer.SolarPartnersHeader;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Solar partner servers at the top of the Multiplayer list: a gold header and one vanilla server row per partner.
 * The rows hold their own ServerData, which is never added to the player's ServerList (servers.dat).
 */
@Mixin(ServerSelectionList.class)
public abstract class ServerSelectionListMixin extends net.minecraft.client.gui.components.ObjectSelectionList<ServerSelectionList.Entry> implements PartnerRows.List {
    private ServerSelectionListMixin(net.minecraft.client.Minecraft mc, int w, int h, int y, int itemHeight) { super(mc, w, h, y, itemHeight); }

    @Shadow @Final private JoinMultiplayerScreen screen;

    @Unique private final List<ServerSelectionList.Entry> rclient$rows = new ArrayList<>();
    @Unique private List<Json.FeaturedServer> rclient$built = List.of();
    @Unique private boolean rclient$removed;

    @Shadow
    private void refreshEntries() {
        throw new AssertionError();
    }

    @Override
    public int rclient$offset() {
        return rclient$rows.size();
    }

    /** Moves saved server a to b (indices in the ServerList) when partner rows sit above the saved ones. */
    @Override
    public void rclient$moveSaved(int a, int b) {
        int offset = rclient$offset();
        net.minecraft.client.multiplayer.ServerList servers = screen.getServers();
        servers.swap(a, b);
        //? if >=1.21.9 {
        /*swap(a + offset, b + offset);
        *///?} else {
        ((ServerSelectionList) (Object) this).updateOnlineServers(servers);
        ServerSelectionList.Entry moved = children().get(b + offset);
        setSelected(moved);
        ensureVisible(moved);
        //?}
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void rclient$init(CallbackInfo ci) {
        Partners.refresh(() -> {
            if (rclient$removed) return;
            rclient$rebuild();
            refreshEntries();
        });
    }

    /** (Re)creates the header and partner rows when the partner list differs from the one they were built from. */
    @Unique
    private void rclient$rebuild() {
        List<Json.FeaturedServer> partners = Partners.current();
        if (partners.equals(rclient$built) && (partners.isEmpty() || !rclient$rows.isEmpty())) return;
        rclient$closeRows();
        rclient$built = partners;
        if (partners.isEmpty()) return;
        rclient$rows.add(new SolarPartnersHeader());
        ServerSelectionList self = (ServerSelectionList) (Object) this;
        for (Json.FeaturedServer p : partners) {
            ServerData data = new ServerData("§6★§r " + p.title(), p.address(), ServerData.Type.OTHER);
            data.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
            PartnerRows.CREATING.set(true);
            try {
                ServerSelectionList.OnlineServerEntry row = OnlineServerEntryInvoker.rclient$create(self, screen, data);
                ((PartnerRows.Row) row).rclient$markPartner(p.description());
                rclient$rows.add(row);
            } finally {
                PartnerRows.CREATING.set(false);
            }
        }
    }

    @Unique
    private void rclient$closeRows() {
        for (ServerSelectionList.Entry e : rclient$rows) e.close();
        rclient$rows.clear();
    }

    //? if >=1.21.9 {
    /*@org.spongepowered.asm.mixin.injection.ModifyArg(method = "refreshEntries", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/multiplayer/ServerSelectionList;replaceEntries(Ljava/util/Collection;)V"))
    private java.util.Collection<ServerSelectionList.Entry> rclient$prependPartners(java.util.Collection<ServerSelectionList.Entry> entries) {
        rclient$rebuild();
        if (rclient$rows.isEmpty()) return entries;
        // vanilla passes its own ArrayList and re-selects from it afterwards, so insert in place
        if (entries instanceof List<ServerSelectionList.Entry> l) {
            l.addAll(0, rclient$rows);
            return l;
        }
        List<ServerSelectionList.Entry> out = new ArrayList<>(rclient$rows);
        out.addAll(entries);
        return out;
    }
    *///?} else {
    @Inject(method = "refreshEntries", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/multiplayer/ServerSelectionList;clearEntries()V", shift = At.Shift.AFTER))
    private void rclient$addPartners(CallbackInfo ci) {
        rclient$rebuild();
        for (ServerSelectionList.Entry e : rclient$rows) addEntry(e);
    }
    //?}

    @Inject(method = "removed", at = @At("TAIL"))
    private void rclient$removed(CallbackInfo ci) {
        rclient$removed = true;
        rclient$closeRows();
    }
}
