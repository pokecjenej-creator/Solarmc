package dev.rclient.launcher;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.prefs.Preferences;

/** Launcher preferences stored in the user registry/prefs. */
public class LauncherSettings {
    private final Preferences p = Preferences.userRoot().node("rclient-launcher");

    public Path minecraftDir() { return Paths.get(p.get("mcDir", Installer.defaultMinecraftDir().toString())); }
    public void minecraftDir(Path d) { p.put("mcDir", d.toString()); }

    public int ramGb() { return p.getInt("ram", 4); }
    public void ramGb(int g) { p.putInt("ram", g); }
}
