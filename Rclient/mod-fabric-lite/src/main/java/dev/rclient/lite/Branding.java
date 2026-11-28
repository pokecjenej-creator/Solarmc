package dev.rclient.lite;

/** Solar Client names on the lite versions. */
public final class Branding {
    private Branding() {}

    /** "Minecraft* 1.20.1 - Singleplayer" reads "Solar Client 1.20.1 - Singleplayer"; other titles are left alone. */
    public static String windowTitle(String title) {
        if (title == null) return null;
        if (title.startsWith("Minecraft* ")) return "Solar Client " + title.substring("Minecraft* ".length());
        if (title.startsWith("Minecraft ")) return "Solar Client " + title.substring("Minecraft ".length());
        return title;
    }
}
