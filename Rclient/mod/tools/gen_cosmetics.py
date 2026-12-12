"""Generates the 1.0.22 JSON cosmetics: one model (assets/rclient/cosmetics/<id>.json, read by DataModels.java) and one
texture (assets/rclient/textures/cosmetics/<id>.png) for every hat, aura, boots, back, face and pet item of
Rclient/cosmetics/catalog.json. Run: python tools/gen_cosmetics.py

Model units are pixels (1/16 block), y grows downwards. Attach points (see CosmeticModels.drawData):
  head     - head pivot: head top y=-8, face front z=-4, eyes around y=-4.5
  back     - body pivot moved to the back surface: shoulders y=0, waist y=12, back z=0 (+z points away from the body)
  root     - model root: neck y=0, feet y=24
  legs     - each leg pivot: foot bottom y=12, leg is x -2..2, z -2..2
  shoulder - pets: a point beside the right shoulder, above it
A part's pivot is relative to its parent's pivot; its origin is the cube's corner relative to its own pivot.
Textures are 64x64 with 8 swatches of 32x16 (swatch i at u=(i%2)*32, v=(i//2)*16); a cube's box UV starts at its swatch,
so cubes wider than 8 px or deeper than 8 px spill into the next swatch: give big cubes a swatch whose neighbour
matches (pal() repeats colours in pairs for that).
"""
import json
import math
import os
import random
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "rclient")
CATALOG = os.path.join(HERE, "..", "..", "cosmetics", "catalog.json")


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, f):
    return (clamp(c[0] * f), clamp(c[1] * f), clamp(c[2] * f), c[3])


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(4))


# ---------------------------------------------------------------- model builder

class M:
    def __init__(self, attach):
        self.attach = attach
        self.parts = []
        self.anims = []
        self.n = 0

    def cube(self, origin, size, pivot=(0, 0, 0), rot=(0, 0, 0), sw=0, glow=False, parent=None, name=None, inflate=0.0):
        name = name or f"p{self.n}"
        self.n += 1
        p = {"name": name, "origin": [round(v, 3) for v in origin], "size": [round(v, 3) for v in size],
             "pivot": [round(v, 3) for v in pivot], "rot": [round(v, 2) for v in rot], "swatch": sw}
        if parent:
            p["parent"] = parent
        if glow:
            p["glow"] = True
        if inflate:
            p["inflate"] = inflate
        self.parts.append(p)
        return name

    def box(self, x0, y0, z0, w, h, d, **kw):
        """Cube by its corner with the pivot at the attach point (no rotation)."""
        return self.cube((x0, y0, z0), (w, h, d), **kw)

    def centered(self, cx, cy, cz, w, h, d, **kw):
        return self.cube((-w / 2, -h / 2, -d / 2), (w, h, d), pivot=(cx, cy, cz), **kw)

    def anim(self, kind, args, part=None):
        a = {"type": kind, "args": list(args)}
        if part:
            a["part"] = part
        self.anims.append(a)

    def json(self, cid, slot):
        return {"id": cid, "slot": slot, "attach": self.attach, "parts": self.parts, "anims": self.anims}


def mirror(side):
    """side +1 = the player's left (+x), -1 = the player's right (-x)."""
    return 1 if side > 0 else -1


# ---------------------------------------------------------------- textures

def tex(cid, swatches):
    """swatches: up to 8 (kind, *args). kinds: solid, noise, grad, dots, stripes, sparkle, glow, check."""
    rng = random.Random(cid)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    sw = list(swatches) + [swatches[-1]] * (8 - len(swatches))
    for i, s in enumerate(sw[:8]):
        ox, oy = (i % 2) * 32, (i // 2) * 16
        kind, *a = s
        for y in range(16):
            for x in range(32):
                if kind == "solid":
                    c = hexc(a[0])
                elif kind == "noise":
                    c = shade(hexc(a[0]), 1 + rng.uniform(-0.12, 0.12) + (0.08 if y < 2 else 0))
                elif kind == "grad":
                    c = shade(mix(hexc(a[0]), hexc(a[1]), y / 15), 1 + rng.uniform(-0.05, 0.05))
                elif kind == "dots":
                    c = hexc(a[1]) if (x % 4 == 1 and y % 4 == 1) else shade(hexc(a[0]), 1 + rng.uniform(-0.06, 0.06))
                elif kind == "stripes":
                    c = hexc(a[0]) if (y // 2) % 2 == 0 else hexc(a[1])
                elif kind == "vstripes":
                    c = hexc(a[0]) if (x // 2) % 2 == 0 else hexc(a[1])
                elif kind == "sparkle":
                    c = hexc(a[1]) if rng.random() < 0.09 else shade(hexc(a[0]), 1 + rng.uniform(-0.1, 0.1))
                elif kind == "glow":
                    c = shade(hexc(a[0]), 1 + 0.15 * math.sin(x * 0.9 + y * 0.7))
                elif kind == "check":
                    c = hexc(a[0]) if (x // 2 + y // 2) % 2 == 0 else hexc(a[1])
                elif kind == "knit":
                    # rows of little V stitches (knitted wool)
                    v = (x + (y % 2)) % 4 in (0, 1)
                    c = shade(hexc(a[0]) if v else hexc(a[1]), 1 + rng.uniform(-0.05, 0.05) - (0.1 if y % 2 else 0))
                elif kind == "flakes":
                    # small plus-shaped snowflakes on wool, every 8 px, staggered rows
                    fx, fy = (x + (4 if (y // 8) % 2 else 0)) % 8, y % 8
                    flake = (fx == 3 and 2 <= fy <= 4) or (fy == 3 and 2 <= fx <= 4)
                    c = hexc(a[1]) if flake else shade(hexc(a[0]), 1 + rng.uniform(-0.06, 0.06))
                elif kind == "clear":
                    base = hexc(a[0])
                    c = (base[0], base[1], base[2], a[1] if len(a) > 1 else 140)
                else:
                    raise ValueError(kind)
                img.putpixel((ox + x, oy + y), c)
    return img


def pal(*colors):
    """Noise swatches with every colour twice (so wide cubes that spill into the next swatch stay one colour)."""
    out = []
    for c in colors:
        out += [("noise", c), ("noise", c)]
    return out[:8]


# ---------------------------------------------------------------- back: wings

def wing_feather(m, side, base_sw, tip_sw, span=11, rows=4, glow=False, flap=24, speed=(0.05, 0.16), droop=10):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 2, 0.6), rot=(droop, s * 22, 0), sw=base_sw, name=f"w{side}")
    # arm of the wing, then feather rows hanging from it, getting shorter outwards
    m.cube((min(0, s * span), -1, 0), (span, 2, 1), parent=root, sw=base_sw, glow=glow)
    for r in range(rows):
        x = s * (1 + r * span / rows)
        length = 12 - r * (8 / rows)
        m.cube((-1 if s > 0 else -2, 0, 0), (3, length, 0.6), pivot=(x, 0.6, 0.15 * r), rot=(0, 0, s * (8 + r * 7)),
               parent=root, sw=tip_sw if r >= rows - 1 else base_sw, glow=glow)
    m.anim("flap", [0, s * -flap, speed[0], speed[1]], root)
    return root


def wing_membrane(m, side, bone_sw, skin_sw, span=12, claws=True, flap=30, speed=(0.04, 0.14)):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 1.5, 0.6), rot=(5, s * 20, s * -8), sw=bone_sw, name=f"w{side}")
    m.cube((min(0, s * span), -0.75, -0.5), (span, 1.5, 1.5), parent=root, sw=bone_sw)
    for k in range(3):
        x = s * span * (0.35 + 0.3 * k)
        m.cube((-0.5, 0, -0.25), (1, 9 - k * 1.5, 1), pivot=(x, 0.5, 0), rot=(0, 0, s * (10 + 12 * k)), parent=root, sw=bone_sw)
    m.cube((min(0, s * span), 0.5, 0), (span, 9, 0.4), parent=root, sw=skin_sw)
    if claws:
        m.cube((-0.5, -2.5, -0.5), (1, 2.5, 1), pivot=(s * span, -0.5, 0), rot=(0, 0, s * -20), parent=root, sw=bone_sw)
    m.anim("flap", [0, s * -flap, speed[0], speed[1]], root)
    return root


def wing_insect(m, side, upper_sw, lower_sw, size=(8, 9), lower=(6, 6), flap=35, speed=(0.12, 0.3), glow=False):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 0.8, 3, 0.5), rot=(0, s * 15, 0), sw=upper_sw, name=f"w{side}")
    w, h = size
    m.cube((min(0, s * w), -h + 1, 0), (w, h, 0.4), rot=(0, 0, s * -10), parent=root, sw=upper_sw, glow=glow)
    lw, lh = lower
    m.cube((min(0, s * lw), 0.5, 0.1), (lw, lh, 0.4), rot=(0, 0, s * 20), parent=root, sw=lower_sw, glow=glow)
    m.anim("flap", [0, s * -flap, speed[0], speed[1]], root)
    return root


def wing_shards(m, side, sws, count=5, length=10, glow=True, flap=18):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 2, 0.8), rot=(0, s * 18, 0), sw=sws[0], name=f"w{side}")
    for k in range(count):
        ang = -55 + k * (95 / max(1, count - 1))
        ln = length - abs(k - count / 2) * 1.2
        m.cube((min(0, s * ln), -0.75, -0.4), (ln, 1.5, 0.8), rot=(0, 0, s * -ang), parent=root, sw=sws[k % len(sws)], glow=glow)
    m.anim("flap", [0, s * -flap, 0.04, 0.12], root)
    m.anim("pulse", [0.7, 1.0, 0.15])
    return root


def wing_mech(m, side, plate_sw, gear_sw, light_sw, span=10):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 2, 0.8), rot=(0, s * 15, 0), sw=plate_sw, name=f"w{side}")
    m.cube((min(0, s * span), -1, -0.5), (span, 2, 1), parent=root, sw=plate_sw)
    for k in range(4):
        m.cube((-1.25 if s > 0 else -1.25, 0, -0.25), (2.5, 8 - k * 1.5, 0.5), pivot=(s * (1.5 + k * 2.5), 1, 0),
               rot=(0, 0, s * (5 + k * 6)), parent=root, sw=plate_sw)
    gear = m.cube((-1.5, -1.5, -0.5), (3, 3, 1), pivot=(s * 1.5, 0, -0.8), parent=root, sw=gear_sw, name=f"g{side}")
    m.anim("spin", [s * 6, 2], gear)
    m.cube((-0.5, -0.5, -0.5), (1, 1, 1), pivot=(s * span, 0, 0), parent=root, sw=light_sw, glow=True)
    m.anim("flap", [0, s * -12, 0.03, 0.08], root)
    return root


def wing_cloud(m, side, cloud_sw, bolt_sw):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 2, 0.8), rot=(0, s * 18, 0), sw=cloud_sw, name=f"w{side}")
    for (x, y, w, h) in ((1, -2, 5, 4), (4, -1, 5, 5), (7, 1, 4, 4), (2, 2, 4, 3)):
        m.cube((min(s * x, s * (x + w)), y, -1), (w, h, 2), parent=root, sw=cloud_sw)
    bolt = m.cube((min(0, s * 1), 0, -0.2), (1, 3, 0.4), pivot=(s * 6, 5, 0), rot=(0, 0, s * 25), parent=root, sw=bolt_sw, glow=True)
    m.anim("pulse", [0.3, 1.0, 0.6], bolt)
    m.anim("flap", [0, s * -15, 0.04, 0.1], root)
    return root


def wing_pixel(m, side, sws):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 1, 0.8), rot=(0, s * 20, 0), sw=sws[0], name=f"w{side}")
    steps = [(0, 0, 10, 2), (0, 2, 8, 2), (0, 4, 6, 2), (0, 6, 4, 2), (0, 8, 2, 2)]
    for k, (x, y, w, h) in enumerate(steps):
        m.cube((min(s * x, s * (x + w)), y, 0), (w, h, 1), parent=root, sw=sws[k % len(sws)])
    m.anim("flap", [0, s * -20, 0.05, 0.14], root)
    return root


def wing_leaf(m, side, leaf_sw, vein_sw, count=4):
    s = mirror(side)
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(s * 1.5, 2, 0.8), rot=(0, s * 20, 0), sw=leaf_sw, name=f"w{side}")
    for k in range(count):
        ang = -30 + k * 22
        m.cube((min(0, s * 8), -1.5, 0), (8, 3, 0.4), rot=(0, 0, s * -ang), parent=root, sw=leaf_sw)
        m.cube((min(0, s * 7), -0.25, -0.1), (7, 0.5, 0.2), rot=(0, 0, s * -ang), parent=root, sw=vein_sw)
    m.anim("flap", [0, s * -18, 0.05, 0.14], root)
    return root


def wings(kind, **kw):
    def build():
        m = M("back")
        for side in (-1, 1):
            kind(m, side, **kw)
        return m
    return build


def with_tail(build, tail_sw, glow=False):
    """Adds a little tail-feather fan under the wings (phoenix, solar)."""
    def b():
        m = build()
        for k in (-1, 0, 1):
            m.cube((-0.75, 0, 0), (1.5, 7, 0.5), pivot=(k * 1.2, 11, 0.6), rot=(10, 0, k * 15), sw=tail_sw, glow=glow)
        return m
    return b


# ---------------------------------------------------------------- back: packs

def pack_box(m, w=8, h=9, d=4, sw=0, y=1, strap_sw=None):
    m.box(-w / 2, y, 0, w, h, d, sw=sw)
    if strap_sw is not None:
        for x in (-3, 2):
            m.box(x, 0, -0.3, 1, 11, 0.3, sw=strap_sw)


def build_pack(cid):
    m = M("back")
    if cid == "pack_explorer":
        pack_box(m, 8, 9, 4, 0, 1, 4)
        m.box(-4.2, 1, -0.2, 8.4, 3, 4.4, sw=2)             # flap
        m.box(-3.5, -1.5, 1, 7, 2.5, 2.5, sw=6)              # rolled map
    elif cid == "pack_jetpack":
        for x in (-3.5, 0.5):
            m.box(x, 1, 0, 3, 9, 3, sw=0)
            m.box(x + 0.5, 0, 0.5, 2, 1, 2, sw=2)
            f = m.cube((-1, 0, -1), (2, 3, 2), pivot=(x + 1.5, 10, 1.5), sw=6, glow=True)
            m.anim("pulse", [0.5, 1.0, 0.9], f)
        m.box(-1, 3, 0, 2, 4, 2, sw=4)
    elif cid == "pack_guitar":
        m.cube((-2.5, -9, 0), (5, 9, 2.5), pivot=(0, 9, 0), rot=(0, 0, 25), sw=0)
        m.cube((-3.5, 0, 0), (7, 7, 3), pivot=(0, 9, 0), rot=(0, 0, 25), sw=2)
        m.box(-0.5, -1, -0.3, 1, 13, 0.3, sw=4)
    elif cid == "pack_chest":
        m.box(-4.5, 3, 0, 9, 7, 5, sw=0)
        m.box(-4.5, 1, 0, 9, 2.5, 5, sw=2)
        m.box(-1, 3, 5, 2, 2, 0.5, sw=6, glow=True)
    elif cid == "pack_turtle":
        for k, (w, d) in enumerate(((10, 2), (8, 2), (6, 1.5), (4, 1))):
            m.box(-w / 2, 1 + k * 0.5, k * 1.8, w, 11 - k, d, sw=0 if k % 2 == 0 else 2)
    elif cid == "pack_rocket":
        for x in (-4, 1):
            m.box(x, 1, 0.5, 3, 9, 3, sw=0)
            m.box(x + 0.5, -1, 1, 2, 2, 2, sw=2)
            m.box(x - 0.8, 7, 1.5, 0.8, 3, 1, sw=2)
            m.box(x + 3, 7, 1.5, 0.8, 3, 1, sw=2)
            fl = m.cube((-1, 0, -1), (2, 2.5, 2), pivot=(x + 1.5, 10, 2), sw=6, glow=True)
            m.anim("pulse", [0.4, 1.0, 1.1], fl)
    elif cid == "pack_quiver":
        m.cube((-1.5, 0, 0), (3, 11, 3), pivot=(-1, 0.5, 0.2), rot=(0, 0, -20), sw=0)
        for k in range(4):
            m.cube((-0.5, -3, -0.5), (1, 3, 1), pivot=(-1.3 + k * 0.7, 0.5, 1.5), rot=(0, 0, -20 + k * 6), sw=4 if k % 2 else 6)
    elif cid == "pack_sword":
        m.cube((-1, 0, 0), (2, 15, 1), pivot=(0, -2, 0.3), rot=(0, 0, 35), sw=0)
        m.cube((-2.5, -1, -0.5), (5, 1, 2), pivot=(0, -2, 0.3), rot=(0, 0, 35), sw=2)
        m.cube((-0.5, -4, 0), (1, 3, 1), pivot=(0, -2, 0.3), rot=(0, 0, 35), sw=4)
    elif cid == "pack_basket":
        m.box(-4, 2, 0, 8, 8, 4.5, sw=0)
        for x in (-3, -0.5, 2):
            m.cube((-1, -3, -1), (2, 3, 2), pivot=(x, 2.5, 2.2), rot=(0, 0, x * 5), sw=2)
    elif cid == "pack_lantern":
        pack_box(m, 7, 8, 3.5, 0, 2, 4)
        m.box(-1, -1, 1, 2, 3, 2, sw=2)
        lamp = m.box(-1.5, -4, 0.5, 3, 3, 3, sw=6, glow=True)
        m.anim("pulse", [0.7, 1.0, 0.25], lamp)
    elif cid == "pack_cactus":
        m.box(-3, 7, 0, 6, 4, 4, sw=0)
        m.box(-1.5, -1, 0.7, 3, 8, 2.6, sw=2)
        m.box(-4, 1, 1.2, 2.5, 1.5, 1.5, sw=2)
        m.box(-4, -1, 1.2, 1.5, 2, 1.5, sw=2)
        m.box(1.5, 2, 1.2, 2.5, 1.5, 1.5, sw=2)
        m.box(-0.5, -1.8, 1.5, 1, 0.8, 1, sw=6)
    elif cid == "pack_fishbowl":
        m.box(-4, 1, 0, 8, 8, 6, sw=0)
        fish = m.cube((-1, -0.75, -0.5), (2, 1.5, 1), pivot=(0, 5, 3), sw=4, name="fish")
        m.cube((-2, -0.5, -0.25), (1, 1, 0.5), parent=fish, sw=4)
        m.anim("spin", [3, 1], fish)
        m.box(-4.2, 0, -0.2, 8.4, 1.2, 6.4, sw=2)
    elif cid == "pack_radio":
        m.box(-4.5, 2, 0, 9, 6, 3.5, sw=0)
        m.box(-3.5, 3, 3.5, 3, 3, 0.3, sw=2)
        m.box(0.5, 3, 3.5, 3, 3, 0.3, sw=2)
        m.cube((-0.25, -8, -0.25), (0.5, 8, 0.5), pivot=(3, 2, 1.5), rot=(0, 0, 15), sw=4)
        dot = m.box(-0.5, 6.5, 3.5, 1, 1, 0.3, sw=6, glow=True)
        m.anim("pulse", [0.2, 1.0, 0.5], dot)
    elif cid == "pack_snail":
        for k in range(4):
            s = 9 - k * 2
            m.box(-s / 2, 5 - s / 2, k * 1.2, s, s, 1.4, sw=0 if k % 2 == 0 else 2)
    elif cid == "pack_solar":
        m.box(-3, 2, 0, 6, 7, 2.5, sw=0)
        for side in (-1, 1):
            p = m.cube((min(0, side * 7), 0, 0), (7, 6, 0.5), pivot=(side * 3, 2, 1), rot=(0, side * -15, 0), sw=2, name=f"panel{side}")
            m.anim("sway", [4, 0.06], p)
    else:
        raise KeyError(cid)
    return m


# ---------------------------------------------------------------- item tables (filled in below)

BUILD = {}
TEX = {}


def item(cid, build, swatches):
    BUILD[cid] = build
    TEX[cid] = swatches


# wings: (builder, texture)
item("wings_phoenix", with_tail(wings(wing_feather, base_sw=0, tip_sw=2, span=12, rows=5, glow=True, flap=28), 2, True),
     [("glow", "FF7A1A"), ("glow", "FF7A1A"), ("glow", "FFD23A"), ("glow", "FFD23A")])
item("wings_bat", wings(wing_membrane, bone_sw=0, skin_sw=2, span=11), pal("2A2230", "3D2F48"))
item("wings_monarch", wings(wing_insect, upper_sw=0, lower_sw=2, size=(9, 9), lower=(7, 6)),
     [("dots", "F08A1E", "111111"), ("dots", "F08A1E", "111111"), ("dots", "E06A10", "FFFFFF"), ("dots", "E06A10", "FFFFFF")])
item("wings_crystal", wings(wing_shards, sws=[0, 2, 4]), [("glow", "B57BFF"), ("glow", "B57BFF"), ("glow", "8E4FFF"), ("glow", "8E4FFF"), ("glow", "E2C6FF"), ("glow", "E2C6FF")])
item("wings_clockwork", wings(wing_mech, plate_sw=0, gear_sw=2, light_sw=4), pal("B5833A", "8A5A2A", "FFE08A"))
item("wings_feather", wings(wing_feather, base_sw=0, tip_sw=2), pal("F2F2F6", "D8D8E4"))
item("wings_dragon", wings(wing_membrane, bone_sw=0, skin_sw=2, span=14, flap=34), pal("7A1B12", "B8321F"))
item("wings_fairy", wings(wing_insect, upper_sw=0, lower_sw=2, size=(6, 8), lower=(5, 5), speed=(0.2, 0.4), glow=True),
     [("clear", "BFF6FF", 150), ("clear", "BFF6FF", 150), ("clear", "FFD6F6", 150), ("clear", "FFD6F6", 150)])
item("wings_ice", wings(wing_feather, base_sw=0, tip_sw=2, rows=4), [("noise", "9FD8FF"), ("noise", "9FD8FF"), ("sparkle", "E4F6FF", "FFFFFF"), ("sparkle", "E4F6FF", "FFFFFF")])
item("wings_ember", wings(wing_feather, base_sw=0, tip_sw=2, rows=5, glow=False), [("noise", "1E1A1A"), ("noise", "1E1A1A"), ("glow", "FF5A1A"), ("glow", "FF5A1A")])
item("wings_solar", with_tail(wings(wing_shards, sws=[0, 2], count=7, length=12), 2, True), [("glow", "FFC21A"), ("glow", "FFC21A"), ("glow", "FFF1A0"), ("glow", "FFF1A0")])
item("wings_void", wings(wing_membrane, bone_sw=0, skin_sw=2, span=12, claws=False), [("noise", "1A0F2E"), ("noise", "1A0F2E"), ("sparkle", "2E1458", "D9B8FF"), ("sparkle", "2E1458", "D9B8FF")])
item("wings_leaf", wings(wing_leaf, leaf_sw=0, vein_sw=2), pal("4EA83A", "2F6E22"))
item("wings_neon", wings(wing_shards, sws=[0, 2], count=4, length=11), [("glow", "FF3AC8"), ("glow", "FF3AC8"), ("glow", "3AF0FF"), ("glow", "3AF0FF")])
item("wings_bee", wings(wing_insect, upper_sw=0, lower_sw=0, size=(5, 6), lower=(4, 3), speed=(0.45, 0.6), flap=40),
     [("clear", "E8F4FF", 130), ("clear", "E8F4FF", 130)])
item("wings_moth", wings(wing_insect, upper_sw=0, lower_sw=2, size=(8, 8), lower=(7, 7), speed=(0.08, 0.2)),
     [("dots", "C8E6B4", "6A8A5A"), ("dots", "C8E6B4", "6A8A5A"), ("dots", "B4D49C", "3A4A2A"), ("dots", "B4D49C", "3A4A2A")])
item("wings_pixel", wings(wing_pixel, sws=[0, 2, 4]), [("solid", "FFFFFF"), ("solid", "FFFFFF"), ("solid", "7AD8FF"), ("solid", "7AD8FF"), ("solid", "3A7AFF"), ("solid", "3A7AFF")])
item("wings_storm", wings(wing_cloud, cloud_sw=0, bolt_sw=2), [("noise", "6B7280"), ("noise", "6B7280"), ("glow", "FFF36A"), ("glow", "FFF36A")])
item("wings_candy", wings(wing_insect, upper_sw=0, lower_sw=2, size=(7, 8), lower=(6, 5)),
     [("stripes", "FF9AD5", "FFFFFF"), ("stripes", "FF9AD5", "FFFFFF"), ("stripes", "9AE6FF", "FFFFFF"), ("stripes", "9AE6FF", "FFFFFF")])
item("wings_bone", wings(wing_membrane, bone_sw=0, skin_sw=2, span=11), [("noise", "ECE6D6"), ("noise", "ECE6D6"), ("clear", "000000", 0), ("clear", "000000", 0)])
item("wings_jet", wings(wing_mech, plate_sw=0, gear_sw=2, light_sw=4, span=12), pal("A9B4C2", "5E6B7A", "FF3A3A"))
item("wings_prism", wings(wing_shards, sws=[0, 2, 4, 6], count=6), [("glow", "FF6B6B"), ("glow", "FF6B6B"), ("glow", "FFE16B"), ("glow", "FFE16B"), ("glow", "6BFFB0"), ("glow", "6BFFB0"), ("glow", "6BB4FF"), ("glow", "6BB4FF")])
item("wings_petal", wings(wing_leaf, leaf_sw=0, vein_sw=2, count=5), pal("FFB7D5", "FF8FBF"))
item("wings_gold", wings(wing_feather, base_sw=0, tip_sw=2, rows=5, span=13), [("sparkle", "E8B43A", "FFF4C2"), ("sparkle", "E8B43A", "FFF4C2"), ("noise", "C98F1E"), ("noise", "C98F1E")])
item("wings_shadow", wings(wing_feather, base_sw=0, tip_sw=2, rows=4, flap=20), [("grad", "2A2A35", "121218"), ("grad", "2A2A35", "121218"), ("clear", "1A1A22", 120), ("clear", "1A1A22", 120)])

PACK_TEX = {
    "pack_explorer": pal("8A5A33", "6E4526", "4A3018", "E8D6A8"),
    "pack_jetpack": pal("A7B1BD", "5A6573", "3A3F48") + [],
    "pack_guitar": pal("1C1C20", "2C2C33", "6A4A2A"),
    "pack_chest": pal("9A6530", "6E461F", "4A3018", "FFD24A"),
    "pack_turtle": pal("4F8A3A", "6FAE52"),
    "pack_rocket": pal("E8E8EC", "D8352A", "5A5A60", "FF9A2A"),
    "pack_quiver": pal("7A4A26", "5A3418", "EFE3C0", "D8C69A"),
    "pack_sword": pal("C8D2DC", "7A5A2A", "4A3A8A"),
    "pack_basket": pal("C9A15A", "4EA83A"),
    "pack_lantern": pal("6E4A2A", "3A3A40", "4A3018", "FFC85A"),
    "pack_cactus": pal("B8643A", "4E9A3A", "4A3018", "FF7AB0"),
    "pack_fishbowl": [("clear", "BFEFFF", 110), ("clear", "BFEFFF", 110), ("noise", "4A8ACF"), ("noise", "4A8ACF"), ("noise", "FF8A2A"), ("noise", "FF8A2A")],
    "pack_radio": pal("C8623A", "3A3A40", "9AA4AE", "6AFF6A"),
    "pack_snail": pal("C98A4A", "E8C08A"),
    "pack_solar": pal("4A4F58", "1E4AA8"),
}
for _pid, _tx in PACK_TEX.items():
    item(_pid, (lambda p: lambda: build_pack(p))(_pid), _tx)
# jetpack / rocket flames are swatch 6
TEX["pack_jetpack"] = pal("A7B1BD", "5A6573", "3A3F48", "3AC8FF")


# ---------------------------------------------------------------- pets (attach shoulder, about 6 px big)

def critter(body=(5, 4, 6), head=(4, 4, 4), ears=None, tail=None, wings=None, legs=True,
            bob=(1.0, 0.12), body_sw=0, head_sw=0, ear_sw=2, eye_sw=6, tail_sw=2, wing_sw=4, glow=False):
    """A small floating animal: body, head in front (-z), optional ears, tail, wings and little feet."""
    def build():
        m = M("shoulder")
        bw, bh, bd = body
        m.box(-bw / 2, -bh / 2, -bd / 2, bw, bh, bd, sw=body_sw, glow=glow)
        hw, hh, hd = head
        hy = -bh / 2 - hh * 0.3
        h = m.cube((-hw / 2, -hh / 2, -hd / 2), (hw, hh, hd), pivot=(0, hy, -bd / 2), sw=head_sw, name="head", glow=glow)
        for ex in (-1, 1):
            m.cube((-0.5, -0.5, -0.2), (1, 1, 0.3), pivot=(ex * hw * 0.25, -hh * 0.1, -hd / 2), parent=h, sw=eye_sw)
        if ears == "pointy":
            for ex in (-1, 1):
                m.cube((-0.75, -2, -0.5), (1.5, 2, 1), pivot=(ex * hw * 0.3, -hh / 2, 0), rot=(0, 0, ex * 12), parent=h, sw=ear_sw)
        elif ears == "long":
            for ex in (-1, 1):
                m.cube((-0.6, -4.5, -0.4), (1.2, 4.5, 0.8), pivot=(ex * hw * 0.25, -hh / 2, 0.5), rot=(-10, 0, ex * 10), parent=h, sw=ear_sw)
        elif ears == "round":
            for ex in (-1, 1):
                m.cube((-0.9, -1.4, -0.4), (1.8, 1.6, 0.8), pivot=(ex * hw * 0.35, -hh / 2, 0.5), parent=h, sw=ear_sw)
        elif ears == "tufts":
            for ex in (-1, 1):
                m.cube((-0.5, -1.5, -0.4), (1, 1.5, 0.8), pivot=(ex * hw * 0.38, -hh / 2, 0), rot=(0, 0, ex * 25), parent=h, sw=ear_sw)
        if tail == "fluffy":
            t = m.cube((-1, -1, 0), (2, 2, 4), pivot=(0, -bh / 4, bd / 2), rot=(-25, 0, 0), sw=tail_sw, name="tail")
            m.anim("sway", [15, 0.15], t)
        elif tail == "thin":
            t = m.cube((-0.4, -0.4, 0), (0.8, 0.8, 4), pivot=(0, -bh / 4, bd / 2), rot=(-35, 0, 0), sw=tail_sw, name="tail")
            m.anim("sway", [20, 0.12], t)
        elif tail == "puff":
            m.cube((-1, -1, 0), (2, 2, 1.5), pivot=(0, 0, bd / 2), sw=tail_sw)
        if wings:
            for ex in (-1, 1):
                size = (4, 1, 3) if wings == "bird" else (4, 3, 0.4)
                wg = m.cube((min(0, ex * 4), -1.5 if wings != "bird" else -0.5, -1), size,
                            pivot=(ex * bw / 2, -bh / 4, 0), sw=wing_sw, name=f"wing{ex}")
                m.anim("flap", [0, ex * -40, 0.25, 0.4] if wings == "fast" else [0, ex * -30, 0.15, 0.3], wg)
        if legs:
            for lx in (-1, 1):
                for lz in (-1, 1):
                    m.box(lx * bw / 4 - 0.5, bh / 2, lz * bd / 4 - 0.5, 1, 1, 1, sw=body_sw)
        m.anim("bob", list(bob))
        m.anim("follow", [8])
        return m
    return build


def build_special_pet(cid):
    m = M("shoulder")
    if cid == "pet_robot":
        m.box(-2.5, -2, -2, 5, 5, 4, sw=0)
        h = m.cube((-2, -3.5, -2), (4, 3.5, 3.5), pivot=(0, -2, 0), sw=2, name="head")
        face = m.cube((-1.5, -1, -0.2), (3, 1.2, 0.3), pivot=(0, -1.8, -2), parent=h, sw=6, glow=True, name="face")
        m.anim("pulse", [0.5, 1.0, 0.3], face)
        m.cube((-0.25, -2, -0.25), (0.5, 2, 0.5), pivot=(0, -3.5, 0), parent=h, sw=4)
        m.cube((-0.5, -0.5, -0.5), (1, 1, 1), pivot=(0, -5.8, 0), parent=h, sw=6, glow=True)
        for ex in (-1, 1):
            arm = m.cube((-0.5, 0, -0.5), (1, 3, 1), pivot=(ex * 3, -1.5, 0), sw=4, name=f"arm{ex}")
            m.anim("sway", [ex * 12, 0.2], arm)
    elif cid == "pet_slime":
        m.box(-3, -3, -3, 6, 6, 6, sw=0)
        m.box(-1.5, -1.5, -1.5, 3, 3, 3, sw=2)
        for ex in (-1, 1):
            m.box(ex * 1.2 - 0.5, -1.5, -3.2, 1, 1, 0.3, sw=6)
        m.anim("bob", [1.5, 0.2])
        m.anim("follow", [6])
        return m
    elif cid == "pet_ghost":
        m.box(-2.5, -4, -2.5, 5, 6, 5, sw=0)
        for k in range(3):
            t = m.cube((-0.75, 0, -0.75), (1.5, 2, 1.5), pivot=(-1.6 + k * 1.6, 2, 0), sw=0, name=f"t{k}")
            m.anim("sway", [15, 0.12 + k * 0.03], t)
        for ex in (-1, 1):
            m.box(ex * 1.1 - 0.5, -2.5, -2.7, 1, 1.5, 0.3, sw=6)
        m.box(-0.5, -0.5, -2.7, 1, 1, 0.3, sw=6)
    elif cid == "pet_jelly":
        m.box(-3, -3, -3, 6, 3, 6, sw=0, glow=True)
        m.box(-2, -4, -2, 4, 1, 4, sw=0, glow=True)
        for k in range(4):
            t = m.cube((-0.3, 0, -0.3), (0.6, 4 + k % 2, 0.6), pivot=(-1.8 + k * 1.2, 0, (k % 2) - 0.5), sw=2, glow=True, name=f"t{k}")
            m.anim("sway", [18, 0.1 + k * 0.02], t)
        m.anim("pulse", [0.6, 1.0, 0.2])
    elif cid == "pet_star":
        core = m.cube((-1.5, -1.5, -1), (3, 3, 2), sw=0, glow=True, name="core")
        for k in range(5):
            m.cube((-0.75, -3, -0.6), (1.5, 2, 1.2), rot=(0, 0, k * 72), parent=core, sw=0, glow=True)
        for ex in (-1, 1):
            m.cube((-0.3, -0.4, -0.1), (0.6, 0.8, 0.2), pivot=(ex * 0.7, -0.2, -1.05), parent=core, sw=6)
        m.anim("sway", [10, 0.08], core)
    elif cid == "pet_sun":
        m.cube((-2, -2, -2), (4, 4, 4), sw=0, glow=True, name="core")
        rays = m.cube((-0.01, -0.01, -0.01), (0.02, 0.02, 0.02), sw=2, name="rays")
        for k in range(8):
            m.cube((-0.4, -4.5, -0.4), (0.8, 1.6, 0.8), rot=(0, 0, k * 45), parent=rays, sw=2, glow=True)
        m.anim("spin", [2, 2], rays)
        m.anim("pulse", [0.75, 1.0, 0.15])
    elif cid == "pet_moon":
        m.box(-1, -3, -1.5, 3, 6, 3, sw=0, glow=True)
        m.box(-2.5, -3.5, -1.5, 2, 1.5, 3, sw=0, glow=True)
        m.box(-2.5, 2, -1.5, 2, 1.5, 3, sw=0, glow=True)
        m.box(0.5, -1, -1.7, 0.8, 0.8, 0.3, sw=6)
        tail = m.cube((-0.3, -0.3, 0), (0.6, 0.6, 3), pivot=(1, 2, 1.5), rot=(-30, 0, 0), sw=0, glow=True, name="tail")
        m.anim("sway", [20, 0.15], tail)
        m.box(0.5, -4.5, -0.5, 1, 1.5, 1, sw=0, glow=True)
    elif cid == "pet_ufo":
        m.box(-4, -0.5, -4, 8, 1.5, 8, sw=0)
        m.box(-2.5, -1, -2.5, 5, 0.6, 5, sw=0)
        m.box(-1.5, -3, -1.5, 3, 2, 3, sw=2)
        for k in range(4):
            lp = m.cube((-0.4, -0.4, -0.4), (0.8, 0.8, 0.8), pivot=(math.cos(k * 1.57) * 3.3, 0.3, math.sin(k * 1.57) * 3.3),
                        sw=6, glow=True, name=f"l{k}")
            m.anim("pulse", [0.2, 1.0, 0.5 + k * 0.1], lp)
        m.anim("spin", [1.5, 1])
    elif cid == "pet_drone":
        m.box(-1.5, -1, -1.5, 3, 2, 3, sw=0)
        m.box(-0.75, -0.25, -1.8, 1.5, 1.5, 0.3, sw=6, glow=True)
        for (x, z) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            m.cube((-0.3, -0.3, -0.3), (2.6, 0.6, 0.6), pivot=(x * 1.2, -0.5, z * 1.2), rot=(0, -45 * x * z, 0), sw=4)
            r = m.cube((-1.5, -0.1, -0.25), (3, 0.2, 0.5), pivot=(x * 3, -1.1, z * 3), sw=2, name=f"r{x}{z}")
            m.anim("spin", [40, 1], r)
    elif cid == "pet_cloud":
        for (x, y, w, h, d) in ((-3, -2, 4, 3, 4), (-1, -3.5, 4, 4, 4), (1.5, -2, 3, 3, 3.5)):
            m.box(x, y, -2, w, h, d, sw=0)
        for ex in (-1, 1):
            m.box(ex * 1 - 0.3, -1.5, -2.2, 0.6, 0.6, 0.2, sw=6)
        for k in range(3):
            d = m.cube((-0.25, 0, -0.25), (0.5, 1, 0.5), pivot=(-1.5 + k * 1.5, 1.5, 0), sw=2, name=f"d{k}")
            m.anim("bob", [1.2, 0.3 + k * 0.07], d)
    elif cid == "pet_crab":
        m.box(-3, -1.5, -2, 6, 3, 4, sw=0)
        for ex in (-1, 1):
            m.box(ex * 1.2 - 0.3, -3, -1.5, 0.6, 1.5, 0.6, sw=0)
            m.box(ex * 1.2 - 0.4, -3.6, -1.6, 0.8, 0.8, 0.3, sw=6)
            claw = m.cube((-1, -1, -1), (2, 2, 2), pivot=(ex * 4, -1, -2), sw=2, name=f"claw{ex}")
            m.anim("sway", [ex * 15, 0.25], claw)
            for k in range(3):
                m.box(ex * 3 - 0.3 + ex * 0.2, 1, -1.3 + k * 1.2, 0.6, 1.5, 0.4, sw=0)
    elif cid == "pet_duck":
        m.box(-2, -1, -2.5, 4, 3, 5, sw=0)
        m.box(-1.5, -4, -2.5, 3, 3, 3, sw=0)
        m.box(-1, -2.5, -3.5, 2, 0.8, 1.2, sw=2)
        for ex in (-1, 1):
            m.box(ex * 0.8 - 0.3, -3.3, -2.6, 0.6, 0.6, 0.2, sw=6)
        m.box(-1, -1.5, 2.5, 2, 1, 1, sw=0)
    elif cid == "pet_wisp":
        f = m.cube((-1.5, -2, -1.5), (3, 4, 3), sw=0, glow=True, name="flame")
        m.cube((-1, -2, -1), (2, 2.5, 2), pivot=(0, -2, 0), parent=f, sw=2, glow=True)
        m.cube((-0.5, -1.5, -0.5), (1, 1.5, 1), pivot=(0, -4, 0), parent=f, sw=2, glow=True)
        m.anim("sway", [10, 0.2], f)
        m.anim("pulse", [0.7, 1.0, 0.4])
    elif cid == "pet_snowman":
        m.box(-2.5, -1, -2.5, 5, 5, 5, sw=0)
        m.box(-2, -4.5, -2, 4, 3.5, 4, sw=0)
        m.box(-0.4, -3.2, -3, 0.8, 0.8, 1.2, sw=2)
        for ex in (-1, 1):
            m.box(ex * 0.9 - 0.3, -3.8, -2.2, 0.6, 0.6, 0.2, sw=6)
            m.cube((0, -0.2, -0.2), (3, 0.4, 0.4), pivot=(ex * 2.5, 0.5, 0), rot=(0, 0 if ex > 0 else 180, -30), sw=4)
        m.box(-2.2, -5.5, -2.2, 4.4, 1, 4.4, sw=4)
    else:
        raise KeyError(cid)
    m.anim("bob", [1.0, 0.12])
    m.anim("follow", [8])
    return m


PET = {
    "pet_fox": (critter(ears="pointy", tail="fluffy", head=(4, 3.5, 4)), pal("E8782A", "FFFFFF", "3A2A2A", "1A1A1A")),
    "pet_cat": (critter(ears="pointy", tail="thin"), pal("8A8F99", "6A6F78", "D8D8DC", "2A3A1A")),
    "pet_owl": (critter(body=(5, 6, 4), head=(5, 4, 4), ears="tufts", legs=False, wings="bird"), pal("8A6A4A", "5A4430", "C8A878", "FFD23A")),
    "pet_dragon": (critter(body=(4, 4, 6), head=(3.5, 3, 4), ears="pointy", tail="thin", wings="slow"), pal("3AA858", "2A7A40", "FFE08A", "FFD23A")),
    "pet_penguin": (critter(body=(4, 5, 4), head=(3.5, 3, 3.5), wings="bird"), pal("1E2230", "F2F2F2", "FF9A2A", "111111")),
    "pet_bee": (critter(body=(4, 3.5, 5), head=(3, 3, 3), legs=False, wings="fast"),
                [("stripes", "FFC81A", "1A1A1A"), ("stripes", "FFC81A", "1A1A1A"), ("noise", "1A1A1A"), ("noise", "1A1A1A"),
                 ("clear", "E8F4FF", 140), ("clear", "E8F4FF", 140), ("noise", "111111"), ("noise", "111111")]),
    "pet_axolotl": (critter(body=(4, 3, 6), head=(5, 3, 3.5), ears="tufts", tail="thin"), pal("FFA6C8", "FF5E9A", "FF7AAE", "2A1A2A")),
    "pet_frog": (critter(body=(5, 3, 5), head=(5, 2.5, 3.5), ears="round"), pal("5EC23A", "3E8A26", "F2F2F2", "1A1A1A")),
    "pet_bunny": (critter(ears="long", tail="puff"), pal("F4F4F4", "FFB7C8", "FFFFFF", "D83A5A")),
    "pet_turtle": (critter(body=(6, 3, 6), head=(3, 2.5, 3)), pal("5E9A3A", "8AC86A", "3A6A2A", "1A1A1A")),
    "pet_bat": (critter(body=(3, 3, 3), head=(3, 3, 3), ears="pointy", legs=False, wings="fast"), pal("3A2E44", "2A2232", "4A3A58", "FF4A4A")),
}
PET_TEX = {
    "pet_robot": pal("9AA4B0", "C8D0DA", "5A6470", "3AF0FF"),
    "pet_slime": [("clear", "7AD85A", 200), ("clear", "7AD85A", 200)] + pal("3E8A26", "1A1A1A", "1A3A1A"),
    "pet_ghost": [("clear", "F2F4FF", 210), ("clear", "F2F4FF", 210)] + pal("1A1A2A", "1A1A2A", "1A1A2A"),
    "pet_jelly": [("glow", "C88AFF"), ("glow", "C88AFF"), ("glow", "FF9AE6"), ("glow", "FF9AE6")],
    "pet_star": [("glow", "FFE04A"), ("glow", "FFE04A")] + pal("FFE04A", "FFE04A", "5A3A10"),
    "pet_sun": [("glow", "FFC21A"), ("glow", "FFC21A"), ("glow", "FFF1A0"), ("glow", "FFF1A0")],
    "pet_moon": [("glow", "E8E4C8"), ("glow", "E8E4C8")] + pal("E8E4C8", "E8E4C8", "3A3A50"),
    "pet_ufo": pal("A8B0BC", "8AF0FF", "6A7480", "7AFF6A"),
    "pet_drone": pal("3A3F48", "9AA4AE", "6A7480", "FF3A3A"),
    "pet_cloud": pal("E8ECF2", "6AB4FF", "6AB4FF", "3A4A5A"),
    "pet_duck": pal("FFD83A", "FF8A1A", "FFD83A", "1A1A1A"),
    "pet_crab": pal("D8452A", "E8603A", "D8452A", "1A1A1A"),
    "pet_wisp": [("glow", "3AB4FF"), ("glow", "3AB4FF"), ("glow", "B4F0FF"), ("glow", "B4F0FF")],
    "pet_snowman": pal("F4F8FF", "FF8A2A", "6A4A2A", "1A1A1A"),
}
for _id in PET_TEX:
    PET[_id] = ((lambda p: lambda: build_special_pet(p))(_id), PET_TEX[_id])
for _id, (_b, _t) in PET.items():
    item(_id, _b, _t)


# ---------------------------------------------------------------- face (attach head: front z=-4, eyes y=-4.5)

def glasses(lens=(3, 2), lens_sw=2, frame_sw=0, y=-5, shape="rect"):
    def build():
        m = M("head")
        lw, lh = lens
        for ex in (-1, 1):
            cx = ex * 2
            if shape == "heart":
                m.box(cx - 1.5, y, -4.6, 1.4, 1.4, 0.5, sw=lens_sw)
                m.box(cx + 0.1, y, -4.6, 1.4, 1.4, 0.5, sw=lens_sw)
                m.box(cx - 1, y + 1.4, -4.6, 2, 1, 0.5, sw=lens_sw)
            elif shape == "star":
                m.box(cx - 1.5, y + 0.5, -4.6, 3, 1, 0.5, sw=lens_sw)
                m.box(cx - 0.5, y - 0.5, -4.6, 1, 3, 0.5, sw=lens_sw)
            else:
                m.box(cx - lw / 2, y, -4.6, lw, lh, 0.5, sw=4 if (shape == "anaglyph" and ex > 0) else lens_sw)
        m.box(-1, y + 0.2, -4.65, 2, 0.6, 0.5, sw=frame_sw)
        for ex in (-1, 1):
            m.box(ex * 4.1 - 0.25, y + 0.2, -4.4, 0.5, 0.6, 4, sw=frame_sw)
        return m
    return build


def build_face(cid):
    if cid in FACE_GLASSES:
        return FACE_GLASSES[cid]()
    m = M("head")
    if cid == "face_visor":
        v = m.box(-4.3, -5.5, -4.7, 8.6, 2, 0.6, sw=0, glow=True)
        m.anim("pulse", [0.7, 1.0, 0.25], v)
        for ex in (-1, 1):
            m.box(ex * 4.3 - 0.25, -5.2, -4.4, 0.5, 1.4, 4.5, sw=2)
    elif cid == "face_bandana":
        m.box(-4.3, -3.2, -4.5, 8.6, 3.4, 0.5, sw=0)
        m.box(-4.3, -3.2, -4.3, 0.4, 3.4, 8.6, sw=0)
        m.box(3.9, -3.2, -4.3, 0.4, 3.4, 8.6, sw=0)
        knot = m.cube((-1, 0, 0), (2, 3, 0.5), pivot=(0, -3, 4.4), rot=(10, 0, 0), sw=0, name="knot")
        m.anim("sway", [8, 0.1], knot)
    elif cid == "face_monocle":
        m.box(0.5, -5.6, -4.6, 3, 3, 0.3, sw=2)
        m.box(0.8, -5.3, -4.62, 2.4, 2.4, 0.3, sw=4)
        m.box(3.2, -2.8, -4.5, 0.3, 4, 0.3, sw=2)
    elif cid == "face_fox_mask":
        m.box(-4.2, -7, -4.6, 8.4, 6, 0.6, sw=0)
        m.box(-1, -3, -5.6, 2, 2, 1, sw=0)
        for ex in (-1, 1):
            m.box(ex * 2 - 1, -5.5, -4.65, 2, 0.8, 0.2, sw=4)
            m.cube((-1, -2.5, -0.3), (2, 2.5, 0.6), pivot=(ex * 3, -7, -4.3), rot=(0, 0, ex * 15), sw=0)
    elif cid == "face_eyepatch":
        m.box(0.6, -5.4, -4.6, 2.8, 2.4, 0.4, sw=0)
        m.cube((-0.2, -0.2, 0), (9.2, 0.4, 0.3), pivot=(-4.4, -6.5, -4.5), rot=(0, 0, 12), sw=0)
    elif cid == "face_mustache":
        for ex in (-1, 1):
            m.cube((0, -0.5, -0.3), (2.6, 1, 0.6), pivot=(ex * 0.3, -2.6, -4.3), rot=(0, 0 if ex > 0 else 180, -12), sw=0)
            m.cube((-0.4, -1.2, -0.3), (0.8, 1.2, 0.6), pivot=(ex * 2.9, -2.9, -4.3), sw=0)
    elif cid == "face_ninja_mask":
        m.box(-4.3, -4, -4.5, 8.6, 4.3, 8.9, sw=0)
        m.box(-4.3, -8.3, -4.5, 8.6, 2.5, 8.9, sw=0)
        tail = m.cube((-0.5, 0, 0), (1, 4, 0.4), pivot=(0, -7, 4.4), rot=(25, 0, 0), sw=2, name="tail")
        m.anim("sway", [12, 0.12], tail)
    elif cid == "face_clown_nose":
        m.box(-1.2, -4, -5.8, 2.4, 2.2, 1.8, sw=0)
    elif cid == "face_gas_mask":
        m.box(-3.5, -4.5, -4.8, 7, 4.5, 0.9, sw=0)
        for ex in (-1, 1):
            m.box(ex * 1.8 - 1, -6, -4.85, 2, 2, 0.4, sw=4)
        m.box(-1.5, -2.5, -6.3, 3, 3, 1.6, sw=2)
        for ex in (-1, 1):
            m.cube((-1, -1, -1), (2, 2, 2), pivot=(ex * 3.3, -1.5, -5), rot=(0, ex * 30, 0), sw=2)
    elif cid == "face_vr":
        m.box(-4.3, -6.5, -6, 8.6, 3.5, 2, sw=0)
        lens = m.box(-3.8, -6, -6.1, 7.6, 2.5, 0.2, sw=4, glow=True)
        m.anim("pulse", [0.4, 1.0, 0.2], lens)
        m.box(-4.4, -5.5, -4, 8.8, 1, 8.4, sw=2)
    elif cid == "face_scarf":
        m.box(-4.4, -1.5, -4.4, 8.8, 2, 8.8, sw=0)
        end = m.cube((-1, 0, -0.3), (2.5, 6, 0.6), pivot=(1.5, 0, -4.4), rot=(-5, 0, -8), sw=0, name="end")
        m.anim("sway", [6, 0.1], end)
    elif cid == "face_skull_mask":
        m.box(-4.2, -7, -4.6, 8.4, 7, 0.6, sw=0)
        for ex in (-1, 1):
            m.box(ex * 2 - 1, -5.5, -4.65, 2, 2, 0.2, sw=4)
        m.box(-0.5, -3.3, -4.65, 1, 1, 0.2, sw=4)
        for k in range(4):
            m.box(-2 + k * 1.1, -1.5, -4.65, 0.6, 1, 0.2, sw=4)
    elif cid == "face_snorkel":
        m.box(-3.8, -6.5, -4.7, 7.6, 3.5, 0.7, sw=2)
        m.box(-3.4, -6.1, -4.75, 6.8, 2.7, 0.3, sw=4)
        m.box(-4.4, -5.6, -4.3, 8.8, 1, 8.6, sw=0)
        m.box(4.3, -10, -1, 1, 8, 1, sw=6)
        m.box(3.2, -3, -1.3, 2, 1, 1.5, sw=6)
    elif cid == "face_blush":
        for ex in (-1, 1):
            m.box(ex * 2.6 - 1, -3.5, -4.55, 2, 1, 0.3, sw=0)
    else:
        raise KeyError(cid)
    return m


FACE_GLASSES = {
    "face_shades": glasses(),
    "face_goggles": glasses(lens=(3, 2.5), y=-5.5),
    "face_heart_glasses": glasses(shape="heart"),
    "face_star_glasses": glasses(shape="star"),
    "face_anaglyph": glasses(shape="anaglyph"),
    "face_pixel_shades": glasses(lens=(3.5, 1.5), y=-4.8),
}
FACE_TEX = {
    "face_shades": pal("1A1A1A", "111118"),
    "face_visor": [("glow", "3AF0FF"), ("glow", "3AF0FF"), ("noise", "2A2F38"), ("noise", "2A2F38")],
    "face_bandana": [("dots", "D8352A", "FFFFFF"), ("dots", "D8352A", "FFFFFF")],
    "face_monocle": pal("1A1A1A", "E8B43A", "BFEFFF"),
    "face_goggles": pal("8A5A2A", "C89A3A", "6AB4D8"),
    "face_fox_mask": pal("F4F4F4", "F4F4F4", "D8352A"),
    "face_heart_glasses": pal("FF4A8A", "FF7AB0"),
    "face_star_glasses": pal("E8B43A", "FFD23A"),
    "face_eyepatch": pal("111111"),
    "face_mustache": pal("4A2E1A"),
    "face_ninja_mask": pal("1A1A22", "D8352A"),
    "face_clown_nose": pal("E8241A"),
    "face_gas_mask": pal("4A5A3A", "2A2F2A", "8AB4C8"),
    "face_anaglyph": pal("F4F4F4", "E8241A", "2A6AFF"),
    "face_vr": pal("2A2A30", "1A1A1A", "8A3AFF"),
    "face_scarf": [("stripes", "D8352A", "F4F4F4"), ("stripes", "D8352A", "F4F4F4")],
    "face_skull_mask": pal("ECE6D6", "ECE6D6", "1A1A1A"),
    "face_pixel_shades": [("check", "111111", "2A2A2A"), ("check", "111111", "2A2A2A")],
    "face_snorkel": pal("1A1A1A", "3AC8FF", "BFEFFF", "FFD23A"),
    "face_blush": pal("FF8AB0"),
}
for _id, _t in FACE_TEX.items():
    item(_id, (lambda p: lambda: build_face(p))(_id), _t)


# ---------------------------------------------------------------- hats (attach head: top y=-8, head is x/z -4..4)

def brim_hat(brim=(10, 0.8, 10), crown=(8, 4, 8), brim_sw=0, crown_sw=0, band_sw=None, tilt=0, extras=None):
    def build():
        m = M("head")
        bw, bh, bd = brim
        root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -8, 0), rot=(tilt, 0, 0), sw=brim_sw, name="hat")
        m.cube((-bw / 2, -bh, -bd / 2), (bw, bh, bd), parent=root, sw=brim_sw)
        cw, ch, cd = crown
        m.cube((-cw / 2, -bh - ch, -cd / 2), (cw, ch, cd), parent=root, sw=crown_sw)
        if band_sw is not None:
            m.cube((-cw / 2, -bh - 1.2, -cd / 2), (cw, 1.2, cd), parent=root, sw=band_sw, inflate=0.05)
        for e in extras or []:
            e(m, root, bh + ch)
        return m
    return build


def cone_hat(levels=5, base=8.6, height=10, sw=0, tip_sw=2, brim=None, droop=0, bobble=False, glow_tip=False):
    def build():
        m = M("head")
        root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -7.5, 0), sw=sw, name="hat")
        if brim:
            m.cube((-brim / 2, -0.8, -brim / 2), (brim, 0.8, brim), parent=root, sw=sw)
        y = 0.0
        parent = root
        step = height / levels
        for k in range(levels):
            w = base * (1 - k / levels) + 0.6
            name = m.cube((-w / 2, -step, -w / 2), (w, step, w), pivot=(0, -y if k == 0 else -step, 0),
                          rot=(droop if k >= levels // 2 else 0, 0, 0), parent=parent, sw=tip_sw if k == levels - 1 else sw)
            parent = name
            y = step
        if bobble:
            m.cube((-1, -2, -1), (2, 2, 2), pivot=(0, -step, 0), parent=parent, sw=tip_sw, glow=glow_tip)
        return m
    return build


def ears(shape, sw=0, inner_sw=2, perk=True):
    def build():
        m = M("head")
        for ex in (-1, 1):
            if shape == "wolf":
                e = m.cube((-1.25, -3, -0.75), (2.5, 3, 1.5), pivot=(ex * 2.5, -8, 0), rot=(0, 0, ex * 10), sw=sw, name=f"e{ex}")
                m.cube((-0.75, -2, -0.2), (1.5, 2, 0.3), pivot=(0, -0.2, -0.75), parent=e, sw=inner_sw)
            elif shape == "antler":
                a = m.cube((-0.5, -5, -0.5), (1, 5, 1), pivot=(ex * 2.5, -8, 0), rot=(0, 0, ex * 25), sw=sw, name=f"e{ex}")
                m.cube((-0.4, -3, -0.4), (0.8, 3, 0.8), pivot=(0, -2.5, 0), rot=(0, 0, -ex * 45), parent=a, sw=sw)
                m.cube((-0.4, -2.5, -0.4), (0.8, 2.5, 0.8), pivot=(0, -4.5, 0), rot=(0, 0, ex * 35), parent=a, sw=sw)
            if perk and shape == "wolf":
                m.anim("sway", [ex * 6, 0.07], f"e{ex}")
        return m
    return build


def build_hat(cid):
    m = M("head")
    if cid == "hat_pirate":
        root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -8, 0), sw=0, name="hat")
        m.cube((-6, -1, -4), (12, 1, 8), parent=root, sw=0)
        m.cube((-4, -4, -3), (8, 3, 6), parent=root, sw=0)
        for ex in (-1, 1):
            m.cube((-3, -4, -0.5), (3, 4, 1), pivot=(ex * 4.5, -1, 0), rot=(0, 0, ex * 25), parent=root, sw=0)
        m.cube((-6.2, -4, -0.5), (12.4, 1, 1), parent=root, sw=4)
        m.cube((-1, -3.5, -3.3), (2, 2, 0.3), parent=root, sw=6)
    elif cid == "hat_cowboy":
        root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -8, 0), sw=0, name="hat")
        for ex in (-1, 1):
            m.cube((0 if ex > 0 else -3, -1, -6), (3, 0.8, 12), pivot=(ex * 3.5, 0, 0), rot=(0, 0, ex * -25), parent=root, sw=0)
        m.cube((-4, -0.8, -6), (8, 0.8, 12), parent=root, sw=0)
        m.cube((-3.5, -5, -4), (7, 4.2, 8), parent=root, sw=2)
        m.cube((-3.5, -1.8, -4), (7, 1, 8), parent=root, sw=4, inflate=0.05)
        m.cube((-0.5, -5.2, -4), (1, 1, 8), parent=root, sw=0)
    elif cid == "hat_chef":
        m.box(-4.3, -10, -4.3, 8.6, 2.2, 8.6, sw=0)
        m.box(-5, -15, -5, 10, 5.2, 10, sw=0)
        for (x, z) in ((-3, -3), (3, -3), (-3, 3), (3, 3)):
            m.box(x - 2, -16, z - 2, 4, 1.5, 4, sw=0)
    elif cid == "hat_holiday":
        return _holiday()
    elif cid == "hat_grad":
        m.box(-4.3, -10, -4.3, 8.6, 2.5, 8.6, sw=0)
        m.box(-6, -10.8, -6, 12, 0.8, 12, sw=0)
        m.box(-0.5, -11.3, -0.5, 1, 0.5, 1, sw=4)
        t = m.cube((-0.25, 0, -0.25), (0.5, 4, 0.5), pivot=(5.5, -10.4, -5.5), sw=4, name="tassel")
        m.anim("sway", [10, 0.1], t)
    elif cid == "hat_space":
        m.box(-5, -9, -5, 10, 10, 10, sw=0)
        m.box(-4.4, -7, -5.2, 8.8, 5, 0.4, sw=2)
        m.box(-5.2, 0.5, -5.2, 10.4, 1, 10.4, sw=4)
        m.box(3, -12, -0.25, 0.5, 3, 0.5, sw=4)
        bulb = m.box(2.75, -13, -0.5, 1, 1, 1, sw=6, glow=True)
        m.anim("pulse", [0.2, 1.0, 0.4], bulb)
    elif cid == "hat_fez":
        m.box(-2.5, -11, -2.5, 5, 3.2, 5, sw=0)
        t = m.cube((-0.25, 0, -0.25), (0.5, 3, 0.5), pivot=(0, -11, 0), rot=(0, 0, 30), sw=4, name="tassel")
        m.anim("sway", [12, 0.12], t)
    elif cid == "hat_beret":
        m.cube((-5, -2, -5), (10, 2, 10), pivot=(0, -8, 0), rot=(0, 0, -10), sw=0)
        m.cube((-0.5, -1, -0.5), (1, 1, 1), pivot=(0, -10, 0), sw=0)
    elif cid == "hat_hardhat":
        m.box(-4.5, -11, -4.5, 9, 3.2, 9, sw=0)
        m.box(-4.7, -8.2, -6.5, 9.4, 0.6, 11, sw=0)
        m.box(-0.75, -11.6, -4.5, 1.5, 0.6, 9, sw=2)
    elif cid == "hat_mushroom":
        m.box(-6, -11, -6, 12, 3.5, 12, sw=0)
        m.box(-4.5, -12.5, -4.5, 9, 1.5, 9, sw=0)
        m.box(-4.3, -8, -4.3, 8.6, 0.6, 8.6, sw=2)
    elif cid == "hat_frog":
        m.box(-4.4, -9.5, -4.4, 8.8, 2, 8.8, sw=0)
        for ex in (-1, 1):
            m.box(ex * 2.5 - 1.5, -12, -3.5, 3, 3, 3, sw=0)
            m.box(ex * 2.5 - 1, -11.2, -3.6, 2, 2, 0.3, sw=4)
            m.box(ex * 2.5 - 0.5, -10.7, -3.7, 1, 1, 0.3, sw=6)
    elif cid == "hat_shark":
        m.box(-4.4, -10, -4.4, 8.8, 2.5, 8.8, sw=0)
        m.box(-4.5, -7.8, -4.5, 9, 0.6, 9, sw=2)
        for k in range(4):
            m.box(-3.5 + k * 2, -7.4, -4.6, 1, 1, 0.3, sw=4)
        fin = m.cube((-0.5, -4, -2), (1, 4, 4), pivot=(0, -10, 0.5), rot=(-15, 0, 0), sw=0, name="fin")
        m.anim("sway", [5, 0.08], fin)
    elif cid == "hat_ice_crown":
        for k in range(8):
            a = k * math.pi / 4
            h = 3.5 if k % 2 == 0 else 2.2
            m.cube((-0.75, -h, -0.75), (1.5, h, 1.5), pivot=(math.cos(a) * 3.6, -8, math.sin(a) * 3.6), rot=(0, -k * 45, 0), sw=0, glow=True)
        m.box(-4.2, -8.6, -4.2, 8.4, 1, 8.4, sw=2)
        m.anim("pulse", [0.8, 1.0, 0.1])
    elif cid == "hat_tiara":
        m.box(-4.2, -8.5, -4.3, 8.4, 0.8, 0.6, sw=0)
        for k, h in enumerate((1, 1.8, 3, 1.8, 1)):
            m.box(-3 + k * 1.5 - 0.4, -8.5 - h, -4.3, 0.8, h, 0.5, sw=0)
        gem = m.box(-0.75, -11, -4.6, 1.5, 1.5, 0.5, sw=4, glow=True)
        m.anim("pulse", [0.6, 1.0, 0.2], gem)
    elif cid == "hat_antlers":
        return ears("antler", sw=0)()
    elif cid == "hat_unicorn":
        horn = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -8, -2.5), rot=(-20, 0, 0), sw=0, name="horn")
        for k in range(5):
            w = 2.2 - k * 0.4
            m.cube((-w / 2, -1.2 - k * 1.2, -w / 2), (w, 1.2, w), parent=horn, sw=(k % 4) * 2)
        m.anim("pulse", [0.85, 1.0, 0.2])
    elif cid == "hat_knight":
        m.box(-4.6, -8.6, -4.6, 9.2, 9, 9.2, sw=0)
        m.box(-3.5, -5, -4.7, 7, 0.8, 0.2, sw=2)
        m.box(-0.5, -6, -4.7, 1, 4, 0.2, sw=2)
        plume = m.cube((-0.75, -4, 0), (1.5, 4, 6), pivot=(0, -8.6, -1), rot=(-15, 0, 0), sw=4, name="plume")
        m.anim("sway", [6, 0.09], plume)
    elif cid == "hat_detective":
        m.box(-4.5, -11, -4.5, 9, 3.2, 9, sw=0)
        m.box(-4.7, -8.2, -6.8, 9.4, 0.6, 3, sw=0)
        m.box(-4.7, -8.2, 3.8, 9.4, 0.6, 3, sw=0)
        m.box(-0.5, -12.2, -1, 1, 1.2, 2, sw=0)
    elif cid == "hat_bucket":
        m.box(-4.4, -10.5, -4.4, 8.8, 2.8, 8.8, sw=0)
        m.cube((-6, -1, -6), (12, 1, 12), pivot=(0, -7.5, 0), rot=(8, 0, 0), sw=0)
    elif cid == "hat_solar_cap":
        m.box(-4.4, -10, -4.4, 8.8, 2.4, 8.8, sw=0)
        m.box(-4.4, -8, -8, 8.8, 0.6, 4, sw=2)
        sun = m.box(-1.25, -9.6, -4.6, 2.5, 2.5, 0.3, sw=6, glow=True)
        m.anim("pulse", [0.7, 1.0, 0.2], sun)
        m.box(-0.5, -10.6, -0.5, 1, 0.6, 1, sw=2)
    elif cid == "hat_sweatband":
        m.box(-4.35, -7.6, -4.35, 8.7, 1.4, 8.7, sw=0)
        m.box(-0.75, -7.7, -4.45, 1.5, 1.2, 0.2, sw=2)
    elif cid == "hat_big_bow":
        knot = m.box(-1, -9.5, -1, 2, 2, 2, sw=0)
        for ex in (-1, 1):
            loop = m.cube((min(0, ex * 4), -2, -1), (4, 4, 2), pivot=(ex * 1, -8.5, 0), rot=(0, 0, ex * -10), sw=0, name=f"loop{ex}")
            m.anim("sway", [ex * 4, 0.08], loop)
    elif cid == "hat_sprout":
        stem = m.cube((-0.4, -3, -0.4), (0.8, 3, 0.8), pivot=(0, -8, 0), sw=0, name="stem")
        for ex in (-1, 1):
            m.cube((min(0, ex * 2.5), -0.8, -0.8), (2.5, 0.6, 1.6), pivot=(0, -3, 0), rot=(0, 0, ex * -25), parent=stem, sw=2)
        m.anim("sway", [10, 0.06], stem)
    elif cid == "hat_storm":
        for (x, y, w, h) in ((-4, -14, 5, 3), (-1.5, -15.5, 5, 4), (2, -14, 4, 3)):
            m.box(x, y, -2.5, w, h, 5, sw=0)
        for k in range(4):
            d = m.cube((-0.25, 0, -0.25), (0.5, 1.2, 0.5), pivot=(-3 + k * 2, -10.5, (k % 2) - 0.5), sw=2, name=f"rain{k}")
            m.anim("bob", [1.0, 0.35 + k * 0.05], d)
        bolt = m.cube((-0.4, 0, -0.4), (0.8, 2, 0.8), pivot=(1, -11, 0), rot=(0, 0, 20), sw=4, glow=True, name="bolt")
        m.anim("pulse", [0.0, 1.0, 0.5], bolt)
        m.anim("bob", [0.5, 0.05])
    elif cid == "hat_visor":
        m.box(-4.4, -7.8, -4.4, 8.8, 1.2, 8.8, sw=0)
        m.box(-4.4, -7.4, -8, 8.8, 0.5, 3.6, sw=2)
    elif cid == "hat_jester":
        m.box(-4.4, -9.5, -4.4, 8.8, 1.8, 8.8, sw=0)
        for k, ang in enumerate((-50, 0, 50)):
            arm = m.cube((-1, -5, -1), (2, 5, 2), pivot=(0, -9.5, 0), rot=(0, 0, ang), sw=(k % 2) * 2, name=f"arm{k}")
            m.cube((-0.75, -1.5, -0.75), (1.5, 1.5, 1.5), pivot=(0, -5, 0), parent=arm, sw=4)
            m.anim("sway", [5, 0.1 + k * 0.02], arm)
    elif cid == "hat_wolf_ears":
        return ears("wolf", sw=0, inner_sw=2)()
    else:
        raise KeyError(cid)
    return m


def _holiday():
    m = M("head")
    m.box(-4.6, -9.3, -4.6, 9.2, 1.6, 9.2, sw=2)
    root = m.cube((-4, -2.5, -4), (8, 2.5, 8), pivot=(0, -9.3, 0), sw=0, name="c0")
    c1 = m.cube((-3, -2.5, -3), (6, 2.5, 6), pivot=(0, -2.5, 0), rot=(0, 0, -15), parent=root, sw=0, name="c1")
    c2 = m.cube((-2, -2.5, -2), (4, 2.5, 4), pivot=(0, -2.5, 0), rot=(0, 0, -25), parent=c1, sw=0, name="c2")
    m.cube((-1.2, -2.4, -1.2), (2.4, 2.4, 2.4), pivot=(0, -2.5, 0), parent=c2, sw=2)
    m.anim("sway", [5, 0.08], c1)
    return m


HAT_BUILD = {
    "hat_beanie": cone_hat(levels=2, base=8.8, height=3.5, sw=0, tip_sw=0, bobble=True),
    "hat_party": cone_hat(levels=6, base=6, height=9, sw=0, tip_sw=2, bobble=True),
    "hat_witch": cone_hat(levels=6, base=8.6, height=11, sw=0, tip_sw=0, brim=13, droop=-12),
}
HAT_TEX = {
    "hat_pirate": pal("1E1E22", "1E1E22", "E8C84A", "F4F4F4"),
    "hat_cowboy": pal("8A5A33", "7A4E2A", "3A2414"),
    "hat_chef": pal("F8F8FA"),
    "hat_beanie": [("vstripes", "3A6AD8", "2A4AA8"), ("vstripes", "3A6AD8", "2A4AA8"), ("noise", "F4F4F4"), ("noise", "F4F4F4")],
    "hat_party": [("stripes", "FF5A8A", "FFD23A"), ("stripes", "FF5A8A", "FFD23A"), ("noise", "3AC8FF"), ("noise", "3AC8FF")],
    "hat_holiday": pal("D8241A", "F8F8F8"),
    "hat_grad": pal("1A1A22", "1A1A22", "FFD23A"),
    "hat_space": [("clear", "BFEFFF", 90), ("clear", "BFEFFF", 90), ("clear", "8ADFFF", 140), ("clear", "8ADFFF", 140), ("noise", "C8D0DA"), ("noise", "C8D0DA"), ("glow", "FF3A3A"), ("glow", "FF3A3A")],
    "hat_witch": pal("221A2E", "221A2E", "8A3AFF"),
    "hat_fez": pal("B8241A", "B8241A", "1A1A1A"),
    "hat_beret": pal("2A4A9A"),
    "hat_hardhat": pal("FFC81A", "E8A80A"),
    "hat_mushroom": [("dots", "D8241A", "FFFFFF"), ("dots", "D8241A", "FFFFFF"), ("noise", "F4E8D0"), ("noise", "F4E8D0")],
    "hat_frog": pal("5EC23A", "5EC23A", "F4F4F4", "111111"),
    "hat_shark": pal("6A7A8A", "F4F4F4", "FFFFFF"),
    "hat_ice_crown": [("glow", "AEE8FF"), ("glow", "AEE8FF"), ("noise", "6AB4E8"), ("noise", "6AB4E8")],
    "hat_tiara": pal("D8D8E4", "D8D8E4", "FF5AA8"),
    "hat_antlers": pal("7A5230"),
    "hat_unicorn": [("glow", "FF9AD5"), ("glow", "FF9AD5"), ("glow", "FFE08A"), ("glow", "FFE08A"), ("glow", "9AE6FF"), ("glow", "9AE6FF"), ("glow", "C8A8FF"), ("glow", "C8A8FF")],
    "hat_knight": pal("A9B4C2", "1A1A1A", "D8241A"),
    "hat_detective": [("check", "8A7A5A", "6A5A3A"), ("check", "8A7A5A", "6A5A3A")],
    "hat_bucket": pal("C8B48A"),
    "hat_solar_cap": pal("FF8A1A", "E8701A", "FF8A1A", "FFE04A"),
    "hat_sweatband": pal("F4F4F4", "D8241A"),
    "hat_big_bow": pal("FF5AA8"),
    "hat_sprout": pal("6A4A2A", "5EC23A"),
    "hat_storm": [("noise", "5A606A"), ("noise", "5A606A"), ("noise", "6AB4FF"), ("noise", "6AB4FF"), ("glow", "FFF36A"), ("glow", "FFF36A")],
    "hat_visor": pal("F4F4F4", "3AC8FF"),
    "hat_jester": pal("8A3AFF", "FFD23A", "E8E8E8"),
    "hat_wolf_ears": pal("6A6E78", "E8C8C8"),
}
for _id, _t in HAT_TEX.items():
    item(_id, HAT_BUILD.get(_id) or (lambda p: lambda: build_hat(p))(_id), _t)


# ---------------------------------------------------------------- auras (attach root: neck y=0, feet y=24)

def orbit_aura(shape, count, radius, y, speed, bob=None, sws=(0,), glow=True, spin=None, size=1.2):
    """count copies of a small shape circling the player at height y."""
    def build():
        m = M("root")
        p = m.cube((0, 0, 0), (0.01, 0.01, 0.01), sw=sws[0], name="p")
        if shape == "cube":
            m.cube((-size / 2, -size / 2, -size / 2), (size, size, size), parent=p, sw=sws[0], glow=glow)
        elif shape == "flat":
            m.cube((-size, -size / 2, -0.15), (size * 2, size, 0.3), parent=p, sw=sws[0], glow=glow)
        elif shape == "leaf":
            m.cube((-size, -0.2, -size / 2), (size * 2, 0.4, size), rot=(0, 0, 25), parent=p, sw=sws[0], glow=glow)
        elif shape == "petal":
            m.cube((-size / 2, -0.15, -size), (size, 0.3, size * 2), rot=(20, 0, 0), parent=p, sw=sws[0], glow=glow)
        elif shape == "coin":
            m.cube((-size, -size, -0.2), (size * 2, size * 2, 0.4), parent=p, sw=sws[0], glow=glow)
        elif shape == "plus":
            m.cube((-size, -0.3, -0.3), (size * 2, 0.6, 0.6), parent=p, sw=sws[0], glow=glow)
            m.cube((-0.3, -size, -0.3), (0.6, size * 2, 0.6), parent=p, sw=sws[0], glow=glow)
        elif shape == "comet":
            m.cube((-0.7, -0.7, -0.7), (1.4, 1.4, 1.4), parent=p, sw=sws[0], glow=glow)
            m.cube((-0.35, -0.35, 0.7), (0.7, 0.7, 3), parent=p, sw=sws[-1], glow=glow)
        elif shape == "helix":
            m.cube((-0.6, -0.6, -0.6), (1.2, 1.2, 1.2), pivot=(0, -6, 0), parent=p, sw=sws[0], glow=glow)
            m.cube((-0.6, -0.6, -0.6), (1.2, 1.2, 1.2), pivot=(0, 6, 0), parent=p, sw=sws[-1], glow=glow)
        if spin:
            m.anim("spin", spin, p)
        if bob:
            m.anim("bob", bob, p)
        m.anim("orbit", [radius, count, speed, y])
        return m
    return build


def build_aura(cid):
    m = M("root")
    if cid == "aura_rain":
        for (x, z, w) in ((-4, -2, 5), (-1, -3, 6), (2, -2, 4)):
            m.box(x, -14, z, w, 3, 5, sw=0)
        for k in range(6):
            d = m.cube((-0.2, 0, -0.2), (0.4, 1.4, 0.4), pivot=(-3.5 + k * 1.4, -9 + (k % 3) * 2, (k % 2) * 2 - 1), sw=2, name=f"r{k}")
            m.anim("bob", [3, 0.45 + k * 0.03], d)
        m.anim("bob", [0.5, 0.05])
    elif cid == "aura_smoke":
        ring = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 22.5, 0), sw=0, name="ring")
        for k in range(12):
            a = k * math.pi / 6
            m.cube((-1.2, -1.2, -1.2), (2.4, 2.4, 2.4), pivot=(math.cos(a) * 7, (k % 3) * 0.6, math.sin(a) * 7), parent=ring, sw=0)
        m.anim("spin", [0.8, 1], ring)
    elif cid == "aura_rings":
        for k, (tilt, sw, spd) in enumerate(((20, 0, 1.2), (-25, 2, -0.9))):
            ring = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 10, 0), rot=(tilt, 0, tilt / 2), sw=sw, name=f"ring{k}")
            for j in range(16):
                a = j * math.pi / 8
                m.cube((-0.8, -0.3, -0.8), (1.6, 0.6, 1.6), pivot=(math.cos(a) * (9 + k * 2), 0, math.sin(a) * (9 + k * 2)), parent=ring, sw=sw, glow=True)
            m.anim("spin", [spd, 1], ring)
    elif cid == "aura_blue_flames":
        for k in range(8):
            a = k * math.pi / 4
            f = m.cube((-0.8, -3, -0.8), (1.6, 3, 1.6), pivot=(math.cos(a) * 6, 24, math.sin(a) * 6), sw=k % 2 * 2, glow=True, name=f"f{k}")
            m.cube((-0.5, -2, -0.5), (1, 2, 1), pivot=(0, -3, 0), parent=f, sw=2, glow=True)
            m.anim("pulse", [0.6, 1.0, 0.5 + k * 0.07], f)
            m.anim("bob", [0.6, 0.4 + k * 0.05], f)
    elif cid == "aura_frost":
        ring = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 23.5, 0), sw=0, name="ring")
        for k in range(10):
            a = k * math.pi / 5
            m.cube((-0.4, -2.5, -0.4), (0.8, 2.5, 0.8), pivot=(math.cos(a) * 7.5, 0, math.sin(a) * 7.5), rot=(0, 0, 15 if k % 2 else -15), parent=ring, sw=k % 2 * 2, glow=True)
        m.anim("spin", [1, 1], ring)
    elif cid == "aura_hex":
        shield = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 11, 0), sw=0, name="shield")
        for k in range(6):
            a = k * 60
            m.cube((-4, -12, -0.2), (8, 24, 0.4), pivot=(math.cos(math.radians(a + 90)) * 7, 0, math.sin(math.radians(a + 90)) * 7), rot=(0, -a, 0), parent=shield, sw=0, glow=True)
        m.anim("spin", [0.5, 1], shield)
        m.anim("pulse", [0.5, 0.9, 0.12])
    elif cid == "aura_sunbeams":
        rays = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 4, 4), sw=0, name="rays")
        for k in range(10):
            m.cube((-0.6, -10, -0.2), (1.2, 7, 0.4), rot=(0, 0, k * 36), parent=rays, sw=k % 2 * 2, glow=True)
        m.cube((-2, -2, -0.3), (4, 4, 0.6), parent=rays, sw=2, glow=True)
        m.anim("spin", [0.6, 2], rays)
        m.anim("pulse", [0.75, 1.0, 0.15])
    else:
        raise KeyError(cid)
    return m


AURA_BUILD = {
    "aura_leaves": orbit_aura("leaf", 7, 8, 10, 0.05, bob=[3, 0.08], spin=[3, 1]),
    "aura_embers": orbit_aura("cube", 9, 6, 16, 0.03, bob=[6, 0.1], size=0.8),
    "aura_gold_runes": orbit_aura("flat", 6, 9, 12, 0.04, bob=[1, 0.1], size=1.2),
    "aura_pixels": orbit_aura("cube", 10, 8, 10, 0.07, bob=[4, 0.15], sws=(0, 2), size=1),
    "aura_starfall": orbit_aura("plus", 6, 9, 6, 0.02, bob=[8, 0.06], spin=[4, 2], size=1),
    "aura_static": orbit_aura("plus", 8, 7, 12, 0.12, bob=[5, 0.4], spin=[20, 2], size=0.8),
    "aura_coins": orbit_aura("coin", 8, 9, 8, 0.03, bob=[6, 0.08], spin=[8, 1], size=1),
    "aura_confetti": orbit_aura("flat", 12, 8, 6, 0.05, bob=[7, 0.12], spin=[10, 0], sws=(0, 2, 4), size=0.6),
    "aura_lotus": orbit_aura("petal", 6, 8, 18, 0.03, bob=[2, 0.06], size=1.2),
    "aura_sparkle": orbit_aura("plus", 7, 8, 10, 0.05, bob=[4, 0.2], spin=[6, 2], size=0.6),
    "aura_helix": orbit_aura("helix", 6, 7, 11, 0.06, size=1),
    "aura_comets": orbit_aura("comet", 3, 10, 9, 0.08, bob=[3, 0.07]),
    "aura_void_orbs": orbit_aura("cube", 4, 8, 11, 0.04, bob=[2, 0.09], size=1.8),
}
AURA_TEX = {
    "aura_rain": pal("8A929E", "6AB4FF"),
    "aura_leaves": pal("E8781A", "C8541A"),
    "aura_embers": [("glow", "FF6A1A"), ("glow", "FF6A1A")],
    "aura_gold_runes": [("glow", "FFD23A"), ("glow", "FFD23A")],
    "aura_pixels": [("glow", "3AF0FF"), ("glow", "3AF0FF"), ("glow", "FF3AC8"), ("glow", "FF3AC8")],
    "aura_starfall": [("glow", "FFF4C2"), ("glow", "FFF4C2")],
    "aura_static": [("glow", "6AB4FF"), ("glow", "6AB4FF")],
    "aura_smoke": [("clear", "9AA0AA", 170), ("clear", "9AA0AA", 170)],
    "aura_coins": [("glow", "FFC81A"), ("glow", "FFC81A")],
    "aura_confetti": [("glow", "FF5A8A"), ("glow", "FF5A8A"), ("glow", "3AC8FF"), ("glow", "3AC8FF"), ("glow", "FFD23A"), ("glow", "FFD23A")],
    "aura_rings": [("glow", "E8C88A"), ("glow", "E8C88A"), ("glow", "8AB4E8"), ("glow", "8AB4E8")],
    "aura_blue_flames": [("glow", "2A6AFF"), ("glow", "2A6AFF"), ("glow", "8AE0FF"), ("glow", "8AE0FF")],
    "aura_lotus": [("glow", "FFF4FA"), ("glow", "FFF4FA")],
    "aura_frost": [("glow", "BFEFFF"), ("glow", "BFEFFF"), ("glow", "6AB4E8"), ("glow", "6AB4E8")],
    "aura_hex": [("clear", "3AC8FF", 70), ("clear", "3AC8FF", 70)],
    "aura_sparkle": [("glow", "FFFFFF"), ("glow", "FFFFFF")],
    "aura_helix": [("glow", "3AF0C8"), ("glow", "3AF0C8"), ("glow", "C83AFF"), ("glow", "C83AFF")],
    "aura_comets": [("glow", "FFF4C2"), ("glow", "FFF4C2"), ("glow", "FF9A3A"), ("glow", "FF9A3A")],
    "aura_void_orbs": [("glow", "6A2AC8"), ("glow", "6A2AC8")],
    "aura_sunbeams": [("glow", "FFD23A"), ("glow", "FFD23A"), ("glow", "FFF4C2"), ("glow", "FFF4C2")],
}
for _id, _t in AURA_TEX.items():
    item(_id, AURA_BUILD.get(_id) or (lambda p: lambda: build_aura(p))(_id), _t)


# ---------------------------------------------------------------- boots (attach legs: foot bottom y=12)

def boot_shell(m, top=8, sw=0, sole_sw=2, toe=0.0, inflate=0.3):
    m.box(-2, top, -2, 4, 12 - top, 4, sw=sw, inflate=inflate)
    m.box(-2, 11.3, -2 - toe, 4, 0.7, 4 + toe, sw=sole_sw, inflate=inflate + 0.05)


def trail(m, count, sw, glow=True, size=0.7, spread=1.5, rise=2.5, speed=0.2):
    for k in range(count):
        p = m.cube((-size / 2, -size / 2, -size / 2), (size, size, size),
                   pivot=((k % 3 - 1) * spread, 11.5 - (k % 2), 2.5 + k * 0.8), sw=sw, glow=glow, name=f"t{k}")
        m.anim("bob", [rise, speed + k * 0.04], p)
        m.anim("pulse", [0.3, 1.0, speed + k * 0.05], p)


def build_boots(cid):
    m = M("legs")
    if cid == "boots_rainbow":
        boot_shell(m, 9, 0, 2)
        for k in range(5):
            m.box(-2, 11.6, 2.4 + k * 1.2, 4, 0.4, 1.2, sw=(k % 4) * 2 if k < 4 else 6, glow=True)
    elif cid == "boots_spring":
        boot_shell(m, 9, 0, 2)
        spring = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 12, 0), sw=4, name="spring")
        for k in range(3):
            m.cube((-1.5, k * 0.8, -1.5), (3, 0.4, 3), parent=spring, sw=4)
        m.anim("bob", [0.4, 0.3], spring)
    elif cid == "boots_roller":
        boot_shell(m, 8, 0, 2)
        for z in (-1.5, 1.5):
            w = m.cube((-1.2, -0.8, -0.8), (2.4, 1.6, 1.6), pivot=(0, 12.8, z), sw=4, name=f"w{z}")
            m.anim("spin", [12, 0], w)
    elif cid == "boots_frog":
        m.box(-2.5, 11, -4.5, 5, 1, 6.5, sw=0, inflate=0.1)
        for k in (-1, 0, 1):
            m.box(k * 1.6 - 0.5, 11, -5.5, 1, 1, 1, sw=2)
    elif cid == "boots_gold":
        boot_shell(m, 7, 0, 2)
        m.box(-2.2, 7, -2.2, 4.4, 1, 4.4, sw=2, inflate=0.3)
        m.anim("pulse", [0.85, 1.0, 0.15])
    elif cid == "boots_neon":
        boot_shell(m, 9, 0, 2)
        sole = m.box(-2.1, 11.2, -2.1, 4.2, 0.8, 4.2, sw=4, glow=True, inflate=0.35)
        m.anim("pulse", [0.6, 1.0, 0.3], sole)
    elif cid == "boots_ghost":
        boot_shell(m, 10, 0, 0, inflate=0.2)
        trail(m, 4, 2, size=1.2, spread=0.6, rise=1, speed=0.08)
    elif cid == "boots_sparkler":
        boot_shell(m, 9, 0, 2)
        trail(m, 6, 4, size=0.5, spread=2, rise=3, speed=0.35)
    elif cid == "boots_ice":
        boot_shell(m, 9, 0, 2)
        for k in range(3):
            m.box(-1.5 + k, 11.7, 2.5 + k * 1.5, 1.5, 0.3, 1.5, sw=4, glow=True)
    elif cid == "boots_leaf":
        boot_shell(m, 9, 0, 2)
        for k in range(3):
            lf = m.cube((-1, -0.2, -0.5), (2, 0.4, 1), pivot=(k - 1, 11.5, 3 + k), rot=(0, k * 40, 20), sw=4, name=f"l{k}")
            m.anim("sway", [20, 0.1 + k * 0.03], lf)
    elif cid == "boots_mech":
        boot_shell(m, 6, 0, 2, toe=1)
        for ex in (-1, 1):
            m.box(ex * 2.4 - 0.4, 6, -1, 0.8, 5, 2, sw=4)
        lt = m.box(-1, 7, -2.6, 2, 1, 0.3, sw=6, glow=True)
        m.anim("pulse", [0.3, 1.0, 0.4], lt)
    elif cid == "boots_spurs":
        boot_shell(m, 6, 0, 2, toe=0.5)
        sp = m.cube((-1, -1, -0.1), (2, 2, 0.2), pivot=(0, 10.5, 3), sw=4, name="spur")
        m.box(-0.2, 10.3, 2.2, 0.4, 0.4, 1, sw=4)
        m.anim("spin", [8, 2], sp)
    elif cid == "boots_clown":
        m.box(-2.5, 9, -5.5, 5, 3, 8, sw=0, inflate=0.1)
        m.box(-2, 8, -2, 4, 1.5, 4, sw=2, inflate=0.2)
    elif cid == "boots_cotton":
        for k, (x, z, s) in enumerate(((-1, 1, 3), (1, -1, 3.5), (0, 2.5, 2.5))):
            c = m.box(x - s / 2, 12 - s * 0.7, z - s / 2, s, s * 0.7, s, sw=(k % 2) * 2)
        m.anim("bob", [0.3, 0.1])
    elif cid == "boots_star":
        boot_shell(m, 9, 0, 2)
        for k in range(3):
            st = m.cube((-0.6, -0.15, -0.15), (1.2, 0.3, 0.3), pivot=(k - 1, 11.2, 3 + k * 1.2), sw=4, glow=True, name=f"s{k}")
            m.cube((-0.15, -0.6, -0.15), (0.3, 1.2, 0.3), parent=st, sw=4, glow=True)
            m.anim("spin", [8, 2], st)
            m.anim("bob", [1.2, 0.2 + k * 0.05], st)
    else:
        raise KeyError(cid)
    return m


BOOTS_TEX = {
    "boots_rainbow": [("glow", "FF5A5A"), ("glow", "FF5A5A"), ("glow", "FFD23A"), ("glow", "FFD23A"), ("glow", "5AE85A"), ("glow", "5AE85A"), ("glow", "5A8AFF"), ("glow", "5A8AFF")],
    "boots_spring": pal("3A6AD8", "1A1A1A", "B8C0CA"),
    "boots_roller": pal("F4F4F4", "FF5AA8", "FF9AD5"),
    "boots_frog": pal("5EC23A", "3E8A26"),
    "boots_gold": [("sparkle", "E8B43A", "FFF4C2"), ("sparkle", "E8B43A", "FFF4C2"), ("noise", "C98F1E"), ("noise", "C98F1E")],
    "boots_neon": pal("1A1A22", "F4F4F4", "3AF0FF"),
    "boots_ghost": [("clear", "E8F0FF", 150), ("clear", "E8F0FF", 150), ("glow", "D8E8FF"), ("glow", "D8E8FF")],
    "boots_sparkler": pal("3A3A44", "1A1A1A") + [("glow", "FFE08A"), ("glow", "FFE08A")],
    "boots_ice": pal("8AC8F0", "F4F8FF") + [("glow", "D8F4FF"), ("glow", "D8F4FF")],
    "boots_leaf": pal("6A4A2A", "3A2A1A", "5EC23A"),
    "boots_mech": pal("8A94A0", "3A3F48", "5A6470", "3AF0FF"),
    "boots_spurs": pal("7A4E2A", "3A2414", "D8DCE4"),
    "boots_clown": pal("E8241A", "FFD23A"),
    "boots_cotton": pal("FFB7D5", "9AE6FF"),
    "boots_star": pal("2A2A4A", "1A1A2A") + [("glow", "FFE04A"), ("glow", "FFE04A")],
}
for _id, _t in BOOTS_TEX.items():
    item(_id, (lambda p: lambda: build_boots(p))(_id), _t)


# ---------------------------------------------------------------- main

# ---------------------------------------------------------------- 1.0.35 winter cosmetics (advent calendar + event)
# Not sold, so not in catalog.json: the server lists them in Rclient/server/rclient/advent.ts (WINTER_ITEMS).

WINTER = [{"id": "xmas_scarf", "slot": "face"}, {"id": "xmas_beanie", "slot": "hat"},
          {"id": "xmas_antlers", "slot": "hat"}, {"id": "xmas_snowman", "slot": "pet"}]


def _xmas_scarf():
    """A thick knitted wrap with a knot at the front and two tasselled ends of different length."""
    m = M("head")
    m.box(-4.6, -1.6, -4.6, 9.2, 2.6, 9.2, sw=0)
    m.box(1.0, -1.3, -5.5, 2.6, 2.4, 1.2, sw=2)
    for name, x, length, rz, sway in (("end1", 2.3, 7, -6, (5, 0.09)), ("end2", 1.0, 5, 10, (7, 0.11))):
        e = m.cube((-1.2, 0, -0.4), (2.4, length, 0.8), pivot=(x, 0.8, -5.2), rot=(-8, 0, rz), sw=0, name=name)
        m.cube((-1.2, 0, -0.4), (2.4, 0.8, 0.8), pivot=(0, length - 1.6, 0), parent=e, sw=4, inflate=0.05)
        m.cube((-1.1, 0, -0.3), (2.2, 1.4, 0.6), pivot=(0, length, 0), parent=e, sw=4)
        m.anim("sway", list(sway), e)
    return m


def _xmas_beanie():
    """Folded cuff, a white snowflake band, ear flaps with braided ties and a wobbling pom-pom."""
    m = M("head")
    m.box(-4.7, -8.6, -4.7, 9.4, 2.2, 9.4, sw=0)
    m.box(-4.5, -10.6, -4.5, 9.0, 2.0, 9.0, sw=2)
    m.box(-4.3, -12.3, -4.3, 8.6, 1.7, 8.6, sw=0)
    m.box(-3.3, -13.2, -3.3, 6.6, 0.9, 6.6, sw=0)
    pom = m.cube((-1.5, -3.0, -1.5), (3.0, 3.0, 3.0), pivot=(0, -13.2, 0), sw=4, name="pom")
    m.anim("sway", [8, 0.1], pom)
    for ex in (-1, 1):
        flap = m.cube((-0.5, 0, -1.6), (1.0, 3.4, 3.2), pivot=(ex * 4.65, -6.6, 0.4), sw=6, name=f"flap{ex}")
        tie = m.cube((-0.3, 0, -0.3), (0.6, 2.6, 0.6), pivot=(0, 3.4, 0), parent=flap, sw=4, name=f"tie{ex}")
        m.cube((-0.6, 0, -0.6), (1.2, 1.2, 1.2), pivot=(0, 2.6, 0), parent=tie, sw=4)
        m.anim("sway", [ex * 6, 0.08], tie)
    return m


def _xmas_antlers():
    """Branching antlers (three tines and a fork each), fluffy ears, a red band and two jingle bells."""
    m = M("head")
    m.box(-4.4, -8.7, -1.0, 8.8, 0.9, 2.0, sw=4)
    for ex in (-1, 1):
        m.box(4.0 if ex > 0 else -4.8, -8.7, -1.0, 0.8, 3.6, 2.0, sw=4)
        a = m.cube((-0.6, -6, -0.6), (1.2, 6, 1.2), pivot=(ex * 2.4, -8.6, 0), rot=(-6, 0, ex * 18), sw=0, name=f"a{ex}")
        m.cube((-0.45, -3.2, -0.45), (0.9, 3.2, 0.9), pivot=(0, -2.0, 0), rot=(0, 0, -ex * 55), parent=a, sw=0)
        m.cube((-0.45, -2.8, -0.45), (0.9, 2.8, 0.9), pivot=(0, -4.0, 0), rot=(0, 0, ex * 45), parent=a, sw=0)
        m.cube((-0.45, -2.2, -0.45), (0.9, 2.2, 0.9), pivot=(0, -3.0, 0), rot=(-40, 0, 0), parent=a, sw=2)
        m.cube((-0.45, -2.6, -0.45), (0.9, 2.6, 0.9), pivot=(0, -5.8, 0), rot=(0, 0, -ex * 28), parent=a, sw=2)
        m.cube((-0.45, -2.2, -0.45), (0.9, 2.2, 0.9), pivot=(0, -5.8, 0), rot=(0, 0, ex * 32), parent=a, sw=2)
        ear = m.cube((-1.5 if ex > 0 else -1.3, -0.7, -0.4), (2.8, 1.4, 0.8), pivot=(ex * 4.7, -7.3, 0.6),
                     rot=(0, 0, ex * -22), sw=3, name=f"ear{ex}")
        m.cube((-1.0 if ex > 0 else -0.8, -0.4, -0.15), (1.8, 0.8, 0.3), pivot=(0, 0, -0.45), parent=ear, sw=7)
        m.anim("sway", [ex * 8, 0.07], ear)
        bell = m.cube((-0.8, 0, -0.8), (1.6, 1.6, 1.6), pivot=(ex * 4.9, -5.1, 0), sw=6, name=f"bell{ex}")
        m.cube((-0.3, 0, -0.3), (0.6, 0.4, 0.6), pivot=(0, 1.6, 0), parent=bell, sw=1)
        m.anim("sway", [ex * 14, 0.16], bell)
    return m


def _xmas_snowman():
    """Three snowballs, a black top hat with a red band, a red scarf, a carrot nose and waving stick arms."""
    m = M("shoulder")
    m.box(-2.5, 0.5, -2.5, 5, 4, 5, sw=0)
    m.box(-2, -3, -2, 4, 3.5, 4, sw=0)
    m.box(-2.2, -3.8, -2.2, 4.4, 1, 4.4, sw=4)
    end = m.cube((-0.5, 0, -0.2), (1, 2.6, 0.4), pivot=(1.3, -3.2, -2.3), rot=(0, 0, -8), sw=4, name="scarf")
    m.anim("sway", [8, 0.12], end)
    for by in (-2.4, -1.0, 1.6):
        m.box(-0.3, by, -2.1 if by < 0 else -2.6, 0.6, 0.6, 0.2, sw=6)
    head = m.cube((-1.7, -3.4, -1.7), (3.4, 3.4, 3.4), pivot=(0, -3.8, 0), sw=0, name="head")
    for ex in (-1, 1):
        m.cube((-0.3, -0.3, -0.2), (0.6, 0.6, 0.2), pivot=(ex * 0.7, -2.3, -1.7), parent=head, sw=6)
    m.cube((-0.3, -0.3, -2.2), (0.6, 0.6, 2.2), pivot=(0, -1.5, -1.7), parent=head, sw=2)
    for k in range(4):
        m.cube((-0.2, -0.2, -0.1), (0.4, 0.4, 0.2), pivot=(-0.9 + k * 0.6, -0.8 + (0.25 if k in (0, 3) else 0), -1.75), parent=head, sw=6)
    m.cube((-2.4, -0.5, -2.4), (4.8, 0.5, 4.8), pivot=(0, -3.4, 0), parent=head, sw=6)
    m.cube((-1.5, -2.9, -1.5), (3, 2.4, 3), pivot=(0, -3.4, 0), parent=head, sw=6)
    m.cube((-1.55, -1.1, -1.55), (3.1, 0.6, 3.1), pivot=(0, -3.4, 0), parent=head, sw=4, inflate=0.05)
    for ex, wave in ((-1, (28, 0.2)), (1, (6, 0.09))):
        arm = m.cube((0 if ex > 0 else -3.6, -0.25, -0.25), (3.6, 0.5, 0.5), pivot=(ex * 1.9, -1.8, 0),
                     rot=(0, 0, -ex * 28), sw=3, name=f"arm{ex}")
        m.cube((-0.2, -1.3, -0.2), (0.4, 1.3, 0.4), pivot=(ex * 3.2, 0, 0), rot=(0, 0, ex * 35), parent=arm, sw=3)
        m.cube((-0.2, -1.1, -0.2), (0.4, 1.1, 0.4), pivot=(ex * 3.4, 0, 0), rot=(0, 0, -ex * 25), parent=arm, sw=3)
        m.anim("sway", [ex * wave[0], wave[1]], arm)
    m.anim("bob", [1.0, 0.12])
    m.anim("follow", [8])
    return m


item("xmas_scarf", _xmas_scarf, [("flakes", "2E8B4A", "F4F8FF"), ("flakes", "2E8B4A", "F4F8FF"),
                                 ("knit", "22703A", "2E8B4A"), ("knit", "22703A", "2E8B4A"), ("noise", "F4F8FF")])
item("xmas_beanie", _xmas_beanie, [("knit", "C8202A", "E0343E"), ("knit", "C8202A", "E0343E"),
                                   ("flakes", "F4F4F4", "C8202A"), ("flakes", "F4F4F4", "C8202A"),
                                   ("noise", "FAFAFA"), ("noise", "FAFAFA"), ("knit", "A81820", "C8202A")])
item("xmas_antlers", _xmas_antlers, [("noise", "6A4428"), ("noise", "2A2A2A"), ("noise", "D8C49A"), ("noise", "8A5A34"),
                                     ("noise", "C8202A"), ("noise", "C8202A"), ("sparkle", "E8B43A", "FFF4C2"), ("noise", "F0A8B8")])
item("xmas_snowman", _xmas_snowman, [("noise", "F4F8FF"), ("noise", "F4F8FF"), ("noise", "FF8A2A"), ("noise", "6A4A2A"),
                                     ("noise", "D8241A"), ("noise", "D8241A"), ("noise", "1A1A1E"), ("noise", "1A1A1E")])


# ---------------------------------------------------------------- 1.0.45 collection
# Editions: an existing shape in a new colour theme. The id is "<base>_<theme>" (wings_phoenix_frost): main() builds
# it with the base's model and the base's texture with every colour moved into the theme.
import colorsys

THEMES = {
    # theme: (hue 0..1 or None, saturation x, value x)
    "frost": (0.56, 0.55, 1.15), "inferno": (0.03, 1.25, 1.05), "toxic": (0.29, 1.2, 1.0), "royal": (0.77, 1.1, 0.95),
    "midnight": (0.63, 0.9, 0.6), "candy": (0.92, 0.55, 1.2), "golden": (0.12, 1.1, 1.1), "aurora": (0.46, 1.1, 1.05),
    "shadow": (None, 0.12, 0.55), "festive": ("festive", 1.1, 1.0), "ocean": (0.53, 1.1, 0.95), "sakura": (0.95, 0.45, 1.2),
}


def theme_hex(theme, h):
    hue, sx, vx = THEMES[theme]
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))
    hh, s, v = colorsys.rgb_to_hsv(r, g, b)
    if hue == "festive":
        # light colours turn red, dark ones pine green, near-white stays snowy
        hue2 = 0.0 if v > 0.55 else 0.37
        if s < 0.15 and v > 0.85:
            hue2, s = 0.0, 0.05
    else:
        hue2 = hh if hue is None else (hue + (hh - 0.5) * 0.08) % 1.0
    s2 = max(0.0, min(1.0, s * sx if s > 0.05 else s))
    v2 = max(0.0, min(1.0, v * vx))
    r2, g2, b2 = colorsys.hsv_to_rgb(hue2, s2, v2)
    return "%02X%02X%02X" % (round(r2 * 255), round(g2 * 255), round(b2 * 255))


def themed(swatches, theme):
    out = []
    for kind, *a in swatches:
        if kind == "clear":
            out.append((kind, theme_hex(theme, a[0]), *a[1:]))
        else:
            out.append((kind, *[theme_hex(theme, x) if isinstance(x, str) else x for x in a]))
    return out


def edition(cid):
    """(base id, theme) for an edition id, or None."""
    for theme in THEMES:
        if cid.endswith("_" + theme) and cid[: -len(theme) - 1] in BUILD:
            return cid[: -len(theme) - 1], theme
    return None


# ---- the Winter Wonder set: new shapes

def _hat_santa():
    """Red Santa hat: white fur band, a tip that flops to the side and a white bobble."""
    m = M("head")
    m.box(-4.7, -9.4, -4.7, 9.4, 2.2, 9.4, sw=2, inflate=0.1)
    parent = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -9.4, 0), sw=0, name="hat")
    step = 2.3
    for k in range(4):
        w = 8.2 * (1 - k / 4.6)
        parent = m.cube((-w / 2, -step, -w / 2), (w, step, w), pivot=(0, 0 if k == 0 else -step, 0),
                        rot=(0, 0, -26 if k >= 2 else -6 if k == 1 else 0), parent=parent, sw=0, name=f"c{k}")
    m.cube((-1.3, -2.6, -1.3), (2.6, 2.6, 2.6), pivot=(0, -step + 0.4, 0), parent=parent, sw=2, name="bobble")
    m.anim("sway", [7, 0.08], "c2")
    return m


def _hat_elf():
    """Green elf hat with a red band and a golden bell on the curled tip."""
    m = M("head")
    m.box(-4.6, -9.0, -4.6, 9.2, 1.6, 9.2, sw=2)
    parent = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -9.0, 0), sw=0, name="hat")
    step = 2.4
    for k in range(5):
        w = 8.0 * (1 - k / 5.4)
        parent = m.cube((-w / 2, -step, -w / 2), (w, step, w), pivot=(0, 0 if k == 0 else -step, 0),
                        rot=(-30 if k >= 3 else -8 if k == 2 else 0, 0, 0), parent=parent, sw=0, name=f"c{k}")
    bell = m.cube((-1, -0.5, -1), (2, 2, 2), pivot=(0, -step, 0), parent=parent, sw=4, glow=True, name="bell")
    m.anim("sway", [14, 0.16], "bell")
    m.anim("sway", [5, 0.09], "c3")
    return m


def _hat_star_topper():
    """A glowing Christmas-tree star floating above your head, turning slowly."""
    m = M("head")
    s = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -13, 0), sw=0, name="star")
    m.cube((-3.5, -0.9, -0.5), (7, 1.8, 1), parent=s, sw=0, glow=True)
    m.cube((-0.9, -3.5, -0.5), (1.8, 7, 1), parent=s, sw=0, glow=True)
    m.cube((-2.5, -0.7, -0.45), (5, 1.4, 0.9), rot=(0, 0, 45), parent=s, sw=2, glow=True)
    m.cube((-2.5, -0.7, -0.45), (5, 1.4, 0.9), rot=(0, 0, -45), parent=s, sw=2, glow=True)
    m.cube((-1.3, -1.3, -0.7), (2.6, 2.6, 1.4), parent=s, sw=2, glow=True)
    m.anim("spin", [2, 1], "star")
    m.anim("bob", [1.2, 0.07], "star")
    m.anim("pulse", [0.75, 1.0, 0.2], "star")
    return m


def _hat_candle_crown():
    """A golden crown of five candles with flickering flames."""
    m = M("head")
    m.box(-4.6, -9.6, -4.6, 9.2, 1.8, 9.2, sw=0, inflate=0.05)
    for k, (x, z) in enumerate(((-3, -3), (3, -3), (0, -3.6), (-3, 3), (3, 3))):
        m.box(x - 0.6, -13.6, z - 0.6, 1.2, 4, 1.2, sw=2)
        f = m.cube((-0.4, -1.4, -0.4), (0.8, 1.4, 0.8), pivot=(x, -13.6, z), sw=4, glow=True, name=f"f{k}")
        m.anim("pulse", [0.6, 1.0, 0.5 + k * 0.13], f)
    return m


def _hat_ornament():
    """A big shiny Christmas bauble sitting on your head, with a golden cap and loop."""
    m = M("head")
    b = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -8, 0), rot=(0, 0, 8), sw=0, name="ball")
    for w, h, y in ((4, 1, -1), (6, 1.2, -2.2), (7, 3, -5.2), (6, 1.2, -6.4), (4, 1, -7.4)):
        m.cube((-w / 2, y, -w / 2), (w, h, w), parent=b, sw=0)
    m.cube((-3.55, -4.6, -3.55), (7.1, 1, 7.1), parent=b, sw=4)
    m.cube((-1.2, -8.6, -1.2), (2.4, 1.2, 2.4), parent=b, sw=4)
    m.cube((-0.8, -9.8, -0.2), (1.6, 1.2, 0.4), parent=b, sw=4)
    m.anim("sway", [5, 0.06], "ball")
    return m


def _hat_snowflake_halo():
    """A turning snowflake of ice floating flat over your head."""
    m = M("head")
    s = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -11, 0), sw=0, name="flake")
    for a in (0, 60, 120):
        arm = m.cube((-5.5, -0.3, -0.5), (11, 0.6, 1), rot=(0, a, 0), parent=s, sw=0, glow=True)
        for side in (-1, 1):
            m.cube((-1.2, -0.25, -0.35), (2.4, 0.5, 0.7), pivot=(side * 3.6, 0, 0), rot=(0, 45, 0), parent=arm, sw=2, glow=True)
    m.anim("spin", [3, 1], "flake")
    m.anim("bob", [0.8, 0.06], "flake")
    return m


def _hat_present():
    """A wrapped present worn as a hat: red box, gold ribbon and a big bow."""
    m = M("head")
    m.box(-4.4, -13, -4.4, 8.8, 5, 8.8, sw=0)
    m.box(-0.8, -13.05, -4.5, 1.6, 5.1, 9, sw=4)
    m.box(-4.5, -13.05, -0.8, 9, 5.1, 1.6, sw=4)
    for ex in (-1, 1):
        m.cube((-1.6, -2, -0.6), (3.2, 2, 1.2), pivot=(ex * 1.7, -13, 0), rot=(0, 0, ex * -30), sw=4)
    m.box(-0.8, -14.2, -0.8, 1.6, 1.4, 1.6, sw=4)
    return m


def _hat_reindeer():
    """A brown knitted cap with reindeer antlers and ears."""
    m = M("head")
    m.box(-4.5, -9.6, -4.5, 9, 2.4, 9, sw=0, inflate=0.1)
    for ex in (-1, 1):
        a = m.cube((-0.5, -5, -0.5), (1, 5, 1), pivot=(ex * 2.6, -9.4, 0), rot=(0, 0, ex * 22), sw=2, name=f"a{ex}")
        m.cube((-0.4, -3, -0.4), (0.8, 3, 0.8), pivot=(0, -2.4, 0), rot=(0, 0, -ex * 48), parent=a, sw=2)
        m.cube((-0.4, -2.4, -0.4), (0.8, 2.4, 0.8), pivot=(0, -4.5, 0), rot=(0, 0, ex * 38), parent=a, sw=2)
        e = m.cube((-1.6 if ex > 0 else -1.2, -0.6, -0.4), (2.8, 1.2, 0.8), pivot=(ex * 4.6, -8.4, 0.4), rot=(0, 0, ex * -20), sw=0, name=f"e{ex}")
        m.anim("sway", [ex * 7, 0.08], e)
    return m


def _pack_gift_sack():
    """Santa's sack over your shoulder, tied at the top, presents peeking out."""
    m = M("back")
    m.box(-4.5, 1, 0, 9, 10, 5.5, sw=0, inflate=0.2)
    m.box(-2, -0.6, 1.2, 4, 1.8, 3, sw=2)
    for x, y, w, sw in ((-3.2, -2.6, 3, 4), (0.6, -3.4, 2.6, 6)):
        m.box(x, y, 1.6, w, w, w * 0.8, sw=sw)
    m.box(-0.4, 0, -0.3, 0.8, 11, 0.3, sw=2)
    return m


def _pack_xmas_tree():
    """A little Christmas tree on your back with blinking lights and a star."""
    m = M("back")
    m.box(-0.8, 9, 0.3, 1.6, 3, 1.6, sw=2)
    for k, (w, y) in enumerate(((9, 6), (7, 3), (5, 0), (3, -2.5))):
        m.box(-w / 2, y, 1.1 - w / 4 + 0.6, w, 3, w / 2 + 0.4, sw=0)
    for k, (x, y) in enumerate(((-3, 7), (2.6, 7.5), (-1.8, 4.2), (2, 3.6), (-0.6, 1.2), (1.2, -1.2), (-3.8, 8.4))):
        lamp = m.cube((-0.45, -0.45, -0.45), (0.9, 0.9, 0.9), pivot=(x, y, 0.4), sw=(4, 6)[k % 2], glow=True, name=f"l{k}")
        m.anim("pulse", [0.3, 1.0, 0.35 + k * 0.11], lamp)
    star = m.cube((-1, -1, -0.4), (2, 2, 0.8), pivot=(0, -3.6, 1.1), rot=(0, 0, 45), sw=4, glow=True, name="star")
    m.anim("pulse", [0.7, 1.0, 0.2], star)
    return m


def _pack_candy_canes():
    """Two big crossed candy canes."""
    m = M("back")
    for ex in (-1, 1):
        c = m.cube((-0.8, -12, -0.8), (1.6, 13, 1.6), pivot=(0, 10, 1.2), rot=(0, 0, ex * 24), sw=0, name=f"c{ex}")
        m.cube((-0.8, -0.8, -0.8), (3.2, 1.6, 1.6) if ex > 0 else (3.2, 1.6, 1.6), pivot=(0 if ex > 0 else -2.4, -12, 0), parent=c, sw=0)
        m.cube((-0.8, 0, -0.8), (1.6, 2.4, 1.6), pivot=(2.4 if ex > 0 else -2.4, -12, 0), parent=c, sw=0)
    return m


def _pack_snowglobe():
    """A snow globe on your back: a tiny tree inside a glass ball on a wooden stand, snow drifting."""
    m = M("back")
    m.box(-3.5, 8, 0.5, 7, 2.4, 5, sw=2)
    m.box(-3.6, 0.6, 0.3, 7.2, 7.4, 5.4, sw=0)
    m.box(-0.6, 5, 2.4, 1.2, 3, 1.2, sw=4)
    m.box(-1.8, 3, 1.8, 3.6, 2.4, 2.4, sw=4)
    for k in range(5):
        f = m.cube((-0.3, -0.3, -0.3), (0.6, 0.6, 0.6), pivot=(-2.4 + k * 1.2, 2 + (k % 2), 3), sw=6, glow=True, name=f"s{k}")
        m.anim("bob", [2.5, 0.06 + k * 0.02], f)
    return m


def _pet_reindeer():
    m = critter(body=(4, 4, 6), head=(3.5, 3.5, 4), ears="pointy", tail="puff", ear_sw=0)()
    for ex in (-1, 1):
        a = m.cube((-0.35, -3, -0.35), (0.7, 3, 0.7), pivot=(ex * 1, -1.75, 0.5), rot=(0, 0, ex * 20), parent="head", sw=2)
        m.cube((-0.3, -1.8, -0.3), (0.6, 1.8, 0.6), pivot=(0, -1.6, 0), rot=(0, 0, -ex * 50), parent=a, sw=2)
    m.cube((-0.6, -0.6, -0.6), (1.2, 1.2, 1.2), pivot=(0, 0.6, -2.1), parent="head", sw=4, glow=True)
    return m


def _pet_gingerbread():
    """A gingerbread man with white icing buttons and a smile, hopping along."""
    m = M("shoulder")
    m.box(-2, -1.5, -0.6, 4, 4, 1.2, sw=0)
    h = m.cube((-1.6, -3, -0.6), (3.2, 3, 1.2), pivot=(0, -1.5, 0), sw=0, name="head")
    for ex in (-1, 1):
        m.cube((-0.3, -0.3, -0.1), (0.6, 0.6, 0.2), pivot=(ex * 0.7, -1.9, -0.65), parent=h, sw=6)
        arm = m.cube((0 if ex > 0 else -2, -0.6, -0.5), (2, 1.2, 1), pivot=(ex * 2, -0.8, 0), rot=(0, 0, ex * -25), sw=0, name=f"arm{ex}")
        m.anim("sway", [ex * 20, 0.2], arm)
        m.box(ex * 1 - 0.7, 2.5, -0.5, 1.4, 2.4, 1, sw=0)
    m.cube((-0.8, -0.2, -0.1), (1.6, 0.4, 0.2), pivot=(0, -0.8, -0.65), parent=h, sw=2)
    for y in (-0.6, 0.6):
        m.box(-0.3, y, -0.75, 0.6, 0.6, 0.2, sw=2)
    m.anim("bob", [1.6, 0.2])
    m.anim("follow", [8])
    return m


def _pet_present():
    """A little present with eyes that bounces after you; the lid hops when it lands."""
    m = M("shoulder")
    m.box(-2.2, -1.5, -2.2, 4.4, 3.6, 4.4, sw=0)
    lid = m.cube((-2.5, -1, -2.5), (5, 1, 5), pivot=(0, -1.5, 0), sw=0, name="lid")
    m.cube((-0.5, -0.05, -2.55), (1, 1.1, 5.1), parent=lid, sw=4)
    for ex in (-1, 1):
        m.cube((-1.2, -1.4, -0.4), (2.4, 1.4, 0.8), pivot=(ex * 0.9, -1, 0), rot=(0, 0, ex * -28), parent=lid, sw=4)
        m.box(ex * 0.9 - 0.4, -0.4, -2.35, 0.8, 0.8, 0.2, sw=6)
    m.box(-0.5, -1.5, -2.3, 1, 3.6, 4.6, sw=4)
    m.anim("bob", [0.6, 0.4], "lid")
    m.anim("bob", [1.8, 0.2])
    m.anim("follow", [8])
    return m


def _pet_ornament():
    """A glowing Christmas bauble that floats beside you and turns."""
    m = M("shoulder")
    b = m.cube((0, 0, 0), (0.01, 0.01, 0.01), sw=0, name="ball")
    for w, h, y in ((2.4, 0.8, 1.6), (3.6, 0.8, 0.8), (4.2, 1.6, -0.8), (3.6, 0.8, -1.6), (2.4, 0.8, -2.4)):
        m.cube((-w / 2, y, -w / 2), (w, h, w), parent=b, sw=0, glow=True)
    m.cube((-2.15, -0.4, -2.15), (4.3, 0.8, 4.3), parent=b, sw=2, glow=True)
    m.cube((-0.7, -3.2, -0.7), (1.4, 0.8, 1.4), parent=b, sw=4)
    m.anim("spin", [2, 1], "ball")
    m.anim("bob", [1.2, 0.1])
    m.anim("follow", [8])
    return m


def _pet_polar_bear():
    return critter(body=(6, 5, 7), head=(4.5, 4, 4), ears="round", bob=(0.8, 0.1))()


def _pet_robin():
    return critter(body=(4, 4, 4), head=(3, 3, 3), legs=False, wings="bird", tail="puff")()


def _boots_ice_skates():
    m = M("legs")
    boot_shell(m, top=7, sw=0, sole_sw=2)
    m.box(-0.3, 12, -3, 0.6, 1.4, 6, sw=4)
    m.box(-0.3, 12.8, -3.6, 0.6, 0.6, 0.8, sw=4)
    return m


def _boots_elf():
    m = M("legs")
    boot_shell(m, top=8, sw=0, sole_sw=2)
    toe = m.cube((-1, -0.8, -3), (2, 1.6, 3), pivot=(0, 11, -2), rot=(30, 0, 0), sw=0, name="toe")
    bell = m.cube((-0.6, -0.6, -0.6), (1.2, 1.2, 1.2), pivot=(0, -1.2, -3), parent=toe, sw=4, glow=True, name="bell")
    m.anim("sway", [10, 0.2], bell)
    m.box(-2.1, 7.6, -2.1, 4.2, 1, 4.2, sw=2, inflate=0.35)
    return m


def _boots_snowshoes():
    m = M("legs")
    boot_shell(m, top=8, sw=0, sole_sw=2)
    m.box(-3, 12, -4, 6, 0.5, 8, sw=4)
    for z in (-2.5, 0, 2.5):
        m.box(-3, 11.95, z - 0.2, 6, 0.6, 0.4, sw=2)
    return m


def _face_red_nose():
    """A round glowing red nose."""
    m = M("head")
    n = m.cube((-1, -1, -1.2), (2, 2, 1.4), pivot=(0, -3.4, -4.1), sw=0, glow=True, name="nose")
    m.anim("pulse", [0.7, 1.0, 0.18], n)
    return m


def _face_santa_beard():
    """A big fluffy white beard and moustache."""
    m = M("head")
    m.box(-4.4, -3, -4.8, 8.8, 3.4, 1.2, sw=0, inflate=0.1)
    m.box(-3.6, 0.4, -5.0, 7.2, 2.6, 1.4, sw=0)
    m.box(-2.4, 3.0, -4.9, 4.8, 1.8, 1.2, sw=0)
    for ex in (-1, 1):
        m.cube((-1.6 if ex > 0 else -1.6, -0.6, -0.5), (3.2, 1.2, 1), pivot=(ex * 1.7, -3.2, -5.2), rot=(0, 0, ex * -12), sw=2)
    return m


WONDER = {
    "hat_santa": (_hat_santa, pal("D8202A", "F6F6F6", "D8202A")),
    "hat_elf": (_hat_elf, pal("2E9A4A", "D8202A", "FFD24A")),
    "hat_star_topper": (_hat_star_topper, [("glow", "FFD23A"), ("glow", "FFD23A"), ("glow", "FFF4B0"), ("glow", "FFF4B0")]),
    "hat_candle_crown": (_hat_candle_crown, [("sparkle", "E8B43A", "FFF4C2"), ("sparkle", "E8B43A", "FFF4C2"), ("noise", "F6F1E4"), ("noise", "F6F1E4"), ("glow", "FFB43A"), ("glow", "FFB43A")]),
    "hat_ornament": (_hat_ornament, [("glow", "D8202A"), ("glow", "D8202A"), ("glow", "D8202A"), ("glow", "D8202A"), ("sparkle", "E8B43A", "FFF4C2"), ("sparkle", "E8B43A", "FFF4C2")]),
    "hat_snowflake_halo": (_hat_snowflake_halo, [("glow", "BFEFFF"), ("glow", "BFEFFF"), ("glow", "FFFFFF"), ("glow", "FFFFFF")]),
    "hat_present": (_hat_present, [("noise", "D8202A"), ("noise", "D8202A"), ("noise", "D8202A"), ("noise", "D8202A"), ("sparkle", "E8B43A", "FFF4C2"), ("sparkle", "E8B43A", "FFF4C2")]),
    "hat_reindeer": (_hat_reindeer, [("knit", "7A4A2A", "8A5A34"), ("knit", "7A4A2A", "8A5A34"), ("noise", "D8C49A"), ("noise", "D8C49A")]),
    "pack_gift_sack": (_pack_gift_sack, [("noise", "B8202A"), ("noise", "B8202A"), ("noise", "E8C88A"), ("noise", "E8C88A"), ("stripes", "2E9A4A", "FFD24A"), ("stripes", "2E9A4A", "FFD24A"), ("dots", "3A7AFF", "FFFFFF"), ("dots", "3A7AFF", "FFFFFF")]),
    "pack_xmas_tree": (_pack_xmas_tree, [("noise", "1F7A3A"), ("noise", "1F7A3A"), ("noise", "6A4428"), ("noise", "6A4428"), ("glow", "FFD23A"), ("glow", "FFD23A"), ("glow", "FF3A4A"), ("glow", "FF3A4A")]),
    "pack_candy_canes": (_pack_candy_canes, [("stripes", "E8202A", "FFFFFF"), ("stripes", "E8202A", "FFFFFF")]),
    "pack_snowglobe": (_pack_snowglobe, [("clear", "D8F2FF", 90), ("clear", "D8F2FF", 90), ("noise", "6A4428"), ("noise", "6A4428"), ("noise", "1F7A3A"), ("noise", "1F7A3A"), ("glow", "FFFFFF"), ("glow", "FFFFFF")]),
    "wings_snowflake": (wings(wing_shards, sws=[0, 2], count=6, length=11), [("glow", "CFF4FF"), ("glow", "CFF4FF"), ("glow", "FFFFFF"), ("glow", "FFFFFF")]),
    "wings_tinsel": (wings(wing_feather, base_sw=0, tip_sw=2, rows=5, span=12), [("sparkle", "D8202A", "FFD24A"), ("sparkle", "D8202A", "FFD24A"), ("sparkle", "E8B43A", "FFFFFF"), ("sparkle", "E8B43A", "FFFFFF")]),
    "pet_reindeer": (_pet_reindeer, pal("8A5A34", "D8C49A", "C8A878", "FF2A2A") + [("noise", "1A1A1A")]),
    "pet_gingerbread": (_pet_gingerbread, pal("B8723A", "FFFFFF", "B8723A", "1A1A1A")),
    "pet_present": (_pet_present, [("noise", "2E9A4A"), ("noise", "2E9A4A"), ("noise", "2E9A4A"), ("noise", "2E9A4A"), ("noise", "D8202A"), ("noise", "D8202A"), ("noise", "1A1A1A"), ("noise", "1A1A1A")]),
    "pet_ornament": (_pet_ornament, [("glow", "3A7AFF"), ("glow", "3A7AFF"), ("glow", "FFFFFF"), ("glow", "FFFFFF"), ("sparkle", "E8B43A", "FFF4C2"), ("sparkle", "E8B43A", "FFF4C2")]),
    "pet_polar_bear": (_pet_polar_bear, pal("F4F6FA", "F4F6FA", "DADDE6", "1A1A1A")),
    "pet_robin": (_pet_robin, pal("7A5A3A", "E8502A", "7A5A3A", "1A1A1A") + [("noise", "6A4A2A")]),
    "aura_snowfall": (orbit_aura("plus", 10, 9, 6, 0.02, bob=[9, 0.05], spin=[3, 2], size=0.7), [("glow", "F4FAFF"), ("glow", "F4FAFF")]),
    "aura_xmas_lights": (orbit_aura("cube", 12, 8, 10, 0.03, bob=[1, 0.1], size=0.9), [("check", "FF3A4A", "3AFF7A"), ("check", "FFD23A", "3A7AFF")]),
    "aura_gifts": (orbit_aura("cube", 5, 9, 14, 0.025, bob=[2, 0.08], spin=[3, 1], size=1.8), [("stripes", "D8202A", "FFD24A"), ("stripes", "2E9A4A", "FFFFFF")]),
    "aura_candy_canes": (orbit_aura("flat", 6, 9, 8, 0.04, bob=[3, 0.09], spin=[5, 2], size=1.4), [("stripes", "E8202A", "FFFFFF"), ("stripes", "E8202A", "FFFFFF")]),
    "aura_northern_lights": (orbit_aura("petal", 8, 10, 2, 0.015, bob=[2, 0.04], size=2.2), [("clear", "3AFFB0", 150), ("clear", "8A6BFF", 150)]),
    "boots_ice_skates": (_boots_ice_skates, pal("F4F4F6", "3A3A40", "C8D2DC")),
    "boots_elf": (_boots_elf, pal("2E9A4A", "D8202A", "FFD24A")),
    "boots_snowshoes": (_boots_snowshoes, pal("6A4428", "3A2A1A", "C8A878")),
    "face_red_nose": (_face_red_nose, [("glow", "FF2A2A"), ("glow", "FF2A2A")]),
    "face_santa_beard": (_face_santa_beard, pal("F6F6F6", "E8E8EC")),
}
for _id, (_b, _t) in WONDER.items():
    item(_id, _b, _t)

# 1.0.46 Legends collection lives in its own file
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "legends.py"), encoding="utf-8").read())
# 1.0.47: Mythic Realms, Neon Future, Wild Nature, Sweet Party
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "collections_1047.py"), encoding="utf-8").read())


def main():
    with open(CATALOG, encoding="utf-8") as f:
        catalog = json.load(f)
    wanted = [i for i in catalog + WINTER if i["slot"] in ("hat", "aura", "boots", "back", "face", "pet")]
    for i in wanted:
        ed = edition(i["id"]) if i["id"] not in BUILD else None
        if ed:
            item(i["id"], BUILD[ed[0]], themed(TEX[ed[0]], ed[1]))
    missing = [i["id"] for i in wanted if i["id"] not in BUILD]
    if missing:
        raise SystemExit(f"no builder for: {missing}")
    os.makedirs(os.path.join(ASSETS, "cosmetics"), exist_ok=True)
    os.makedirs(os.path.join(ASSETS, "textures", "cosmetics"), exist_ok=True)
    for i in wanted:
        m = BUILD[i["id"]]()
        with open(os.path.join(ASSETS, "cosmetics", i["id"] + ".json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(m.json(i["id"], i["slot"]), f, separators=(",", ":"))
        tex(i["id"], TEX[i["id"]]).save(os.path.join(ASSETS, "textures", "cosmetics", i["id"] + ".png"))
    print(f"made {len(wanted)} models and textures")


if __name__ == "__main__":
    main()
