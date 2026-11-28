# Solar Clips Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Instant-replay clips (hotkey saves the last N seconds as mp4), a Clips screen, and uploads with share links.

**Architecture:** A frame-end mixin hands the finished main render target to `ClipCapture` (per-version GPU
downscale + async readback), a writer thread pipes RGBA frames into an ffmpeg process that writes 2 s segments,
and `ClipSaver` concatenates segments into an mp4. `ClipsScreen` lists files; `ClipUpload` uses the `clip_upload`
edge action and a signed PUT.

**Tech Stack:** Fabric + Stonecutter (10 versions, Mojang mappings), Blaze3D/renderpearl or raw GL (LWJGL), ffmpeg
(external process), Supabase edge function (Deno) + Storage.

**Spec:** `docs/superpowers/specs/2026-11-28-solar-clips-design.md`

## Global Constraints
- No gameplay effect; recording off by default; FPS cost target ≤ 3 %.
- Render thread never blocks on GPU or the encoder; frames are dropped, not waited for.
- No GPL dependency in the jar; ffmpeg is an external process.
- 26.x string replacements apply: no own methods named `render(`, `setScreen` via a local `mc`, `drawString` on `ctx`.
- Upload limits: ≤ 100 MB per clip, ≤ 20 clips per player.
- Nothing deployed (edge function, migration, bucket) without the user's OK.

## Review Focus
- ffmpeg missing or the probed encoder failing at runtime → recording turns itself off with a message; game keeps running. (Task 2 unit test on probe parsing; Task 5 status line.)
- Window resize / fullscreen toggle while recording → capture restarts ffmpeg at the new aspect, no crash. (Task 3: size change restarts the session.)
- Hotkey pressed before 2 s of footage exists, or twice quickly → toast "nothing to save yet" / second press ignored while saving. (Task 4 unit test on segment selection.)
- Game FPS below the capture fps → writer repeats last frame so clip duration stays real-time. (Task 2 FrameClock unit test.)
- Upload with expired/invalid token or over quota → player-facing error from server, no partial state saved. (Task 6.)

---

### Task 1: Settings + paths
**Files:** Create `src/main/java/dev/rclient/clips/ClipSettings.java`, `ClipPaths.java`.
- `ClipSettings` (gson, `config/rclient-clips.json`): `boolean enabled=false; String quality="720p30"; int lengthSeconds=30; String encoder="auto"`; `static ClipSettings get()`, `save()`; `int width()/height()/fps()` derived from quality ("720p30"→1280×720@30, "1080p30", "1080p60").
- `ClipPaths`: `Path clipsDir()` = gameDir/solar-clips, `bufferDir()` = clipsDir/.buffer, `Optional<Path> ffmpeg()` (lookup order from spec).

### Task 2: Encoder process (pure Java, unit-tested)
**Files:** Create `clips/Ffmpeg.java`, `clips/EncoderSession.java`, `clips/FrameClock.java`; Test `src/test/java/dev/rclient/clips/FfmpegTest.java`, `FrameClockTest.java`.
- `Ffmpeg.parseEncoders(String ffmpegEncodersOutput) -> List<String>` filtered to the preference order; `Ffmpeg.probe(Path ffmpeg) -> Optional<String>` (test-encodes 1 frame per candidate).
- `Ffmpeg.recordArgs(Path ffmpeg, String encoder, int w, int h, int fps, boolean vflip, Path bufferDir, int wrap) -> List<String>`.
- `FrameClock(int fps)`: `boolean due(long nanos)` for the capture side; `int framesToWrite(long nanos)` for the writer side (≥1 repeats to keep real time).
- `EncoderSession`: starts ffmpeg, writer thread, `boolean offer(ByteBuffer frame, Runnable release)` (false if busy), `close()`.
- Tests: encoder parsing order; `recordArgs` contains `-segment_time 2`, the encoder, `vflip` only when asked; FrameClock at 30 fps over 1 s of 10 fps calls yields 30 frames written.

### Task 3: GPU capture + frame-end hook (per version)
**Files:** Create `clips/ClipCapture.java` (stonecutter branches: ≤1.21.5 GL, 1.21.6–26.1, 26.2, 26.3), `mixin/FrameEndMixin.java`; modify `rclient.mixins.json`.
- `ClipCapture.onFrameEnd(RenderTarget main)`: when enabled and `FrameClock.due`, downscale + async readback, hand to `EncoderSession.offer`; restart session if target size/quality changed; release mapped buffers next frame.
- Mixin targets per spec (runTick/renderFrame before blitToScreen / GpuSurface.blitFromTexture).

### Task 4: Save + hotkey + toasts
**Files:** Create `clips/ClipSaver.java`, `clips/ClipKey.java`, `clips/Clips.java` (facade: `init()`, `tick(mc)`, `status()`); Test `ClipSaverTest.java`; modify `RClient.java`, lang file.
- `ClipSaver.pickSegments(List<Path> segs sorted by mtime, int lengthSeconds) -> List<Path>` (drops the newest, still-writing one, keeps ceil(length/2)); `save() -> CompletableFuture<Path>`.
- Key `key.rclient.clip` default F8.

### Task 5: Clips screen
**Files:** Create `gui/solar/ClipsScreen.java`; modify `SolarScreens`, `Icon`, `SolarTitleScreen`, `PauseScreenButtonsMixin`.
- Header toggles (recording, quality, length), status line, Open folder; rows with Open / Upload|Copy link / Delete.

### Task 6: Upload backend + client
**Files:** Modify `Rclient/server/rclient/index.ts`; create `Rclient/server/migrations/2026-11-28-clips.sql`; create `clips/ClipUpload.java`; modify `solar/SolarApi.java`.
- Actions `clip_upload` {name,size} → {id, uploadUrl, url}; `clip_delete` {id}; GET `?clip=<id>` → 302 signed URL.
- Client PUT with the file body, saves to `uploads.json`.

### Task 7: Verify
- `gradlew.bat distAll` (all 10).
- Game test 1.21.11: enable clips, record, save, ffprobe check, Clips screen screenshot, FPS off vs 720p30 vs 1080p60 → write results to the shared notes.
