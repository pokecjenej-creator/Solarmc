# Solar Client – Linux build

The launcher (`OneLauncher-src`, Rust + Freya) builds for Linux as-is: upstream OneClient already
ships Linux, and every Windows-only part (registry protocol handler, DWM window frame, `.lnk`
shortcuts, named-pipe IPC, the exe icon resource in `build.rs`) is behind `cfg(windows)`, with
Linux equivalents (`.desktop` protocol handler, Unix socket IPC). On Linux the data dir is
`~/.local/share/LilReaper6/Rclient` (via `directories`), Java is `java` instead of `javaw.exe`, and the
bundled mod jar is embedded with `include_bytes!`, so it needs nothing per platform.

Outputs: `Solar Client_<ver>_x86_64.AppImage` and `solar-client_<ver>_amd64.deb` (`cargo packager`,
config in `packages/oneclient_app/Cargo.toml` → `[package.metadata.packager.*]`, desktop entry
template `packages/oneclient_app/distribution/linux/`). The updater only self-updates the AppImage.

## Option A – WSL (local, what `release.ps1` uses)

One-time: WSL2 needs the Virtual Machine Platform feature (on this PC it is already enabled and
only needs a reboot). On a machine without it, run from an **admin** PowerShell, then reboot:

```powershell
wsl --install --no-distribution
```

After the reboot:

```powershell
wsl --install -d Ubuntu-22.04
```

```powershell
wsl -d Ubuntu-22.04 -- bash Rclient/release/linux/setup-linux.sh
```

Build (unsigned test build, output in `Rclient/dist/linux`):

```powershell
wsl -d Ubuntu-22.04 --cd "$PWD" -- bash Rclient/release/linux/build-linux.sh OneLauncher-src Rclient/dist/linux
```

Smoke-run (WSLg shows the window): `wsl -d Ubuntu-22.04 -- bash -lc '~/solar-build/target/rclient/SolarClient'`.

`release.ps1` builds the (signed) AppImage automatically when a WSL `Ubuntu*` distro exists, preferring
`Ubuntu-22.04` (`-NoLinux` skips it).

## Option B – GitHub Actions

`.github/workflows/solar-linux.yml` (repo root) runs only when started by hand from the Actions tab
on an `ubuntu-22.04` runner, and keeps the AppImage + .deb as a 14-day workflow artifact. It never
publishes. Needs the repo pushed to GitHub (a private repo is fine).

## Option C – cross-compile on Windows (no WSL/Docker)

`cross-build-linux.sh` builds the Linux binary with `cargo zigbuild` (zig as the Linux C compiler and
linker, glibc 2.35 baseline) and links it against libraries taken from Ubuntu 22.04's archive. Then
`pack-linux.py` makes the `.deb` + `.tar.gz`. It can't make the AppImage or test-run the app.
It installs zig and cargo-zigbuild on first use, and caches in `%LOCALAPPDATA%\solar-linux-cross`.
A full build takes about 30 min. Output goes to `Rclient/dist/linux`:

```powershell
& "C:\Program Files\Git\bin\bash.exe" Rclient/release/linux/cross-build-linux.sh
```

The binary needs glibc >= 2.35 and libstdc++ from GCC 12+ (Ubuntu 22.04+, Debian 12+, Fedora 36+),
plus EGL/GL, fontconfig and freetype from the system.
