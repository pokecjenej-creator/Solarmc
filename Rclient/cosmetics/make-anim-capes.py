"""Solar Client store capes made in Python: animated ones (8 frames, the mod shows one every 125 ms, a 1 second loop)
and the static ones added in 1.0.20 (older static capes come from make-capes.ps1).
    python make-anim-capes.py
  capes/<id>_<n>.png  -> mod (assets/rclient/textures/capes/), 64x32 vanilla cape layout, elytra included
  previews/<id>.png   -> launcher store / wardrobe and website (frame 0 of the front, x12)
Same layout as make-capes.ps1: front face 10x16 at (1,1), back face mirrored and darker at (12,1), elytra at x22..45.
"""
import math
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
FRAMES = 8


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def hexc(s):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16))


def h(x, y, seed=0):
    """Deterministic 0..1 hash noise."""
    n = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n & 0xFFFF) / 0xFFFF


def plasma(fx, fy, f):
    t = f / FRAMES * 2 * math.pi
    v = math.sin(fx * 0.8 + t) + math.sin(fy * 0.5 - t) + math.sin((fx + fy) * 0.45 + 2 * t)
    v = (v + 3) / 6
    deep, purple, cyan, white = hexc("120428"), hexc("8B2BE2"), hexc("2FD8FF"), hexc("E8FBFF")
    if v < 0.4:
        return mix(deep, purple, v / 0.4)
    if v < 0.8:
        return mix(purple, cyan, (v - 0.4) / 0.4)
    return mix(cyan, white, (v - 0.8) / 0.2)


def pulse(fx, fy, f):
    t = f / FRAMES
    cx, cy = 4.5, 6.5
    dx, dy = fx - cx, fy - cy
    d = math.hypot(dx, dy)
    r = 2.3 + 0.7 * math.sin(t * 2 * math.pi)
    if d <= r * 0.55:
        return hexc("FFFBE0")
    if d <= r:
        return mix(hexc("FFFBE0"), hexc("FFC400"), (d - r * 0.55) / (r * 0.45))
    ang = math.degrees(math.atan2(dy, dx)) + t * 45      # rays turn 45 degrees per loop
    ray = int((ang + 360) / 22.5) % 2 == 0 and d <= r + 5.5
    base = mix(hexc("5A1E00"), hexc("1A0800"), (d - r) / 9)
    if ray:
        return mix(hexc("FF9A1A"), base, (d - r) / 6.5)
    return base


def rain(fx, fy, f):
    # each column has a falling head moving 2 rows per frame (loops after 8 frames) and a fading trail
    offset = int(h(fx, 7, 3) * 16)
    trail = 4 + int(h(fx, 9, 5) * 5)
    head = (offset + f * 2) % 16
    dist = (head - fy) % 16
    if dist == 0:
        return hexc("D8FFE0")
    if dist <= trail:
        glyph = h(fx, fy, f // 2) > 0.35
        c = mix(hexc("2BFF6A"), hexc("02140A"), dist / (trail + 1))
        return c if glyph else mix(c, hexc("02140A"), 0.5)
    return hexc("020C06") if h(fx, fy, 11) > 0.1 else hexc("06301A")


def inferno(fx, fy, f):
    # heat noise scrolling upwards 2 rows per frame (period 16 rows, so the loop is seamless)
    yy = (fy + f * 2) % 16
    n = (h(fx, yy, 1) * 0.5 + h(fx // 2, yy // 2, 2) * 0.5)
    heat = (fy / 15.0) * 1.15 + (n - 0.5) * 0.55
    if heat < 0.35:
        return mix(hexc("0A0302"), hexc("3A0805"), heat / 0.35)
    if heat < 0.65:
        return mix(hexc("8A1208"), hexc("FF4A12"), (heat - 0.35) / 0.3)
    if heat < 0.9:
        return mix(hexc("FF4A12"), hexc("FFB43A"), (heat - 0.65) / 0.25)
    return mix(hexc("FFB43A"), hexc("FFF3B0"), (heat - 0.9) / 0.2)


def aurora_flow(fx, fy, f):
    # green-to-violet curtains whose centre line waves sideways; a few fixed stars
    t = f / FRAMES * 2 * math.pi
    sky = mix(hexc("040A18"), hexc("0C1A30"), fy / 15)
    if h(fx, fy, 21) > 0.93 and fy < 9:
        sky = hexc("D8E8FF")
    centre = 6.5 + 2.2 * math.sin(fx * 0.75 + t) + 0.8 * math.sin(fx * 1.9 - t)
    d = fy - centre
    if -5.5 < d < 2.5:
        k = 1 - abs(d + 1.5) / 4.0
        k *= 0.75 + 0.25 * math.sin(fx * 2.3 + t * 2)
        top = mix(hexc("3AFF9A"), hexc("B05AFF"), max(0.0, -d - 1) / 4.5)
        return mix(sky, top, max(0.0, min(1.0, k * 1.4)))
    return sky


def galaxy_spin(fx, fy, f):
    t = f / FRAMES * 2 * math.pi
    cx, cy = 4.5, 7.5
    dx, dy = fx - cx, (fy - cy) * 0.8
    r = math.hypot(dx, dy)
    ang = math.atan2(dy, dx)
    base = mix(hexc("0A0418"), hexc("02010A"), min(1.0, r / 9))
    if h(fx, fy, 33) > 0.9:
        base = mix(base, hexc("FFFFFF"), 0.7)
    if r < 1.2:
        return hexc("FFF6E0")
    arm = math.cos(2 * ang - r * 1.1 + t)        # two arms, turning once per loop
    if arm > 0.35:
        k = (arm - 0.35) / 0.65 * max(0.0, 1 - r / 9)
        c = mix(hexc("FFD27A"), mix(hexc("F07AD8"), hexc("6A5AFF"), min(1.0, r / 7)), min(1.0, r / 3.5))
        return mix(base, c, min(1.0, k * 1.6))
    return base


def ocean_waves(fx, fy, f):
    t = f / FRAMES * 2 * math.pi
    if fy < 5:                                    # sunset sky with the sun on the horizon
        sky = mix(hexc("FF7A3A"), hexc("FFC86A"), fy / 4)
        if math.hypot(fx - 6.5, fy - 4.6) < 2.0:
            return hexc("FFF0B0")
        return sky
    depth = (fy - 5) / 10
    wave = math.sin(fx * 0.9 - t + fy * 0.7) + 0.5 * math.sin(fx * 1.7 + t * 2 - fy)
    c = mix(hexc("2A8CD8"), hexc("0A2A5A"), depth)
    if wave > 1.05:
        return mix(c, hexc("F4FCFF"), 0.85)       # foam
    if wave > 0.6:
        return mix(c, hexc("7AD0FF"), 0.5)
    if fy == 5:
        return hexc("FFB46A")                     # sun glitter on the horizon
    return c


DESIGNS = {"anim_plasma": plasma, "anim_pulse": pulse, "anim_rain": rain, "anim_inferno": inferno,
           "anim_aurora": aurora_flow, "anim_galaxy": galaxy_spin, "anim_waves": ocean_waves}


# ---------------------------------------------------------------- static capes (one frame, f is always 0)

def thunder(fx, fy, f):
    bolt = {(6, 3), (5, 4), (5, 5), (4, 6), (4, 7), (5, 7), (6, 7), (5, 8), (5, 9), (4, 10), (4, 11), (3, 12), (3, 13)}
    if (fx, fy) in bolt:
        return hexc("FFF6B0") if fy in (7, 8) else hexc("FFE04A")
    near = any((fx + dx, fy + dy) in bolt for dx, dy in ((-1, 0), (1, 0)))
    c = mix(hexc("161B2A"), hexc("26304C"), fy / 15)
    if fy < 4 or (fy == 4 and h(fx, 4, 4) > 0.5):  # clouds
        c = mix(hexc("3A4460"), hexc("5A6680"), h(fx, fy, 4))
    return mix(c, hexc("FFE04A"), 0.14) if near else c


def forest(fx, fy, f):
    sky = mix(hexc("081428"), hexc("1A3A5A"), fy / 13)
    if (fx, fy) in {(7, 2), (8, 2), (7, 3), (8, 3)}:
        return hexc("FFF4C8")                     # moon
    if fy < 6 and h(fx, fy, 8) > 0.92:
        return hexc("CFE8FF")
    trees = [(1, 7), (5, 5), (8, 8)]              # x of the trunk, top row
    for tx, top in trees:
        if fy >= top:
            half = (fy - top) // 2
            if abs(fx - tx) <= half and fy <= 13:
                return hexc("1E6A34") if (fx + fy) % 3 else hexc("2A8A44")
            if fx == tx and fy > 13:
                return hexc("2A1A10")
    if fy >= 14:
        return hexc("0E2A16")
    return sky


def royal(fx, fy, f):
    if fx in (0, 9) or fy in (0, 15):
        return hexc("F2C23A") if (fx + fy) % 2 else hexc("D8A02A")
    crown = ["#..#..#", "##.#.##", "#######", "#######"]
    if 5 <= fy <= 8 and 1 <= fx <= 7:
        if crown[fy - 5][fx - 1] == "#":
            return hexc("4A8CFF") if (fx, fy) == (4, 7) else hexc("F2C23A")
    if fy == 10 and 2 <= fx <= 7:
        return hexc("D8A02A")
    return mix(hexc("8A0E1E"), hexc("5A0A14"), h(fx, fy, 6) * 0.6 + fy / 40)


def checker(fx, fy, f):
    if 7 <= fy <= 8:
        return hexc("E0302A")
    on = ((fx // 2) + (fy // 2)) % 2 == 0
    return hexc("F4F4F4") if on else hexc("141418")


def honey(fx, fy, f):
    row = fy // 3
    off = (row % 2) * 2
    if fy % 3 == 0 or (fx + off) % 4 == 0:
        return hexc("B8700E")                     # cell walls
    c = mix(hexc("FFB42A"), hexc("F29A14"), h(fx, fy, 2))
    if (fx + off) % 4 == 1 and fy % 3 == 1:
        return mix(c, hexc("FFE89A"), 0.6)        # shine
    return c


STATIC = {"thunder": thunder, "forest": forest, "royal": royal, "checker": checker, "honey": honey}


def frame(paint, f):
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    px = img.load()
    for fy in range(16):
        for fx in range(10):
            c = paint(fx, fy, f)
            px[1 + fx, 1 + fy] = c + (255,)
            px[12 + (9 - fx), 1 + fy] = mix(c, (0, 0, 0), 0.35) + (255,)
        px[0, 1 + fy] = paint(0, fy, f) + (255,)
        px[11, 1 + fy] = paint(9, fy, f) + (255,)
    for fx in range(10):
        px[1 + fx, 0] = paint(fx, 0, f) + (255,)
        px[11 + fx, 0] = paint(fx, 15, f) + (255,)
    for ey in range(22):
        for ex in range(22, 46):
            fx = int((ex - 22) % 12 * 10 / 12)
            fy = int(ey * 16 / 22)
            px[ex, ey] = paint(fx, fy, f) + (255,)
    return img


def main():
    os.makedirs(os.path.join(HERE, "capes"), exist_ok=True)
    os.makedirs(os.path.join(HERE, "previews"), exist_ok=True)
    for cid, paint in DESIGNS.items():
        for f in range(FRAMES):
            img = frame(paint, f)
            img.save(os.path.join(HERE, "capes", f"{cid}_{f}.png"))
            if f == 0:
                # frame 0 also as <id>.png: the launcher's 3D wardrobe preview loads capes/<id>.png
                img.save(os.path.join(HERE, "capes", f"{cid}.png"))
                img.crop((1, 1, 11, 17)).resize((120, 192), Image.NEAREST).save(os.path.join(HERE, "previews", f"{cid}.png"))
    for cid, paint in STATIC.items():
        img = frame(paint, 0)
        img.save(os.path.join(HERE, "capes", f"{cid}.png"))
        img.crop((1, 1, 11, 17)).resize((120, 192), Image.NEAREST).save(os.path.join(HERE, "previews", f"{cid}.png"))
    print("made", len(DESIGNS), "animated capes x", FRAMES, "frames and", len(STATIC), "static capes")


if __name__ == "__main__":
    main()
