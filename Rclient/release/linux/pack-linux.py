"""Packs a cross-built Solar Client Linux binary into a .deb and a .tar.gz, on any OS (no dpkg needed).

Used for the Windows cross-build (README.md, option C). The AppImage still needs a Linux box
(build-linux.sh), because appimagetool/mksquashfs only run on Linux.

    python -I pack-linux.py <SolarClient ELF> <OneLauncher-src> <output dir>
"""
import io
import re
import sys
import tarfile
import time
from pathlib import Path

ELF, SRC, OUT = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3])
APP = SRC / "packages" / "oneclient_app"
# same lookup as release.ps1: the first top-level `version = "..."` is the workspace version
VERSION = re.search(r'(?m)^version = "([^"]+)"',
                    (SRC / "Cargo.toml").read_text(encoding="utf-8")).group(1)
NAME = "solar-client"
NOW = int(time.time())

desktop = (APP / "distribution/linux/org.polyfrost.oneclient.template").read_text(encoding="utf-8")
desktop = desktop.replace("StartupWMClass={{exec}}", "StartupWMClass=SolarClient")
desktop = desktop.replace("{{exec}}", "SolarClient").replace("{{icon}}", NAME)

# (path inside the package, bytes, mode)
files = [("usr/bin/SolarClient", ELF.read_bytes(), 0o755),
         (f"usr/share/applications/{NAME}.desktop", desktop.encode(), 0o644)]
for size in ("32x32", "64x64", "128x128", "512x512"):
    files.append((f"usr/share/icons/hicolor/{size}/apps/{NAME}.png",
                  (APP / "icons" / f"{size}.png").read_bytes(), 0o644))


def tar_gz(entries, prefix=""):
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w:gz", format=tarfile.GNU_FORMAT) as tar:
        dirs = set()
        for path, data, mode in entries:
            parts = Path(path).parts[:-1]
            for i in range(1, len(parts) + 1):
                d = "/".join(parts[:i])
                if d not in dirs:
                    dirs.add(d)
                    info = tarfile.TarInfo(prefix + d)
                    info.type, info.mode, info.mtime = tarfile.DIRTYPE, 0o755, NOW
                    tar.addfile(info)
            info = tarfile.TarInfo(prefix + path)
            info.size, info.mode, info.mtime = len(data), mode, NOW
            tar.addfile(info, io.BytesIO(data))
    return buf.getvalue()


installed_kb = sum(len(d) for _, d, _ in files) // 1024
control = f"""Package: {NAME}
Version: {VERSION}
Architecture: amd64
Maintainer: LilReaper6
Installed-Size: {installed_kb}
Depends: libc6 (>= 2.35), libstdc++6 (>= 12), libfontconfig1, libfreetype6, libegl1, libgl1, libgles2, libwayland-egl1, libxkbcommon0, libxkbcommon-x11-0, libx11-6, libxcursor1, libxrandr2, libxi6
Section: games
Priority: optional
Homepage: https://ovuqtzkvkpfdubvoejvx.supabase.co/storage/v1/object/public/rclient-updates/latest.json
Description: Solar Client Minecraft launcher
 Solar Client launcher (based on OneClient by Polyfrost, GPL-3.0).
"""


def ar_member(name, data):
    head = f"{name:<16}{NOW:<12}{0:<6}{0:<6}{'100644':<8}{len(data):<10}`\n".encode()
    return head + data + (b"\n" if len(data) % 2 else b"")


OUT.mkdir(parents=True, exist_ok=True)
deb = OUT / f"{NAME}_{VERSION}_amd64.deb"
deb.write_bytes(b"!<arch>\n"
                + ar_member("debian-binary", b"2.0\n")
                + ar_member("control.tar.gz", tar_gz([("control", control.encode(), 0o644)], "./"))
                + ar_member("data.tar.gz", tar_gz(files, "./")))
tgz = OUT / f"SolarClient-{VERSION}-linux-x86_64.tar.gz"
tgz.write_bytes(tar_gz(files, f"SolarClient-{VERSION}/"))
print(deb)
print(tgz)
