package dev.rclient.legacy;

import dev.rclient.cosmetic.CapeService;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.player.PlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Solar capes on the Ornithe versions: reports the players around you to the shared {@link CapeService}. */
public final class CapeLookup {
    private CapeLookup() {}

    public static String capeFor(UUID uuid) {
        return CapeService.capeFor(uuid);
    }

    public static String texturePath(String capeId, long nowMs) {
        return CapeService.texturePath(capeId, nowMs);
    }

    /** Called every client tick. */
    public static void tick(Minecraft mc) {
        if (mc.world == null || mc.player == null) {
            CapeService.tick(null, List.of());
            return;
        }
        List<UUID> around = new ArrayList<>();
        for (PlayerEntity p : mc.world.players) around.add(p.getUuid());
        CapeService.tick(mc.player.getUuid(), around);
    }
}
