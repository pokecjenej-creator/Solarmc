"""Poses JSON cosmetics (assets/rclient/cosmetics/<id>.json) the way DataModels.java draws them and writes their quads
in the cosmetic-dump format that render-icons.py reads. For a few new items this replaces the client game test dump:

    python dump-json-models.py xmas_scarf xmas_beanie ...      -> ../mod/build/json-dump.json
    RCLIENT_DUMP=../mod/build/json-dump.json python render-icons.py xmas_scarf xmas_beanie ...

Same math as DataModels: each part = translate(pivot) * rotationZYX(rot + animation) through its parents; whole-model
animations (bob, sway, ...) apply first, follow is ignored (the icon looks straight ahead). Box UV as ModelPart.Cube.
"""
import json
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "mod", "src", "main", "resources", "assets", "rclient")
OUT = os.path.join(HERE, "..", "mod", "build", "json-dump.json")
T = 40.0                                         # the same moment the game test dump uses


def rot_zyx(rx, ry, rz):
    """JOML rotationZYX(z, y, x) in degrees: R = Rz * Ry * Rx."""
    x, y, z = (math.radians(a) for a in (rx, ry, rz))
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def mat(pivot_px, rot):
    m = np.eye(4)
    m[:3, :3] = rot_zyx(*rot)
    m[:3, 3] = np.array(pivot_px) / 16
    return m


def anim_pose(a, t):
    """(rx, ry, rz, dx, dy, dz) of one animation (Animator.apply, not moving)."""
    g = a["args"]
    k = a["type"]
    if k == "spin":
        deg = t * g[0]
        axis = int(g[1])
        return (deg if axis == 0 else 0, deg if axis == 1 else 0, deg if axis == 2 else 0, 0, 0, 0)
    if k == "bob":
        return (0, 0, 0, 0, g[0] * math.sin(t * g[1]), 0)
    if k == "flap":
        kk = 0.5 + 0.5 * math.sin(t * g[2] * 2 * math.pi)
        return (0, g[0] + (g[1] - g[0]) * kk, 0, 0, 0, 0)
    if k == "sway":
        return (0, 0, g[0] * math.sin(t * g[1]), 0, 0, 0)
    return (0, 0, 0, 0, 0, 0)


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def cube_quads(origin, size, inflate, sw):
    """The six faces of a box-UV cube, positions in px (part space) and uv in 0..1 of a 64x64 texture."""
    x0, y0, z0 = (o - inflate for o in origin)
    x1, y1, z1 = (o + s + inflate for o, s in zip(origin, size))
    w, h, d = size
    u, v = (sw % 2) * 32, (sw // 2) * 16
    us = [u, u + d, u + d + w, u + d + w + w, u + d + w + d, u + d + w + d + w]
    v0, v1, v2 = v, v + d, v + d + h
    faces = [
        # corners, uv rect (u from, u to, v from, v to)
        ([(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)], (us[1], us[2], v0, v1)),   # top (y down = up)
        ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (us[2], us[3], v0, v1)),   # bottom
        ([(x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1)], (us[0], us[1], v1, v2)),   # west
        ([(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)], (us[1], us[2], v1, v2)),   # north (front)
        ([(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], (us[2], us[4], v1, v2)),   # east
        ([(x1, y0, z1), (x0, y0, z1), (x0, y1, z1), (x1, y1, z1)], (us[4], us[5], v1, v2)),   # south
    ]
    out = []
    for corners, (ua, ub, va, vb) in faces:
        uvs = [(ua, va), (ub, va), (ub, vb), (ua, vb)]
        out.append([(c, (uu / 64, vv / 64)) for c, (uu, vv) in zip(corners, uvs)])
    return out


def dump_item(cid):
    with open(os.path.join(ASSETS, "cosmetics", cid + ".json"), encoding="utf-8") as f:
        d = json.load(f)
    whole = (0, 0, 0, 0, 0, 0)
    for a in d["anims"]:
        if "part" not in a and a["type"] not in ("follow", "orbit", "pulse"):
            whole = add(whole, anim_pose(a, T))
    base = mat([whole[3], whole[4], whole[5]], whole[:3])
    parts = d["parts"]
    index = {p["name"]: i for i, p in enumerate(parts)}
    cache = {}

    def chain(i):
        if i in cache:
            return cache[i]
        p = parts[i]
        parent = base if "parent" not in p else chain(index[p["parent"]])
        pose = (0, 0, 0, 0, 0, 0)
        for a in d["anims"]:
            if a.get("part") == p["name"]:
                pose = add(pose, anim_pose(a, T))
        m = parent @ mat([p["pivot"][k] + pose[3 + k] for k in range(3)], [p["rot"][k] + pose[k] for k in range(3)])
        cache[i] = m
        return m

    # orbiting auras: one copy of the model per orbit slot, like Animator.orbitOffset
    orbit = next((a["args"] for a in d["anims"] if a["type"] == "orbit" and "part" not in a), None)
    offsets = [(0.0, 0.0, 0.0)]
    if orbit:
        n = max(1, int(orbit[1]))
        offsets = [(math.cos(T * orbit[2] + c * 2 * math.pi / n) * orbit[0], orbit[3],
                    math.sin(T * orbit[2] + c * 2 * math.pi / n) * orbit[0]) for c in range(n)]
    quads = []
    for ox, oy, oz in offsets:
        for i, p in enumerate(parts):
            m = chain(i)
            for face in cube_quads(p["origin"], p["size"], p.get("inflate", 0.0), p["swatch"]):
                v = []
                for (x, y, z), (uu, vv) in face:
                    w = m @ np.array([x / 16, y / 16, z / 16, 1.0])
                    v += [float(w[0]) + ox / 16, float(w[1]) + oy / 16, float(w[2]) + oz / 16, uu, vv]
                quads.append({"tex": f"textures/cosmetics/{cid}.png", "glow": bool(p.get("glow")), "argb": -1, "group": i, "v": v})
    return {"id": cid, "slot": d["slot"], "quads": quads}


def main(ids):
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump({"t": T, "items": [dump_item(i) for i in ids]}, f)
    print("wrote", len(ids), "items to", os.path.normpath(OUT))


if __name__ == "__main__":
    main(sys.argv[1:])
