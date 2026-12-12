#!/usr/bin/env bash
# Builds the Solar Client Linux packages (AppImage + .deb) on Linux: WSL Ubuntu, a Linux PC or CI.
#   build-linux.sh <launcher source dir (OneLauncher-src)> <output dir> [formats]
# From Windows, release.ps1 calls it with /mnt/c/... paths. formats defaults to "appimage,deb".
# Update signatures (.sig) are made only when CARGO_PACKAGER_SIGN_PRIVATE_KEY(_PASSWORD) is set
# (release.ps1 passes them via WSLENV); a local test build without them is unsigned.
set -euo pipefail
SRC="$(realpath "$1")"
# absolute: the build below runs in another directory
mkdir -p "$2"
OUT="$(realpath "$2")"
FORMATS="${3:-appimage,deb}"
WORK="${SOLAR_BUILD_DIR:-$HOME/solar-build}"
[ -f "$HOME/.cargo/env" ] && source "$HOME/.cargo/env"

# Build on the Linux filesystem (much faster than /mnt/c); keep target/ between builds.
if [ "$SRC" != "$WORK" ]; then
  mkdir -p "$WORK"
  rsync -a --delete --exclude '/target' --exclude '/packages/*/target' --exclude '.git' "$SRC/" "$WORK/"
fi
cd "$WORK"

cargo build --profile rclient -p oneclient_app
rm -rf "$WORK/out"
# Unset SOLAR_CLIENT_SECRET before packaging: cargo-packager misinterprets it as a GPG key
unset SOLAR_CLIENT_SECRET
env -u SOLAR_CLIENT_SECRET cargo packager -p oneclient_app -f "$FORMATS" --profile rclient --out-dir "$WORK/out"

mkdir -p "$OUT"
shopt -s nullglob
cp "$WORK"/out/*.AppImage "$WORK"/out/*.deb "$WORK"/out/*.sig "$OUT/"
ls -la "$OUT"
