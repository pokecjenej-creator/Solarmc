package dev.rclient.media;

import dev.rclient.RClient;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads what the system media controls are playing, for the music player. On Windows that is SMTC (the volume flyout's
 * media controls) through a small PowerShell script (assets/rclient/media/smtc.ps1): Spotify, browsers and other
 * players, with no account or API key. The script runs only while something wants it ({@link #want}) and quits when
 * the game closes (its stdin closes). Plain Java; the music player turns {@link #state()} into a HUD widget.
 */
public final class MediaSession {
    private static final long IDLE_STOP_MS = 5000, RETRY_MS = 15000;

    private volatile MediaState state = MediaState.NONE;
    private volatile byte[] pendingArt;
    private Process process;
    private Writer commands;
    private long wantedUntil, nextStart;
    private boolean spotifyOnly;
    private String problem = "";

    /** Windows: the only system with a media session reader so far. */
    public static boolean supported() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public MediaState state() {
        return state;
    }

    /** Why there is no state ("" when all is well): not Windows, PowerShell missing, ... */
    public String problem() {
        return supported() ? problem : "Music Player reads Windows' media controls: Windows only for now.";
    }

    /** The cover of a new track (PNG, empty when the track has none), once; null when it hasn't changed. */
    public byte[] takeArt() {
        byte[] a = pendingArt;
        pendingArt = null;
        return a;
    }

    /** Keeps the reader running for a few more seconds (call every tick while the player is shown). */
    public synchronized void want(boolean onlySpotify, long now) {
        wantedUntil = now + IDLE_STOP_MS;
        if (process != null && process.isAlive() && onlySpotify != spotifyOnly) stop();
        spotifyOnly = onlySpotify;
        if ((process == null || !process.isAlive()) && supported() && now >= nextStart) start(now);
    }

    /** Stops the reader once nothing has wanted it for a while. */
    public synchronized void tick(long now) {
        if (process != null && now > wantedUntil) stop();
    }

    public void togglePlay() { send("toggle"); }
    public void next() { send("next"); }
    public void previous() { send("prev"); }

    private synchronized void send(String cmd) {
        if (commands == null) return;
        try {
            commands.write(cmd + "\n");
            commands.flush();
            // show the change at once; the next line from the script confirms it
            if ("toggle".equals(cmd) && state.present()) {
                MediaState s = state;
                long now = System.currentTimeMillis();
                state = new MediaState(s.app(), s.title(), s.artist(), s.album(), !s.playing(), s.positionAt(now),
                        s.durationMs(), now, null);
            }
        } catch (IOException e) {
            RClient.LOG.debug("Music player command failed: {}", e.toString());
        }
    }

    private void start(long now) {
        nextStart = now + RETRY_MS;
        try {
            Path script = extractScript();
            List<String> cmd = new ArrayList<>(List.of("powershell.exe", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", script.toString()));
            if (spotifyOnly) cmd.add("-spotify");
            Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            process = p;
            commands = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
            problem = "";
            Thread t = new Thread(() -> read(p), "Solar music player");
            t.setDaemon(true);
            t.start();
        } catch (IOException | RuntimeException e) {
            problem = "Couldn't read the media controls: " + e.getMessage();
            RClient.LOG.warn("Music player couldn't start: {}", e.toString());
        }
    }

    private void read(Process p) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                MediaState s = MediaState.parse(line, System.currentTimeMillis());
                if (s == null) continue;
                if (s.art() != null) pendingArt = s.art();
                state = s;
            }
        } catch (IOException ignored) {
            // the script was stopped
        }
        synchronized (this) {
            if (process == p) {
                process = null;
                commands = null;
                state = MediaState.NONE;
            }
        }
    }

    private synchronized void stop() {
        Process p = process;
        process = null;
        if (commands != null) {
            try {
                commands.write("quit\n");
                commands.close();
            } catch (IOException ignored) {
                // already gone
            }
        }
        commands = null;
        if (p != null) p.destroy();
        state = MediaState.NONE;
        pendingArt = new byte[0];
    }

    private static Path extractScript() throws IOException {
        Path out = Path.of(System.getProperty("java.io.tmpdir"), "solar-client", "smtc.ps1");
        Files.createDirectories(out.getParent());
        try (InputStream in = MediaSession.class.getResourceAsStream("/assets/rclient/media/smtc.ps1")) {
            if (in == null) throw new IOException("smtc.ps1 is missing from the mod");
            Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            if (!Files.isRegularFile(out)) throw e; // another game window has it open: use that copy
        }
        return out;
    }
}
