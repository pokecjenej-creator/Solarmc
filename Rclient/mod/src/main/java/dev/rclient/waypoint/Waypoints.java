package dev.rclient.waypoint;

import dev.rclient.RClient;
import dev.rclient.compat.CameraView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The waypoints of the world you're in: one file per server address or singleplayer world under
 * config/solar/waypoints/. Loaded when you join, saved on every change. Client thread only.
 */
public final class Waypoints {
    private Waypoints() {}

    private static final List<Waypoint> LIST = new ArrayList<>();
    /** File name of the loaded world, null when not in a world. */
    private static String loaded;

    public static List<Waypoint> list() { return Collections.unmodifiableList(LIST); }

    /** True while in a world (waypoints can be added). */
    public static boolean ready() { return loaded != null; }

    /** Follows joining and leaving worlds (call every tick). */
    public static void tick(Minecraft mc) {
        String now = mc.level == null || mc.player == null ? null : currentFile(mc);
        if (now == null ? loaded == null : now.equals(loaded)) return;
        LIST.clear();
        loaded = now;
        if (now == null) return;
        Path f = dir(mc).resolve(now);
        try {
            if (Files.exists(f)) LIST.addAll(WaypointStore.read(Files.readString(f, StandardCharsets.UTF_8)));
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't read waypoints {}: {}", f, e.toString());
        }
    }

    private static Path dir(Minecraft mc) {
        return mc.gameDirectory.toPath().resolve("config").resolve("solar").resolve("waypoints");
    }

    private static String currentFile(Minecraft mc) {
        if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
            Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return WaypointStore.fileName(true, root.getFileName() == null ? "world" : root.getFileName().toString());
        }
        ServerData s = mc.getCurrentServer();
        if (s == null) return WaypointStore.fileName(false, "unknown");
        return WaypointStore.fileName(false, s.isRealm() ? "realm_" + s.name : s.ip);
    }

    public static void save() {
        if (loaded == null) return;
        Minecraft mc = Minecraft.getInstance();
        Path f = dir(mc).resolve(loaded);
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, WaypointStore.write(LIST), StandardCharsets.UTF_8);
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't save waypoints {}: {}", f, e.toString());
        }
    }

    /** Adds a waypoint at your feet; null when not in a world or the list is full. */
    public static Waypoint addHere() {
        Minecraft mc = Minecraft.getInstance();
        if (loaded == null || mc.player == null || LIST.size() >= WaypointStore.MAX_WAYPOINTS) return null;
        Waypoint w = new Waypoint(WaypointStore.nextName(LIST), mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ(),
                CameraView.dimension(), WaypointStore.nextColor(LIST), true);
        LIST.add(w);
        save();
        return w;
    }

    public static void remove(Waypoint w) {
        if (LIST.remove(w)) save();
    }
}
