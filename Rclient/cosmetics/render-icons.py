"""Store icons for the 3D cosmetics (hats, auras, boots), rendered from the real mod models.

1. The client game test writes the posed geometry of every model to Rclient/mod/build/cosmetic-dump.json
   (CosmeticDump.java, -Drclient.cosmeticDump):  gradlew :1.21.11:runClientGameTest
2. python render-icons.py
   -> icons/<id>.png (256x256, transparent) and a copy in the launcher (assets/rclient_cosmetics/<id>.png)

A small software renderer: orthographic 3/4 view, the models' own textures (nearest sampling), simple sun +
ambient light, glowing parts unlit with a soft bloom, 4x supersampling and a soft drop shadow.
"""
import json
import math
import os
import shutil
import sys

import numpy as np
from PIL import Image, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
MOD = os.path.join(HERE, "..", "mod")
DUMP = os.environ.get("RCLIENT_DUMP") or os.path.join(MOD, "build", "cosmetic-dump.json")   # dump-json-models.py writes another one
ASSETS = os.path.join(MOD, "src", "main", "resources", "assets", "rclient")
OUT = os.path.join(HERE, "icons")
LAUNCHER = os.path.join(HERE, "..", "..", "OneLauncher-src", "packages", "oneclient_app", "assets", "rclient_cosmetics")

SIZE = 256
SS = 4
FILL = 0.80                              # share of the icon the item may cover
VIEW = {"hat": (32, 22), "aura": (28, 14), "boots": (38, 24),     # yaw, pitch (degrees)
        "back": (212, 16), "pet": (35, 14), "face": (24, 10), "emote": (30, 12)}


def unit(v):
    v = np.asarray(v, dtype=np.float64)
    return v / np.linalg.norm(v)


LIGHT = unit((0.45, 0.85, 0.6))
_tex_cache = {}


def texture(path):
    if path not in _tex_cache:
        img = Image.open(os.path.join(ASSETS, path)).convert("RGBA")
        _tex_cache[path] = np.asarray(img, dtype=np.float32) / 255.0
    return _tex_cache[path]


def camera(slot, item_id=""):
    yaw, pitch = (math.radians(a) for a in VIEW_OVERRIDE.get(item_id, VIEW[slot]))
    cam = unit((math.sin(yaw) * math.cos(pitch), math.sin(pitch), math.cos(yaw) * math.cos(pitch)))
    right = unit(np.cross(-cam, (0, 1, 0)))
    up = np.cross(right, -cam)
    return cam, right, up


PARTICLE_MAX = 6 / 16      # aura parts smaller than this (in blocks) are particles...
PARTICLE_ZOOM = 2.3        # ...drawn this much bigger, so an icon of the whole aura still shows them


VIEW_OVERRIDE = {"aura_galaxy": (28, 38)}                       # the spiral needs a steeper look
MANNEQUIN = (0.33, 0.35, 0.42, 1.0)                              # neutral head the hats sit on


def magnify_particles(item):
    """
    Auras are a few tiny parts spread around a player; scale each small part about its own centre. Parts drawn
    touching each other (a butterfly's body and wings) are one particle.
    """
    groups = {}
    for q in item["quads"]:
        groups.setdefault(q.get("group", 0), []).append(q)
    boxes = []
    for quads in groups.values():
        verts = np.concatenate([np.array(q["v"], dtype=np.float64).reshape(4, 5) for q in quads])
        boxes.append([verts[:, :3].min(axis=0), verts[:, :3].max(axis=0), quads])
    # merge overlapping groups (with a small margin) into clusters
    merged = True
    while merged:
        merged = False
        for i in range(len(boxes)):
            for j in range(i + 1, len(boxes)):
                a, b = boxes[i], boxes[j]
                if np.all(a[0] <= b[1] + 0.02) and np.all(b[0] <= a[1] + 0.02):
                    boxes[i] = [np.minimum(a[0], b[0]), np.maximum(a[1], b[1]), a[2] + b[2]]
                    del boxes[j]
                    merged = True
                    break
            if merged:
                break
    out = []
    for lo, hi, quads in boxes:
        if (hi - lo).max() >= PARTICLE_MAX:
            out.extend(quads)
            continue
        centre = (lo + hi) / 2
        for q in quads:
            v = np.array(q["v"], dtype=np.float64).reshape(4, 5)
            v[:, :3] = centre + (v[:, :3] - centre) * PARTICLE_ZOOM
            out.append({**q, "v": v.reshape(-1).tolist()})
    return out


def cube(x0, y0, z0, x1, y1, z1):
    """Quads of a plain cube (model pixels) in the dump format, coloured MANNEQUIN."""
    p = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
    faces = [(0, 1, 2, 3), (5, 4, 7, 6), (4, 0, 3, 7), (1, 5, 6, 2), (4, 5, 1, 0), (3, 2, 6, 7)]
    quads = []
    for f in faces:
        v = []
        for k in f:
            v += [p[k][0] / 16, p[k][1] / 16, p[k][2] / 16, 0.0, 0.0]
        quads.append({"tex": None, "glow": False, "argb": -1, "v": v, "solid": True})
    return quads


def mannequin(item):
    """Hats sit on the top of a plain head, so ears, horns and headphones read as worn in a small icon.
    (Boots stay on their own: leg stubs would hide what sits on top of them, like the slippers' ears.)"""
    if item["slot"] == "hat":
        return cube(-4, -8, -4, 4, -2.5, 4)
    if item["slot"] == "face":
        return cube(-4, -8, -4, 4, 0, 4)
    if item["slot"] == "back":
        return cube(-4, 0, -4, 4, 12, 0)                             # the back of a body, wings and packs hang on it
    return []


def triangles(item):
    cam, right, up = camera(item["slot"], item["id"])
    tris = []
    quads = magnify_particles(item) if item["slot"] == "aura" else item["quads"]
    for q in quads + mannequin(item):
        v = np.array(q["v"], dtype=np.float64).reshape(4, 5)
        world = np.stack([v[:, 0], -v[:, 1], -v[:, 2]], axis=1)       # model space is y-down, front at -z
        n = np.cross(world[1] - world[0], world[2] - world[0])
        if np.linalg.norm(n) < 1e-12:
            continue
        n = unit(n)
        if np.dot(n, cam) < 0:
            n = -n
        shade = 0.58 + 0.42 * max(0.0, float(np.dot(n, LIGHT)))
        argb = q["argb"] & 0xFFFFFFFF
        tint = np.array([(argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >> 24) & 255], dtype=np.float32) / 255
        sx, sy, depth = world @ right, -(world @ up), world @ cam
        for a, b, c in ((0, 1, 2), (0, 2, 3)):
            idx = [a, b, c]
            tris.append({
                "xy": np.stack([sx[idx], sy[idx]], axis=1), "z": depth[idx], "uv": v[idx, 3:5],
                "tex": q["tex"], "glow": q["glow"], "tint": tint, "shade": shade, "color": q.get("color"),
            })
    return tris


def raster(tri, W):
    (x0, y0), (x1, y1), (x2, y2) = tri["sxy"]
    minx, maxx = max(int(math.floor(min(x0, x1, x2))), 0), min(int(math.ceil(max(x0, x1, x2))), W - 1)
    miny, maxy = max(int(math.floor(min(y0, y1, y2))), 0), min(int(math.ceil(max(y0, y1, y2))), W - 1)
    if minx > maxx or miny > maxy:
        return None
    den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
    if abs(den) < 1e-9:
        return None
    X, Y = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
    w0 = ((y1 - y2) * (X - x2) + (x2 - x1) * (Y - y2)) / den
    w1 = ((y2 - y0) * (X - x2) + (x0 - x2) * (Y - y2)) / den
    w2 = 1 - w0 - w1
    inside = (w0 >= -1e-7) & (w1 >= -1e-7) & (w2 >= -1e-7)
    if not inside.any():
        return None
    ys, xs = np.nonzero(inside)
    w = np.stack([w0[inside], w1[inside], w2[inside]], axis=1)
    z = w @ tri["z"]
    uv = w @ tri["uv"]
    if tri["tex"] is None:                                           # mannequin: plain colour
        texel = np.tile(np.array(tri.get("color") or MANNEQUIN, dtype=np.float32), (len(z), 1))
    else:
        tex = texture(tri["tex"])
        th, tw = tex.shape[:2]
        tu = np.clip((uv[:, 0] * tw).astype(int), 0, tw - 1)
        tv = np.clip((uv[:, 1] * th).astype(int), 0, th - 1)
        texel = tex[tv, tu] * tri["tint"]
    rgb = texel[:, :3] * (1.0 if tri["glow"] else tri["shade"])
    return ys + miny, xs + minx, z, rgb, texel[:, 3]


def render(item):
    tris = triangles(item)
    if not tris:
        return None
    W = SIZE * SS
    pts = np.concatenate([t["xy"] for t in tris])
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    scale = W * FILL / max(hi[0] - lo[0], hi[1] - lo[1])
    centre = (lo + hi) / 2
    for t in tris:
        t["sxy"] = (t["xy"] - centre) * scale + W / 2

    color = np.zeros((W, W, 3), dtype=np.float32)       # premultiplied
    alpha = np.zeros((W, W), dtype=np.float32)
    glow = np.zeros((W, W), dtype=np.float32)
    zbuf = np.full((W, W), -np.inf, dtype=np.float32)
    translucent = []

    for t in tris:                                       # opaque fragments, depth tested
        r = raster(t, W)
        if r is None:
            continue
        ys, xs, z, rgb, a = r
        solid = a >= 0.98
        if (~solid & (a > 0.02)).any():
            translucent.append(t)
        ys, xs, z, rgb = ys[solid], xs[solid], z[solid], rgb[solid]
        order = np.argsort(z)                             # nearest last wins within this triangle
        ys, xs, z, rgb = ys[order], xs[order], z[order], rgb[order]
        front = z > zbuf[ys, xs]
        ys, xs, z, rgb = ys[front], xs[front], z[front], rgb[front]
        zbuf[ys, xs] = z
        color[ys, xs] = rgb
        alpha[ys, xs] = 1.0
        glow[ys, xs] = 1.0 if t["glow"] else 0.0

    translucent.sort(key=lambda t: float(np.mean(t["z"])))  # far to near
    for t in translucent:
        r = raster(t, W)
        if r is None:
            continue
        ys, xs, z, rgb, a = r
        keep = (a > 0.02) & (a < 0.98) & (z > zbuf[ys, xs])
        ys, xs, rgb, a = ys[keep], xs[keep], rgb[keep], a[keep]
        color[ys, xs] = rgb * a[:, None] + color[ys, xs] * (1 - a[:, None])
        alpha[ys, xs] = a + alpha[ys, xs] * (1 - a)
        if t["glow"]:
            glow[ys, xs] = np.maximum(glow[ys, xs], a)

    def down(arr):
        return arr.reshape(SIZE, SS, SIZE, SS, *arr.shape[2:]).mean(axis=(1, 3))

    c, a, g = down(color), down(alpha), down(glow)
    straight = np.where(a[..., None] > 1e-4, c / np.maximum(a[..., None], 1e-4), 0)
    icon = Image.fromarray(np.dstack([np.clip(straight, 0, 1), a]).__mul__(255).astype(np.uint8), "RGBA")

    # soft bloom behind glowing parts
    glow_rgb = np.clip(straight * g[..., None] * 1.1, 0, 1)
    bloom = Image.fromarray((np.dstack([glow_rgb, g * a * 0.9]) * 255).astype(np.uint8), "RGBA")
    bloom = bloom.filter(ImageFilter.GaussianBlur(7))
    # drop shadow
    shadow_alpha = Image.fromarray((a * 0.38 * 255).astype(np.uint8), "L").filter(ImageFilter.GaussianBlur(5))
    shadow = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    shadow.paste(Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 255)), (0, 6), shadow_alpha)

    out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    out.alpha_composite(shadow)
    out.alpha_composite(bloom)
    out.alpha_composite(icon)
    return out


# ---------------------------------------------------------------- emote icons: a posed figure

EMOTES = os.path.join(ASSETS, "emotes")
BONES = {  # pivot, cube min, cube max (model px, y down), colour
    "head": ((0, 0, 0), (-4, -8, -4), (4, 0, 4), (0.93, 0.74, 0.56, 1.0)),
    "body": ((0, 0, 0), (-4, 0, -2), (4, 12, 2), (1.0, 0.55, 0.16, 1.0)),
    "rightArm": ((-5, 2, 0), (-3, -2, -2), (1, 10, 2), (0.93, 0.74, 0.56, 1.0)),
    "leftArm": ((5, 2, 0), (-1, -2, -2), (3, 10, 2), (0.93, 0.74, 0.56, 1.0)),
    "rightLeg": ((-1.9, 12, 0), (-2, 0, -2), (2, 12, 2), (0.25, 0.28, 0.42, 1.0)),
    "leftLeg": ((1.9, 12, 0), (-2, 0, -2), (2, 12, 2), (0.25, 0.28, 0.42, 1.0)),
}


def sample(keys, t):
    a = keys[0]
    b = keys[-1]
    for k in keys:
        if k["t"] <= t:
            a = k
        if k["t"] >= t:
            b = k
            break
    f = 0 if b["t"] == a["t"] else (t - a["t"]) / (b["t"] - a["t"])
    lerp = lambda u, v: [u[i] + (v[i] - u[i]) * f for i in range(3)]
    return lerp(a.get("rot", [0, 0, 0]), b.get("rot", [0, 0, 0])), lerp(a.get("offset", [0, 0, 0]), b.get("offset", [0, 0, 0]))


def rot_zyx(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Z @ Y @ X


def emote_item(path):
    """A dump-style item: the player figure posed at 40 % of the emote."""
    with open(path, encoding="utf-8") as f:
        e = json.load(f)
    t = e["length"] * 0.4
    quads = []
    for bone, (pivot, lo, hi, color) in BONES.items():
        rot, off = ([0, 0, 0], [0, 0, 0])
        if bone in e["tracks"]:
            rot, off = sample(e["tracks"][bone], t)
        R = rot_zyx(*(math.radians(a) for a in rot))
        base = np.array(pivot, dtype=np.float64) + np.array(off)
        for q in cube(*lo, *hi):
            v = np.array(q["v"], dtype=np.float64).reshape(4, 5)
            pts = v[:, :3] * 16
            v[:, :3] = ((R @ pts.T).T + base) / 16
            quads.append({**q, "v": v.reshape(-1).tolist(), "color": color})
    return {"id": e["id"], "slot": "emote", "quads": quads}


def duo_icon(img):
    """Emotes for two: the figure and its mirror image facing each other."""
    size = img.size[0]
    fig = img.resize((int(size * 0.78), int(size * 0.78)), Image.LANCZOS)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.alpha_composite(fig, (int(-size * 0.06), int(size * 0.14)))
    out.alpha_composite(fig.transpose(Image.FLIP_LEFT_RIGHT), (int(size * 0.28), int(size * 0.14)))
    return out


def main():
    only = set(sys.argv[1:])
    with open(DUMP, encoding="utf-8") as f:
        dump = json.load(f)
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(LAUNCHER, exist_ok=True)
    done = []
    emotes = [emote_item(os.path.join(EMOTES, f)) for f in sorted(os.listdir(EMOTES)) if f.endswith(".json")]         if os.path.isdir(EMOTES) else []
    for item in dump["items"] + emotes:
        if only and item["id"] not in only:
            continue
        img = render(item)
        if img is not None and item["id"].startswith("duo_"):
            img = duo_icon(img)
        if img is None:
            print("no geometry:", item["id"])
            continue
        path = os.path.join(OUT, item["id"] + ".png")
        img.save(path)
        shutil.copyfile(path, os.path.join(LAUNCHER, item["id"] + ".png"))
        done.append(item["id"])
    print("rendered", len(done), "icons")


if __name__ == "__main__":
    main()
