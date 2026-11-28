package dev.rclient.legacy;

/** Solar Client names on 1.8.9: the window title, and "SolarConfig" wherever OneConfig shows its own name. */
public final class Branding {
    private Branding() {}

    public static final String WINDOW_TITLE = "Solar Client 1.8.9";
    private static final String ONECONFIG = "OneConfig";
    private static final String SOLARCONFIG = "SolarConfig";

    /** Replaces "OneConfig" with "SolarConfig" when OneConfig is installed (the SolarConfig skin is only applied then). */
    public static String solarConfig(String text, boolean oneConfigPresent) {
        if (text == null || !oneConfigPresent || !text.contains(ONECONFIG)) return text;
        return text.replace(ONECONFIG, SOLARCONFIG);
    }
}
