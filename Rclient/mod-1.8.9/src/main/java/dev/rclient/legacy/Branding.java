package dev.rclient.legacy;

/** Solar Client names on the Ornithe versions (1.8 - 1.13): the window title, and "SolarConfig" wherever OneConfig shows its own name. */
public final class Branding {
    private Branding() {}

    private static final String NAME = "Solar Client";

    /** "Solar Client 1.12.2" for the running Minecraft version (window title, title-screen corner). */
    public static String title(String mcVersion) {
        return mcVersion == null || mcVersion.isEmpty() ? NAME : NAME + " " + mcVersion;
    }

    /** Title for the Minecraft version this game runs (from Fabric Loader). */
    public static String title() {
        return title(net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse(null));
    }
    private static final String ONECONFIG = "OneConfig";
    private static final String SOLARCONFIG = "SolarConfig";

    /** Replaces "OneConfig" with "SolarConfig" when OneConfig is installed (the SolarConfig skin is only applied then). */
    public static String solarConfig(String text, boolean oneConfigPresent) {
        if (text == null || !oneConfigPresent || !text.contains(ONECONFIG)) return text;
        return text.replace(ONECONFIG, SOLARCONFIG);
    }
}
