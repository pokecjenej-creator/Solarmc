# Solar Client on every Minecraft version (1.8 – 26.3): roadmap

Owner decision (2026-11-28): Solar must exist for **every** release from 1.8 to 26.3. Polyfrost mods stay; the name
"OneConfig" must never show — only **SolarConfig** (SolarConfig is OneConfig with the Solar skin, so OneConfig itself
stays wherever Polyfrost mods need it).

## What runs where

| Versions | Loader (launcher metadata) | OneClient bundles (OneConfig + perf mods) | Solar mod project |
|---|---|---|---|
| 1.8.9 | Ornithe | yes | `Rclient/mod-1.8.9` — **done**: SolarConfig, branding, capes |
| 1.8 – 1.13.2 (except 1.8.9) | Ornithe | no | to do: extend `mod-1.8.9` to more versions |
| 1.14 – 1.20.6 | Fabric | no | to do: "lite" Fabric project (Mojang mappings) |
| 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3 | Fabric | yes | `Rclient/mod` — full Solar (cosmetics, emotes, wardrobe) |
| 1.21.2 – 1.21.9 (others) | Fabric | no | `Rclient/mod` nodes already cover 1.21.3/4/5/8 jars |

The launcher can already create Ornithe and Fabric instances for all of these; only bundle versions get OneConfig and
the curated performance mods automatically.

## Phases

1. **Done (1.0.23 + this branch of work):** Solar mod in every OneClient bundle instance; SolarConfig everywhere
   (translations, OSL L10n on 1.8.9, keybind group titles); Solar 1.8.9 with capes.
2. **Launcher: Solar for any version.** A version picker on Home ("Solar Client 1.12.2", …). Picking a version
   without an instance creates one: Ornithe below 1.14, Fabric from 1.14; installs the Solar jar whose range covers
   the version; for non-bundle versions installs performance mods from Modrinth (Sodium/Lithium/etc. where they exist
   for that version; 1.8–1.12 have few — e.g. OptiFine-free legacy options like Sodium ports are limited).
   `MOD_JARS` becomes a list of (version range → jar) instead of exact versions.
3. **Ornithe range (1.8 – 1.13.2):** turn `mod-1.8.9` into a multi-version build (Stonecutter nodes, like
   `Rclient/mod`): 1.8.9 (covers 1.8.x), 1.12.2 (1.12.x), then 1.9.4, 1.10.2, 1.11.2, 1.13.2. Each jar: branding,
   capes, SolarConfig rename (no-op without OneConfig). 1.13 moved to GLFW, so the window-title mixin differs.
4. **Fabric "lite" range (1.14 – 1.20.6):** capes via `AbstractClientPlayer.getCloakTextureLocation` (≤1.20.1) /
   `PlayerSkin` (1.20.2+), branding, Solar account features later. Nodes: 1.16.5, 1.20.1 first (most played), then
   1.17.1, 1.18.2, 1.19.4, 1.20.4, 1.20.6, 1.14.4, 1.15.2.
5. **Full features downwards:** port 3D cosmetics, emotes and wardrobe to 1.20.x, then 1.8.9 (different renderer).

## Shared code

Plain-Java classes in `Rclient/mod` (no Minecraft imports) are copied into the other projects at build time
(`sharedFiles` in `mod-1.8.9/build.gradle`): `Rconfig` (SolarConfig skin), `KeybindGroupMixin`, `CapeCatalog`.
Keep new server/catalog logic Minecraft-free so every version shares it.

## Open questions for the owner

- Which versions appear in the Home picker by default: every release (≈100 entries), or the latest patch of each
  minor (1.8.9, 1.9.4, …, 1.20.6, 1.21.x) with "show all" behind a toggle? Recommendation: latest patch per minor.
- Performance mods on old versions: accept "Solar + vanilla performance" where no Fabric/Ornithe perf mods exist?
