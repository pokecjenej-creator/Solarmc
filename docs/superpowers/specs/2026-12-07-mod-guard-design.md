# Mod Guard: content-based cheat mod detection in the launcher

## Why
The client can no longer be injected into, so the remaining way to cheat on Solar Client is to drop a
cheat mod (or a renamed one) into an instance's mods folder. Names are easy to change, so detection
must look at what is inside the jar, and must never flag ordinary mods (Sodium, Mouse Tweaks, the
OneClient bundle).

## What it does
- Runs on every game launch, right before the game process starts (after the launcher has put the
  instance's content in place).
- Scans every `*.jar` the game will load: the instance's mods folder (and one level of subfolders,
  for Forge 1.8.9's `mods/1.8.9/`), plus jars named by `-javaagent:` and `-Dfabric.addMods=` in the
  instance's custom JVM arguments.
- Fast path: a cache in the launcher data dir maps a file (path, size, modified time) to its SHA-1,
  and a SHA-1 to its verdict. Unchanged files are not read again; a jar already checked in another
  instance is not scanned again. The cache is dropped when the rules version changes.
- Scan: reads the jar (and jars nested inside it, `META-INF/jars`, `META-INF/jarjar`, up to 3 deep),
  collects class paths and every UTF-8 constant from each `.class` constant pool.
- Rules are data (JSON): signatures with a weight. A signature matches by class-path prefix
  (known cheat client packages), by simple class name (module classes like `KillAura`,
  `KillauraHack`, `KillAuraModule`), by an exact string constant, or by a substring (watermarks).
  Score = sum of weights of distinct matched signatures; flagged when score >= threshold.
  One generic word ("Velocity", "Reach") never reaches the threshold alone.
- Rules ship built into the launcher and are refreshed from
  `https://api.solarmc.fun/storage/v1/object/public/rclient-updates/mod-guard.json` (3 s timeout,
  the higher `version` wins, last good copy kept on disk), so new cheats are added without a release.

## On detection (user's choice: option 1, block)
The launch stops with an error naming the file and what was found. Nothing is deleted.

## Non-goals
- No anti-tamper of the launcher itself; a player can still use another launcher.
- No server-side reporting (can be added later).
- Never executes or loads anything from scanned jars: static reading only.

## Calibration
The user will provide real (including paid) cheat jars. They are read only by the scanner, never run,
and kept outside the repo. Every jar in the launcher's own bundle cache must scan clean.
