"""Publishes the launcher builds made by the "Solar Client release" GitHub workflow as one *staged* update.

    python ci_publish.py <version> <dist dir> [--dry-run]

<dist dir> holds the workflow artifacts, one folder each (actions/download-artifact):
    solar-client-windows/            SolarClient_<v>_x64-setup.exe + .sig
    solar-client-linux/              *.AppImage + .sig, *.deb
    solar-client-macos-<target>/     *.app.tar.gz + .sig, SolarClient-<v>-<arch>.dmg

Each system's launcher updates from its own build (the updater asks for windows-x86_64, linux-x86_64,
macos-aarch64 or macos-x86_64); the release is one version with all of them, so one Admin -> Updates ->
Release sends Windows, Linux and Mac out together and the website lists it once.

Needs RELEASE_TOKEN in the environment (the same token release.ps1 reads). Notes come from Rclient/CHANGELOG.md
(the "## <version>" section, else "## Unreleased"). The update banner (news/update-<v>.png) is made with
make-banner.py. Nothing goes to players here: an admin releases the staged version from the launcher.
"""
import json
import os
import re
import subprocess
import sys
import urllib.request
from pathlib import Path

RELEASE = "https://release.solarmc.fun/"
PUBLIC = "https://api.solarmc.fun/storage/v1/object/public/rclient-updates"
HERE = Path(__file__).resolve().parent


def notes_for(changelog: str, version: str) -> str:
    """The entries of the version's section (or Unreleased) as '- line' text, at most 2000 characters."""
    def section(title: str):
        m = re.search(rf"^## {re.escape(title)}\b[^\n]*\n(.*?)(?=^## |\Z)", changelog, re.M | re.S)
        return m.group(1) if m else None

    body = section(version) or section("Unreleased") or ""
    lines = [l.strip() for l in body.splitlines() if l.strip().startswith(("- ", "* "))]
    out = "\n".join("- " + l[2:].strip() for l in lines)
    return out[:2000]


def plan(version: str, dist: Path):
    """[(local file, upload name)] and the updater platforms {key: (upload name, signature file, format)}."""
    uploads, platforms = [], {}

    def one(folder: Path, pattern: str):
        found = sorted(folder.rglob(pattern)) if folder.is_dir() else []
        return found[0] if found else None

    win = dist / "solar-client-windows"
    setup = one(win, f"*_{version}_*-setup.exe") or one(win, "*-setup.exe")
    if setup:
        name = f"SolarClient-{version}-setup.exe"
        uploads.append((setup, name))
        platforms["windows-x86_64"] = (name, Path(str(setup) + ".sig"), "nsis")

    lin = dist / "solar-client-linux"
    appimage = one(lin, "*.AppImage")
    if appimage:
        name = f"SolarClient-{version}-x86_64.AppImage"
        uploads.append((appimage, name))
        platforms["linux-x86_64"] = (name, Path(str(appimage) + ".sig"), "appimage")
    deb = one(lin, "*.deb")
    if deb:
        uploads.append((deb, f"SolarClient-{version}-amd64.deb"))

    for folder in sorted(dist.glob("solar-client-macos-*")):
        arch = "aarch64" if "aarch64" in folder.name else "x86_64"
        app = one(folder, "*.app.tar.gz")
        if app:
            name = f"SolarClient-{version}-{arch}.app.tar.gz"
            uploads.append((app, name))
            platforms[f"macos-{arch}"] = (name, Path(str(app) + ".sig"), "app")
        dmg = one(folder, "*.dmg")
        if dmg:
            uploads.append((dmg, f"SolarClient-{version}-{arch}.dmg"))
    return uploads, platforms


def post(body: dict, token: str) -> dict:
    req = urllib.request.Request(RELEASE, data=json.dumps(body).encode(), method="POST",
                                 headers={"X-Release-Token": token, "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read())


def put(url: str, path: Path, content_type: str):
    req = urllib.request.Request(url, data=path.read_bytes(), method="PUT",
                                 headers={"Content-Type": content_type, "x-upsert": "true", "cache-control": "no-cache"})
    with urllib.request.urlopen(req, timeout=600) as r:
        r.read()


def main():
    version, dist = sys.argv[1], Path(sys.argv[2])
    dry = "--dry-run" in sys.argv
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        sys.exit(f"bad version {version}")
    uploads, platforms = plan(version, dist)
    missing = [k for k, (_, sig, _) in platforms.items() if not sig.is_file()]
    if missing:
        sys.exit(f"no updater signature (.sig) for {', '.join(missing)}: set the UPDATER_KEY secrets")
    if not platforms:
        sys.exit("no builds found in " + str(dist))
    notes = notes_for((HERE.parent / "CHANGELOG.md").read_text(encoding="utf-8"), version)

    banner = dist / f"update-{version}.png"
    subprocess.run([sys.executable, str(HERE / "make-banner.py"), version, str(banner), notes], check=True)
    banner_name = f"news/update-{version}.png"
    uploads.append((banner, banner_name))

    for path, name in uploads:
        print(f"{name:42} <- {path.name} ({path.stat().st_size / 1e6:.1f} MB)")
    print("platforms:", ", ".join(sorted(platforms)))
    if dry:
        return

    token = os.environ["RELEASE_TOKEN"].strip()
    urls = post({"files": [n for _, n in uploads]}, token)["urls"]
    for path, name in uploads:
        kind = "image/png" if name.endswith(".png") else "application/octet-stream"
        put(urls[name], path, kind)
        print("uploaded", name)
    reg = {
        "version": version,
        "notes": notes,
        "banner": f"{PUBLIC}/{banner_name}",
        "platforms": {
            key: {"url": f"{PUBLIC}/{name}", "signature": sig.read_text().strip(), "format": fmt}
            for key, (name, sig, fmt) in platforms.items()
        },
    }
    res = post({"register": reg}, token)
    if not res.get("ok"):
        sys.exit(f"registering {version} failed: {res}")
    print(f"Staged Solar Client {version} for {', '.join(sorted(platforms))}.")
    print("Release it in the launcher: Admin -> Updates -> choose who gets it -> Release")


if __name__ == "__main__":
    main()
