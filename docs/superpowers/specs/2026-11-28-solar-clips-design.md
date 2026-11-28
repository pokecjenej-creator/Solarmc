# Solar Clips — design (approved 2026-11-28)

## Intent
Solar Client players press a key to save the last ~30 s of gameplay as an mp4, browse their clips in game, and
upload one to get a share link. Solar is an FPS client, so recording must not cost noticeable FPS.

## Goals / non-goals / anti-goals
- Goals: instant-replay hotkey; Clips screen in the Solar menu (list, open, open folder, delete, upload + copy
  link); all 10 Fabric versions (1.21.1–26.3); measured FPS cost.
- Non-goals (v1): game audio, thumbnails, trimming/editing, a web clip page, the launcher shipping ffmpeg.
- Anti-goals: a visible FPS drop or stutter; capturing anything outside the game window; a GPL dependency in the
  client; uploads without a size and count limit.

## Approaches considered
- **(a1) In-game GPU readback + external hardware encoder — picked.** Downscale the finished frame on the GPU,
  read it back asynchronously, pipe it to an ffmpeg process that encodes with NVENC/AMF/QSV/MediaFoundation into
  2 s segments on disk. Cross-platform, records only the game, cost expected ~1–3 % FPS.
- (a2) Windows desktop duplication (ffmpeg ddagrab, zero-copy) — kept as a fallback if a1 measures > 3 %.
  Windows only and records overlays.
- (b) ReplayMod — GPL-3.0, records packets not video, needs offline rendering. Rejected.
- (c) Game Bar / ShadowPlay key — no cost, but needs per-user setup, NVIDIA-only for ShadowPlay, no feedback.
  Rejected as main path.

## Design
### Capture (render thread)
- Hook at frame end, after the GUI is drawn into the main target and before it is presented:
  1.21.1–1.21.4 `Minecraft.runTick` before `RenderTarget.blitToScreen(II)`; 1.21.5–1.21.11 `runTick` before
  `blitToScreen()`; 26.1 `renderFrame` before `blitToScreen()`; 26.2/26.3 `renderFrame` before
  `GpuSurface.blitFromTexture`.
- A frame is captured only when due (target fps 30 or 60), never more.
- 1.21.1–1.21.5: raw OpenGL (scaled `glBlitFramebuffer` into our FBO, `glReadPixels` into a ring of 3 PBOs with
  fences, map when the fence has signalled). 1.21.6+: Blaze3D/renderpearl API like vanilla's TracyFrameCapture
  (TRACY_BLIT render pass into our texture, `copyTextureToBuffer` with a completion callback, map in the callback).
- The render thread never waits on the GPU and never copies pixels: the mapped view is handed to the writer
  thread, which writes it into ffmpeg's stdin and returns it; the render thread unmaps it next frame. If the
  writer is behind, the frame is dropped (the writer repeats the last frame to keep timing).

### Encoding (ffmpeg process)
- `rawvideo rgba WxH @fps` on stdin → vflip (GL only) → h264 hardware encoder → `segment` muxer, 2 s MPEG-TS
  segments in `<gameDir>/solar-clips/.buffer`, wrapped so only ~length+4 s are kept.
- Encoder probe (once, cached in config): h264_nvenc, h264_amf, h264_qsv, h264_mf (Windows),
  h264_videotoolbox (macOS), then libopenh264 / mpeg4 (CPU). Each is test-encoded before use.
- ffmpeg lookup: `-Dsolar.ffmpeg`, `<launcherDir>/ffmpeg/`, `<gameDir>/solar/ffmpeg/`, PATH. Missing →
  Clips screen says so; the hotkey shows a toast. Licence: LGPL build, no libx264.

### Saving
- Hotkey (default F8, Controls › Misc) → background thread concatenates the newest complete segments covering the
  chosen length with `-c copy -movflags +faststart` into `<gameDir>/solar-clips/Solar <date time>.mp4`; toast.

### Settings (config/rclient-clips.json)
- enabled (default off), quality 720p30 (default) / 1080p30 / 1080p60, length 15 / 30 (default) / 60 s,
  encoder (auto).

### Clips screen (Solar menu: title screen + pause menu)
- Header: recording toggle, quality, length, status line (encoder, or "ffmpeg not found"), Open folder.
- List: name, date, length, size; per clip Open, Upload/Copy link, Delete.

### Upload + share (Supabase)
- Private bucket `clips`; table `clips (id text pk, uuid, path, size, created_at)`.
- Edge actions (signed in with X-MC-Token): `clip_upload` {name,size} → checks size ≤ 100 MB and ≤ 20 clips per
  player (oldest must be deleted first), inserts row, returns signed upload URL + share link; `clip_delete` {id}.
- Share link `GET .../functions/v1/rclient?clip=<id>` → 302 to a 1 h signed download URL.
- The client PUTs the file to the signed URL off-thread and remembers id/link in `solar-clips/uploads.json`.
- Nothing is deployed without the user's OK.

## Verification
- `gradlew distAll` builds all 10 jars.
- 1.21.11 client game test: turn clips on, play ~8 s, press save, assert an mp4 exists and ffprobe reads it;
  open the Clips screen (screenshot); measure average FPS with recording off vs 720p30 vs 1080p60.

## Left to the builder
- Exact segment count/wrap, toasts' wording, row layout, the frame-repeat policy.
