# Rclient

Yellow/black Fabric branding, HUD and cosmetics mod (the in-game part of the Rclient performance client) for Minecraft **1.21 – 1.21.11 and 26.1 – 26.3**, by LilReaper6.

## Build

### Mod (all Minecraft versions)

The mod is a multi-version build in `mod/` (Stonecutter + Mojang mappings). Needs JDK 25.

```powershell
cd mod
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot"
.\gradlew.bat distAll -Dsolarclient.solarSecret=<SOLAR_CLIENT_SECRET>
```

Writes one jar per version range to `dist/builds/` (drop it in a Fabric `mods` folder together with Fabric API):

| Jar | Minecraft |
|---|---|
| `rclient-1.21.1.jar` | 1.21 – 1.21.1 |
| `rclient-1.21.3.jar` | 1.21.2 – 1.21.3 |
| `rclient-1.21.4.jar` | 1.21.4 |
| `rclient-1.21.5.jar` | 1.21.5 |
| `rclient-1.21.8.jar` | 1.21.6 – 1.21.8 |
| `rclient-1.21.10.jar` | 1.21.9 – 1.21.10 |
| `rclient-1.21.11.jar` | 1.21.11 |
| `rclient-26.1.2.jar` | 26.1 – 26.1.2 |
| `rclient-26.2.jar` | 26.2 |
| `rclient-26.3.jar` | 26.3 |

Code is written once (in 1.21.4 form). Version differences live in `dev.rclient.compat` (Stonecutter `//? if` blocks)
and in the rename list at the bottom of `mod/build.gradle.kts`. One version: `.\gradlew.bat :26.3:dist`, test in a dev
client: `.\gradlew.bat :26.3:runClient`.

### Legacy Swing launcher

```powershell
gradle dist
```

Builds `dist/RclientLauncher.jar` and `dist/app/Rclient/Rclient.exe` (bundles `dist/builds/rclient-1.21.4.jar`, so run
`distAll` first). JDK 21, Gradle 8.12+.

## Desktop app

`dist/app/Rclient/Rclient.exe` is the Windows app (it ships its own Java, so nothing else to install).
Copy the whole `dist/app/Rclient` folder wherever you want; `dist/RclientLauncher.jar` is the same app as a plain jar.

Three launch options, each a profile in the official Minecraft Launcher (which handles Microsoft sign-in):

| Option | Version | Game folder |
|---|---|---|
| **Rclient** | Fabric 1.21.4 + Rclient + Fabric API | `.minecraft/rclient` |
| **Fabric** (clean) | any release, latest stable loader, no mods | `.minecraft/rclient-fabric-<version>` |
| **Vanilla** (clean) | any release | your normal `.minecraft` (worlds and settings stay) |

Pressing Launch writes/updates that profile, marks it as most recently used (so the official launcher preselects it)
and opens the official launcher. Press Play there.

## In game

Rclient is the branding, cosmetics and menu skin on top of the launcher's OneClient bundles (performance mods plus
VanillaHUD, EvergreenHUD, PolyCrosshair, PolySprint, ...). The mod itself adds:

- Rclient loading screen, title screen and window title.
- **RConfig**: Right Shift opens OneConfig (its own default key), reskinned as "RConfig": Rclient yellow/black theme,
  R wordmark, the name RConfig everywhere (also in Mod Menu). Done through OneConfig's public theme API at runtime
  (`dev.rclient.oneconfig.Rconfig` + `LanguageMixin`); OneConfig's jar is untouched. Does nothing if OneConfig is absent.
- Rclient capes (always on).

Earlier Rclient menus, HUD and gameplay modules are kept for reference in `backup-removed-modules/` (not built).

### Rclient capes

Capes are unlocked with playtime and equipped in the launcher Wardrobe. The mod asks the Rclient service which nearby
players have one (`dev.rclient.cosmetic.CapeManager`, every 30 s, async) and swaps it into their skin
(`PlayerSkinMixin`), so vanilla draws the cape and elytra. Textures: `mod/src/main/resources/assets/rclient/textures/capes/`.
Dev check: `.\gradlew.bat :1.21.11:runClientGameTest` with the bundle jars flattened in `mod/devmods/1.21.11/flat` (see `mod/devmods/README.txt`): test cape, Right Shift check and screenshots of RConfig.
