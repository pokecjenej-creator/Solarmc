# Solar Client for the Ornithe versions (1.8.9, 1.12.2, ...)

The Solar mod for Minecraft versions that run on Ornithe (1.8 - 1.13). Despite the folder name it builds any of them:
`gradlew dist -Pmc=1.12.2` (default 1.8.9). Each version has `versions/<mc>.properties` (Feather build) and
`src/v<mc with _>/java` for the few classes that differ. Built and checked in game so far: **1.8.9, 1.9.4, 1.10.2, 1.11.2, 1.12.2**. OneClient's 1.8.9 bundles run on **Ornithe** (Fabric Loader + Calamus gen2 intermediary +
Feather mappings + OSL), so this is a separate Gradle project from `../mod` (Stonecutter, 1.21.1 – 26.3).

- Build: `gradlew dist -Pmc=<mc>` (JDK 25) → `../dist/builds/rclient-<mc>.jar`. `release.ps1` does this and bundles the jar
  into the launcher (`MOD_JARS` in `OneLauncher-src/packages/oneclient_app/src/rclient.rs`).
- Shared code: plain-Java classes from `../mod` (SolarConfig skin, OneConfig keybind-group rename) are copied in at
  build time (`sharedFiles` in `build.gradle`); `dev.rclient.RClient.LOG` exists here too so they compile unchanged.
- What it does today: "SolarConfig" instead of "OneConfig" everywhere (OSL `L10n`, Minecraft `Locale`, keybind
  groups), the SolarConfig skin, window title and title-screen branding "Solar Client 1.8.9", and Solar capes
  (static and animated, same server lookup as 1.21+; `CapeCatalog` is shared).
- Not yet on 1.8.9: hats/wings/pets and other 3D cosmetics, emotes, wardrobe, Solar title screen, account switcher.
- Dev check: put the dev mods in `devmods/<mc>/` (see `devmods/README.txt`), then `gradlew runClient -Pmc=<mc>`: the self-test
  waits for SolarConfig, logs texts, screenshots the menu, opens a flat world with a test cape, screenshots
  the player from behind into `run/<mc>/screenshots/` and closes the game.
- `osl_version` matches the OSL in OneClient's 1.8.9 bundle (0.22.2), so dev runs what players run. The OSL modules
  the mod uses are nested in the jar, so it also works where no bundle installed OSL (e.g. 1.12.2).
