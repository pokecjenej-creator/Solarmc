# Rclient launcher

Rclient's desktop launcher is a reskin of **OneClient / OneLauncher** by Polyfrost
(https://github.com/Polyfrost/OneLauncher), used under the **GPL-3.0** license (see `LICENSE`).
This modified version is also GPL-3.0; keep this source available when you share the app.

## What changed from OneClient

- Yellow/black "Rclient" themes, Rclient logo, icons and window title.
- Its own data folder (`%APPDATA%\LilReaper6\Rclient`), IPC pipe and `rclient://` URL scheme, so it never
  touches a real OneClient install.
- Auto-updater and Polyfrost crash reporting are turned off.
- Three launch modes, created automatically as instances (`packages/oneclient_app/src/rclient.rs`):
  - **Rclient**: Fabric 1.21.11 with OneClient's own performance bundles (Sodium, Lithium, FerriteCore,
    EntityCulling, ImmediatelyFast, ModernFix, C2ME, Iris, ...), installed and kept updated by OneClient's bundle
    system, plus the Rclient branding/HUD/capes mod (`packages/oneclient_app/rclient/rclient-1.21.11.jar`)
  - **Fabric (clean)**: latest release, no mods
  - **Vanilla (clean)**: latest release
  
  Switch between them on Home (`components/rclient_modes.rs`), then press Play.
  Other versions: Instances → New instance (Vanilla or Fabric).

## Build

```powershell
cargo build --profile rclient -p oneclient_app
```

Output: `target/rclient/oneclient_app.exe`. The `rclient` profile uses thin LTO on all cores.
Upstream's `--release` (fat LTO, 1 codegen unit) works too but is much slower.

To update the bundled mod, build it in `Rclient/mod` (Stonecutter, `gradlew :1.21.11:dist`) and copy
`Rclient/dist/builds/rclient-1.21.11.jar` into `packages/oneclient_app/rclient/`.

Also added: Playtime and Referral tabs, and an Rclient cape section in the Wardrobe (server: Supabase
function `rclient`, see `src/rclient_net.rs`).
