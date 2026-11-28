package dev.rclient;

import net.fabricmc.api.ClientModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Solar Client "lite" for Fabric 1.14 - 1.20. Same class name and {@link #LOG} as the full mod, so shared classes compile. */
public final class RClient implements ClientModInitializer {
    public static final String NAME = "Solar Client";
    public static final Logger LOG = LogManager.getLogger(NAME);

    @Override
    public void onInitializeClient() {
        LOG.info("{} (lite) loaded", NAME);
    }
}
