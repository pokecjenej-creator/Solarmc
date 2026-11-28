# Solar Client for Minecraft 1.8.9

The 1.8.9 Solar mod. OneClient's 1.8.9 bundles run on **Ornithe** (Fabric Loader + Calamus gen2 intermediary +
Feather mappings + OSL), so this is a separate Gradle project from `../mod` (Stonecutter, 1.21.1 – 26.3).

- Build: `gradlew dist` (JDK 25) → `../dist/builds/rclient-1.8.9.jar`. `release.ps1` does this and bundles the jar
  into the launcher (`MOD_JARS` in `OneLauncher-src/packages/oneclient_app/src/rclient.rs`).
- Shared code: plain-Java classes from `../mod` (SolarConfig skin, OneConfig keybind-group rename) are copied in at
  build time (`sharedFiles` in `build.gradle`); `dev.rclient.RClient.LOG` exists here too so they compile unchanged.
- What it does today: "SolarConfig" instead of "OneConfig" everywhere (OSL `L10n`, Minecraft `Locale`, keybind
  groups), the SolarConfig skin, window title and title-screen branding "Solar Client 1.8.9", and Solar capes
  (static and animated, same server lookup as 1.21+; `CapeCatalog` is shared).
- Not yet on 1.8.9: hats/wings/pets and other 3D cosmetics, emotes, wardrobe, Solar title screen, account switcher.
- Dev check: put the dev mods in `devmods/` (see `devmods/README.txt`), then `gradlew runClient`: the self-test
  waits for SolarConfig, logs texts, screenshots the menu, opens a flat world with a test cape, screenshots
  the player from behind into `run/screenshots/` and closes the game.
- `osl_version` matches the OSL in OneClient's 1.8.9 bundle (0.22.2), so dev runs what players run.
