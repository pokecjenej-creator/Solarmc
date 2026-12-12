"""Fills devmods/<version>/flat/ with production mod jars AND their nested jars (META-INF/jars, recursively), so the
dev runtime loads OneConfig and the Polyfrost mods like OneClient does. When two jars share an artifact name the newest
version wins. Dev only: devmods/ is git-ignored.

Run: python tools/flatten_devmods.py <dest flat dir> <jar or dir> [<jar or dir> ...]
"""
import io
import re
import sys
import zipfile
from pathlib import Path

VERSION = re.compile(r"[-_+](v?\d[\w.+-]*)\.jar$")


def artifact(name: str) -> str:
    m = VERSION.search(name)
    return (name[: m.start()] if m else name[:-4]).lower()


def version_key(name: str):
    m = VERSION.search(name)
    v = m.group(1) if m else ""
    return [int(p) if p.isdigit() else p for p in re.split(r"[.+-]", v.lstrip("v"))]


def walk(name: str, data: bytes, out: dict):
    out.setdefault(artifact(name), []).append((name, data))
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            for n in z.namelist():
                if n.startswith("META-INF/jars/") and n.endswith(".jar"):
                    walk(Path(n).name, z.read(n), out)
    except zipfile.BadZipFile:
        pass


def main():
    dest = Path(sys.argv[1])
    dest.mkdir(parents=True, exist_ok=True)
    found: dict = {}
    for arg in sys.argv[2:]:
        p = Path(arg)
        for jar in (sorted(p.glob("*.jar")) if p.is_dir() else [p]):
            walk(jar.name, jar.read_bytes(), found)
    for art, versions in sorted(found.items()):
        def key(v):
            try:
                return (0, version_key(v[0]))
            except TypeError:
                return (1, v[0])
        try:
            name, data = max(versions, key=key)
        except TypeError:
            name, data = versions[-1]
        (dest / name).write_bytes(data)
        print(name)


if __name__ == "__main__":
    main()
