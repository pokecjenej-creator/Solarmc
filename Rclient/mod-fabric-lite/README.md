# Solar Client "lite" for Fabric 1.14 - 1.20.x

For the Fabric versions that have neither OneClient bundles nor the full Solar mod (`../mod` covers 1.21.1 - 26.3):
Solar branding (window title) and Solar capes, static and animated. One Minecraft version per build:
`gradlew dist -Pmc=1.20.1` (JDK 25) → `../dist/builds/rclient-<mc>.jar`.

- Each version: `versions/<mc>.properties` (Fabric API version for the nested resource loader, Java) and
  `src/v<mc with _>/java` for the classes that differ (so far only the dev self-test).
- No Fabric API needed in the instance: Fabric API's `fabric-resource-loader-v0` (+ `fabric-api-base`) is nested so the
  cape textures load.
- Shared plain-Java classes from `../mod` (`CapeCatalog`, `CapeService`) are copied in at build time (`sharedFiles`).
- Built and checked in game so far: **1.16.5** (textures, title screen), **1.20.1** (animated cape on the player).
- Dev check: `gradlew runClient -Pmc=<mc>` runs the self-test: cape textures load, a creative world with a test cape,
  a screenshot from behind in `run/<mc>/screenshots/`, then the game closes.
