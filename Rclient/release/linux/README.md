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

Smoke-run (WSLg shows the window): `wsl -d Ubuntu-22.04 -- "$HOME/solar-build/target/rclient/SolarClient"`.

`release.ps1` builds the (signed) AppImage automatically when a WSL `Ubuntu*` distro exists, preferring
`Ubuntu-22.04` (`-NoLinux` skips it).

## Option B – GitHub Actions

`.github/workflows/solar-linux.yml` (repo root) runs only when started by hand from the Actions tab
on an `ubuntu-22.04` runner, and keeps the AppImage + .deb as a 14-day workflow artifact. It never
publishes. Needs the repo pushed to GitHub (a private repo is fine).

## Option C – cross-compile check from Windows (no Linux needed)

Proves the Linux code compiles and links, but can't package or run it:

```powershell
python -m pip install --target $env:TEMP\zig ziglang; cargo install cargo-zigbuild --locked; rustup target add x86_64-unknown-linux-gnu
```

```powershell
$env:PATH = "$env:TEMP\zig\ziglang;$env:PATH"; cargo zigbuild --manifest-path OneLauncher-src/Cargo.toml --target x86_64-unknown-linux-gnu.2.35 -p oneclient_app --profile rclient
```
