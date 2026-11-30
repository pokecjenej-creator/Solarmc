package dev.rclient;

import dev.rclient.legacy.Branding;
import net.ornithemc.osl.branding.api.BrandingContext;
import net.ornithemc.osl.branding.api.BrandingPatchEvents;
import net.ornithemc.osl.branding.api.Operation;
import net.ornithemc.osl.entrypoints.api.client.ClientModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Solar Client for the Ornithe Minecraft versions (1.8 - 1.13). Same class name and {@link #LOG} as the 1.21+ mod, so shared classes compile here. */
public final class RClient implements ClientModInitializer {
    public static final String NAME = "Solar Client";
    public static final Logger LOG = LogManager.getLogger(NAME);

    @Override
    public void initClient() {
        LOG.info("{} loaded", Branding.title());
        try {
            // Title screen corner: "Solar Client 1.8.9" instead of "Minecraft 1.8.9/Fabric" (Ornithe's branding API).
            // REPLACE swaps the "Minecraft 1.8.9" part; optional, so another mod's branding can never crash the game.
            BrandingPatchEvents.REGISTER_MODIFIER_COMPONENT.register(registry -> registry.register(
                    BrandingContext.TITLE_SCREEN, "rclient", Operation.REPLACE, Branding.title(), 0, false));
        } catch (Throwable t) {
            LOG.warn("Could not change the title screen branding: {}", t.toString());
        }
    }
}
