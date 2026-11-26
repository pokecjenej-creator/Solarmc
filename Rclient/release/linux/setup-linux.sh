#!/usr/bin/env bash
# One-time setup of the Ubuntu (WSL or a real machine) that builds the Solar Client Linux packages.
#   wsl -d Ubuntu-22.04 -- bash setup-linux.sh
# Ubuntu 22.04 is preferred: the AppImage then runs on any distro with glibc >= 2.35
# (24.04 works too but raises that floor to 2.39).
set -euo pipefail

# libfuse2 was renamed libfuse2t64 in Ubuntu 24.04; appimagetool needs one of them
FUSE=libfuse2
apt-cache show libfuse2t64 >/dev/null 2>&1 && FUSE=libfuse2t64

sudo apt-get update
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
  build-essential cmake pkg-config clang curl ca-certificates git rsync file python3 ninja-build \
  libssl-dev libfontconfig1-dev libfreetype6-dev libxkbcommon-dev libxkbcommon-x11-dev \
  libwayland-dev libx11-dev libx11-xcb-dev libxcursor-dev libxrandr-dev libxi-dev \
  libgl1-mesa-dev libegl1-mesa-dev libgtk-3-dev libdbus-1-dev libasound2-dev libudev-dev \
  "$FUSE" squashfs-tools desktop-file-utils dpkg-dev

if ! command -v cargo >/dev/null 2>&1 && [ ! -x "$HOME/.cargo/bin/cargo" ]; then
  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh -s -- -y --profile minimal
fi
source "$HOME/.cargo/env"
rustup default stable
# same cargo-packager version as upstream OneClient's release workflow
cargo install cargo-packager --version 0.11.8 --locked
echo "Solar Client Linux build environment ready."
