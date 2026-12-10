# ZPRÁVA
Jak dostaneš zpět účet, tak mi napiš na discord nebo email







# Solar Client

A performance-focused Minecraft client: a launcher built on [OneClient](https://github.com/Polyfrost/OneLauncher) with the OneClient performance bundles, the SolarConfig in-game menu (Right Shift), playtime-based capes, referrals, news and automatic updates. No cheats.

## Repository layout

| Folder | What it is |
| --- | --- |
| `OneLauncher-src/` | The Solar Client launcher, a fork of Polyfrost's OneLauncher/OneClient (Rust + Freya). Solar code: `packages/oneclient_app/src/rclient*.rs`, `view/app/{admin,referral,stats}.rs`, `view/app/home`, `view/app/wardrobe/rclient_capes.rs`. |
| `Rclient/mod/` | The Fabric mod bundled into the game: branding, SolarConfig reskin, Solar capes (Stonecutter multi-version build). |
| `Rclient/server/` | Supabase edge function (playtime, referrals, capes, news, announcements, admin). |
| `Rclient/release/` | Release scripts: build, sign and publish updates (Windows installer + Linux AppImage). |
| `Rclient/website/` | Download website. |
| `Rclient/cosmetics/` | Cape textures and their generator. |

Internal ids still say `rclient` (the project's earlier name) so existing installs keep working.

## Building the launcher

```powershell
cd OneLauncher-src
cargo build --profile rclient -p oneclient_app
```

## Releasing

```powershell
& .\Rclient\release\release.ps1 -Version 1.2.3 -Notes "What changed"
```

The signing key and release token live in `%USERPROFILE%\.rclient-release` and are never committed.

## License

GPL-3.0. Solar Client includes OneClient code © Polyfrost (see `OneLauncher-src/LICENSE` and `OneLauncher-src/ATTRIBUTION.md`). Solar Client © 2026 LilReaper6.
