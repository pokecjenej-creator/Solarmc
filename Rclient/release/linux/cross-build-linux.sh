#!/usr/bin/env bash
# Cross-builds the Solar Client Linux binary on Windows (Git Bash) with cargo-zigbuild, then packs a
# .deb + .tar.gz with pack-linux.py. No WSL/Docker needed, but no AppImage and no test run either
# (use build-linux.sh on Linux/WSL for those).
#   bash Rclient/release/linux/cross-build-linux.sh [output dir]   (from the repo root)
# Needs: rustup, Python. Installs zig (PyPI "ziglang") and cargo-zigbuild on first use.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
OUT="${1:-$ROOT/Rclient/dist/linux}"
CACHE="${SOLAR_CROSS_DIR:-$LOCALAPPDATA/solar-linux-cross}"
TARGET_DIR="$CACHE/target"
SYSROOT="$CACHE/sysroot"
LIBS="$SYSROOT/lib"
mkdir -p "$CACHE" "$LIBS"
# Windows' bsdtar reads .deb (ar) and .tar.zst; Git Bash's GNU tar does not
BSDTAR="$(cygpath -u "$SYSTEMROOT")/System32/tar.exe"

# toolchain
rustup target add x86_64-unknown-linux-gnu >/dev/null
[ -x "$CACHE/zig/ziglang/zig.exe" ] || python -m pip install --target "$CACHE/zig" ziglang
command -v cargo-zigbuild >/dev/null || cargo install cargo-zigbuild --locked
export PATH="$(cygpath -u "$CACHE/zig/ziglang"):$PATH"

# Linux libraries the launcher links against, from Ubuntu 22.04 (glibc 2.35 baseline)
PKGS="libegl1 libgl1 libgles2 libglvnd0 libglx0 libfontconfig1 libfreetype6 libwayland-egl1 libstdc++6 libgcc-s1"
if [ ! -f "$LIBS/.done" ]; then
  mkdir -p "$CACHE/debs/x" && cd "$CACHE/debs"
  for s in jammy jammy-updates; do
    curl -sSf -o "Packages-$s.gz" "http://archive.ubuntu.com/ubuntu/dists/$s/main/binary-amd64/Packages.gz"
    gzip -dc "Packages-$s.gz" > "Packages-$s"
  done
  for p in $PKGS; do
    f=$(for s in jammy-updates jammy; do awk -v p="$p" '$1=="Package:"{m=($2==p)} m&&$1=="Filename:"{print $2; exit}' "Packages-$s"; done | sed -n 1p)
    curl -sSf -o "$p.deb" "http://archive.ubuntu.com/ubuntu/$f"
    (cd x && rm -f data.tar* && "$BSDTAR" -xf "../$p.deb" && "$BSDTAR" -xf data.tar.* -C "$SYSROOT")
  done
  for n in EGL.so.1 GL.so.1 GLESv2.so.2 GLX.so.0 GLdispatch.so.0 fontconfig.so.1 wayland-egl.so.1; do
    cp -L "$SYSROOT/usr/lib/x86_64-linux-gnu/lib$n" "$LIBS/lib${n%.so.*}.so"
  done
  cp -L "$SYSROOT/usr/lib/x86_64-linux-gnu/libfreetype.so.6" "$LIBS/libsolarfreetype.so"
  cp -L "$SYSROOT/usr/lib/x86_64-linux-gnu/libstdc++.so.6" "$LIBS/libsolarstdcxx.so"
  # skia's prebuilt lib needs GNU libstdc++, but zig swaps -lstdc++ for its own libc++. So -lfreetype
  # is a linker script that pulls in the real libstdc++ too (no quotes: zig keeps them in the name).
  echo "INPUT($(cygpath -m "$LIBS")/libsolarfreetype.so $(cygpath -m "$LIBS")/libsolarstdcxx.so)" > "$LIBS/libfreetype.so"
  touch "$LIBS/.done"
fi

cd "$ROOT/OneLauncher-src"
CARGO_TARGET_DIR="$TARGET_DIR" \
CARGO_TARGET_X86_64_UNKNOWN_LINUX_GNU_RUSTFLAGS="-L native=$(cygpath -m "$LIBS")" \
  cargo zigbuild --target x86_64-unknown-linux-gnu.2.35 -p oneclient_app --profile rclient

# copy out of %LOCALAPPDATA% first: an MSIX-installed Python sees a virtualized AppData and can't read it
STAGED="$ROOT/OneLauncher-src/target/SolarClient-linux-x86_64"
mkdir -p "$(dirname "$STAGED")"
cp "$TARGET_DIR/x86_64-unknown-linux-gnu/rclient/SolarClient" "$STAGED"
python -I "$ROOT/Rclient/release/linux/pack-linux.py" "$STAGED" "$ROOT/OneLauncher-src" "$OUT"
