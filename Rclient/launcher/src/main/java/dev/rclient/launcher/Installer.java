package dev.rclient.launcher;

import com.google.gson.*;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Sets up launch profiles in the official Minecraft Launcher:
 * <ul>
 *   <li>Rclient – Fabric 1.21.4 + Rclient + Fabric API in .minecraft/rclient</li>
 *   <li>Fabric – clean Fabric (no mods) for any version in .minecraft/rclient-fabric-&lt;ver&gt;</li>
 *   <li>Vanilla – plain Minecraft for any version, your normal .minecraft folder</li>
 * </ul>
 * The chosen profile gets the newest "lastUsed" time, so the official launcher preselects it.
 */
public class Installer {
    public static final String RCLIENT_MC = "1.21.4";
    public static final String RCLIENT_LOADER = "0.16.14";

    public enum Kind { RCLIENT, FABRIC, VANILLA }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    private final LauncherSettings settings;

    public Installer(LauncherSettings settings) { this.settings = settings; }

    public static Path defaultMinecraftDir() {
        String appdata = System.getenv("APPDATA");
        if (appdata != null) return Paths.get(appdata, ".minecraft");
        String home = System.getProperty("user.home");
        if (System.getProperty("os.name").toLowerCase().contains("mac"))
            return Paths.get(home, "Library", "Application Support", "minecraft");
        return Paths.get(home, ".minecraft");
    }

    public Path rclientDir() { return settings.minecraftDir().resolve("rclient"); }
    public Path rclientMods() { return rclientDir().resolve("mods"); }
    public Path fabricDir(String mc) { return settings.minecraftDir().resolve("rclient-fabric-" + mc); }

    /** Release versions from Mojang's manifest, newest first. */
    public List<String> releases() throws Exception {
        JsonObject m = JsonParser.parseString(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")).getAsJsonObject();
        List<String> out = new ArrayList<>();
        for (JsonElement e : m.getAsJsonArray("versions")) {
            JsonObject v = e.getAsJsonObject();
            if ("release".equals(v.get("type").getAsString())) out.add(v.get("id").getAsString());
        }
        return out;
    }

    /** Installs/updates the profile for this kind; progress(fraction, message). */
    public void prepare(Kind kind, String mc, BiConsumer<Double, String> progress) throws Exception {
        Path root = settings.minecraftDir();
        if (!Files.isDirectory(root))
            throw new IOException("Minecraft folder not found: " + root + "\nInstall and open the official Minecraft Launcher once first.");
        switch (kind) {
            case RCLIENT -> {
                String id = installFabric(RCLIENT_MC, RCLIENT_LOADER, progress);
                progress.accept(0.4, "Copying Rclient mod...");
                Files.createDirectories(rclientMods());
                try (InputStream in = Installer.class.getResourceAsStream("/rclient-mod.jar")) {
                    if (in == null) throw new IOException("Launcher was built without the Rclient mod jar inside.");
                    Files.copy(in, rclientMods().resolve("rclient-" + RCLIENT_MC + ".jar"), StandardCopyOption.REPLACE_EXISTING);
                }
                if (!hasFabricApi(rclientMods())) downloadFabricApi(RCLIENT_MC, rclientMods(), progress);
                progress.accept(0.9, "Writing Rclient profile...");
                writeProfile("rclient", "Rclient", id, rclientDir(), iconDataUri());
            }
            case FABRIC -> {
                String loader = latestLoader(mc);
                String id = installFabric(mc, loader, progress);
                Files.createDirectories(fabricDir(mc).resolve("mods"));
                progress.accept(0.9, "Writing Fabric profile...");
                writeProfile("rclient-fabric", "Fabric " + mc + " (clean)", id, fabricDir(mc), "Crafting_Table");
            }
            case VANILLA -> {
                progress.accept(0.5, "Writing Vanilla profile...");
                writeProfile("rclient-vanilla", "Vanilla " + mc, mc, null, "Grass");
            }
        }
        progress.accept(1.0, "Ready");
    }

    private String latestLoader(String mc) throws Exception {
        JsonArray arr = JsonParser.parseString(get("https://meta.fabricmc.net/v2/versions/loader/" + mc)).getAsJsonArray();
        if (arr.isEmpty()) throw new IOException("Fabric does not support " + mc);
        for (JsonElement e : arr) {
            JsonObject l = e.getAsJsonObject().getAsJsonObject("loader");
            if (l.get("stable").getAsBoolean()) return l.get("version").getAsString();
        }
        return arr.get(0).getAsJsonObject().getAsJsonObject("loader").get("version").getAsString();
    }

    private String installFabric(String mc, String loader, BiConsumer<Double, String> progress) throws Exception {
        String id = "fabric-loader-" + loader + "-" + mc;
        progress.accept(0.15, "Installing Fabric " + loader + " for " + mc + "...");
        Path verDir = settings.minecraftDir().resolve("versions").resolve(id);
        Path verJson = verDir.resolve(id + ".json");
        if (!Files.exists(verJson)) {
            Files.createDirectories(verDir);
            Files.writeString(verJson, get("https://meta.fabricmc.net/v2/versions/loader/" + mc + "/" + loader + "/profile/json"));
        }
        return id;
    }

    private static boolean hasFabricApi(Path mods) throws IOException {
        try (var s = Files.list(mods)) {
            return s.anyMatch(p -> p.getFileName().toString().toLowerCase().startsWith("fabric-api"));
        }
    }

    private void downloadFabricApi(String mc, Path mods, BiConsumer<Double, String> progress) throws Exception {
        String q = "?loaders=" + URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8)
                + "&game_versions=" + URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8);
        JsonArray versions = JsonParser.parseString(get("https://api.modrinth.com/v2/project/fabric-api/version" + q)).getAsJsonArray();
        if (versions.isEmpty()) throw new IOException("No Fabric API build found for " + mc);
        JsonObject file = versions.get(0).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject();
        String name = file.get("filename").getAsString();
        progress.accept(0.6, "Downloading " + name + "...");
        HttpRequest req = HttpRequest.newBuilder(URI.create(file.get("url").getAsString())).header("User-Agent", "Rclient-Launcher/1.1").build();
        http.send(req, HttpResponse.BodyHandlers.ofFile(mods.resolve(name)));
    }

    private void writeProfile(String key, String name, String versionId, Path gameDir, String icon) throws IOException {
        Path f = settings.minecraftDir().resolve("launcher_profiles.json");
        JsonObject root = Files.exists(f) ? JsonParser.parseString(Files.readString(f)).getAsJsonObject() : new JsonObject();
        JsonObject profiles = root.has("profiles") ? root.getAsJsonObject("profiles") : new JsonObject();
        JsonObject p = profiles.has(key) ? profiles.getAsJsonObject(key) : new JsonObject();
        p.addProperty("name", name);
        p.addProperty("type", "custom");
        p.addProperty("lastVersionId", versionId);
        if (gameDir != null) p.addProperty("gameDir", gameDir.toString()); else p.remove("gameDir");
        p.addProperty("javaArgs", "-Xmx" + settings.ramGb() + "G -XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:MaxGCPauseMillis=50");
        p.addProperty("icon", icon);
        if (!p.has("created")) p.addProperty("created", Instant.now().toString());
        p.addProperty("lastUsed", Instant.now().toString());
        profiles.add(key, p);
        root.add("profiles", profiles);
        Files.writeString(f, GSON.toJson(root));
    }

    private static String iconDataUri() throws IOException {
        try (InputStream in = Installer.class.getResourceAsStream("/logo.png")) {
            if (in == null) return "Furnace";
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
        }
    }

    /** Opens the official Minecraft Launcher. Returns false if it could not be found. */
    public boolean openOfficialLauncher() {
        String pf86 = System.getenv("ProgramFiles(x86)"), local = System.getenv("LOCALAPPDATA");
        String[] candidates = {
                "C:\\XboxGames\\Minecraft Launcher\\Content\\Minecraft.exe",
                pf86 == null ? null : pf86 + "\\Minecraft Launcher\\MinecraftLauncher.exe",
                local == null ? null : local + "\\Programs\\Minecraft Launcher\\MinecraftLauncher.exe",
        };
        for (String c : candidates) {
            if (c != null && Files.exists(Paths.get(c))) {
                try { new ProcessBuilder(c).start(); return true; } catch (IOException ignored) {}
            }
        }
        try {
            new ProcessBuilder("explorer.exe", "shell:AppsFolder\\Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft").start();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private String get(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "Rclient-Launcher/1.1").build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode() + " for " + url);
        return r.body();
    }
}
