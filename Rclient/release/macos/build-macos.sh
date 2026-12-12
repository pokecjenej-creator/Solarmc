#!/usr/bin/env bash
# Builds the Solar Client macOS app (.app, .dmg, and the updater's .app.tar.gz + .sig) on a Mac (your own or a
# GitHub Actions macOS runner).
#   build-macos.sh <launcher source dir (OneLauncher-src)> <output dir> [target]
# target: aarch64-apple-darwin (Apple Silicon, default on an M-series Mac) or x86_64-apple-darwin (Intel).
#
# Optional, all from the environment (never from the repo):
#   APPLE_SIGNING_IDENTITY   "Developer ID Application: <name> (<team id>)" from the login keychain -> the app is signed
#   APPLE_ID + APPLE_PASSWORD (app-specific password) + APPLE_TEAM_ID, or APPLE_API_ISSUER + APPLE_API_KEY +
#   APPLE_API_KEY_PATH                                                   -> cargo-packager notarizes the signed app
#   CARGO_PACKAGER_SIGN_PRIVATE_KEY(_PASSWORD)   the updater key (as in release.ps1) -> .sig files for auto-updates
# Without them the build is unsigned: Gatekeeper blocks the first open (right-click -> Open, or
# System Settings -> Privacy & Security -> Open Anyway).
set -euo pipefail
SRC="$(cd "$1" && pwd)"
# absolute, because the build cds into $WORK (a relative dist-macos would land inside the source copy)
mkdir -p "$2"
OUT="$(cd "$2" && pwd)"
TARGET="${3:-$(uname -m | sed 's/arm64/aarch64/')-apple-darwin}"
WORK="${SOLAR_BUILD_DIR:-$HOME/solar-build}"
[ -f "$HOME/.cargo/env" ] && source "$HOME/.cargo/env"

command -v cargo-packager >/dev/null || cargo install cargo-packager --version 0.11.8 --locked
rustup target add "$TARGET" >/dev/null

# Build in a copy, so the icon and signing tweaks below never touch your checkout; keep target/ between builds.
if [ "$SRC" != "$WORK" ]; then
  mkdir -p "$WORK"
  rsync -a --delete --exclude '/target' --exclude '/packages/*/target' --exclude '.git' "$SRC/" "$WORK/"
fi
cd "$WORK"
APP="packages/oneclient_app"

# The Solar sun as the app icon (icon.icns in the repo is still OneClient's): built from the Solar PNGs.
ICONSET="$(mktemp -d)/solar.iconset"
mkdir -p "$ICONSET"
# (iconset names iconutil accepts; the source is 512 px, so there is no 512@2x)
for s in 16 32 128 256 512; do
  sips -z $s $s "$APP/icons/512x512.png" --out "$ICONSET/icon_${s}x${s}.png" >/dev/null
  d=$((s * 2))
  if [ $d -le 512 ]; then sips -z $d $d "$APP/icons/512x512.png" --out "$ICONSET/icon_${s}x${s}@2x.png" >/dev/null; fi
done
iconutil -c icns "$ICONSET" -o "$APP/icons/icon.icns"
# Info.plist names OneClient's macOS 26 icon catalog (Assets.car), which Solar doesn't ship: use the .icns instead.
/usr/libexec/PlistBuddy -c "Delete :CFBundleIconName" "$APP/distribution/Info.plist" 2>/dev/null || true

# cargo-packager signs only when signing-identity is in its config (it doesn't read APPLE_SIGNING_IDENTITY itself).
if [ -n "${APPLE_SIGNING_IDENTITY:-}" ]; then
  python3 - "$APP/Cargo.toml" <<'PY'
import os, sys
p = sys.argv[1]; s = open(p).read()
hdr = "[package.metadata.packager.macos]"
assert hdr in s, "macos packager section not found"
if "signing-identity" not in s:
    s = s.replace(hdr, f'{hdr}\nsigning-identity = "{os.environ["APPLE_SIGNING_IDENTITY"]}"', 1)
open(p, "w").write(s)
PY
  echo "Signing as: $APPLE_SIGNING_IDENTITY"
else
  echo "No APPLE_SIGNING_IDENTITY: building an unsigned app"
fi

export MACOSX_DEPLOYMENT_TARGET="${MACOSX_DEPLOYMENT_TARGET:-10.14}"
cargo build --profile rclient -p oneclient_app --target "$TARGET"
rm -rf "$WORK/out"
# Unset SOLAR_CLIENT_SECRET before packaging: cargo-packager misinterprets it as a GPG key
unset SOLAR_CLIENT_SECRET
env -u SOLAR_CLIENT_SECRET cargo packager -p oneclient_app -f app,dmg --profile rclient --target "$TARGET" --out-dir "$WORK/out"

ARCH="${TARGET%%-*}"
mkdir -p "$OUT"
shopt -s nullglob
for f in "$WORK"/out/*.dmg "$WORK"/out/*.app.tar.gz "$WORK"/out/*.sig; do
  cp "$f" "$OUT/"
done
# stable names, like the Windows/Linux uploads (SolarClient-<version>-<arch>.dmg)
VERSION="$(sed -n 's/^version = "\(.*\)"/\1/p' Cargo.toml | head -1)"
for f in "$OUT"/*.dmg; do
  case "$f" in *SolarClient-*) ;; *) mv "$f" "$OUT/SolarClient-$VERSION-$ARCH.dmg" ;; esac
done
ls -la "$OUT"
codesign -dv --verbose=2 "$WORK"/out/*.app 2>&1 | grep -E "Authority|Signature" || true
