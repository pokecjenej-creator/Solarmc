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


# ---------------------------------------------------------------- 1.0.22 capes (10 x 16 front, fx 0..9, fy 0..15)

def sunrise(fx, fy, f):
    sky = mix(hexc("2A1A5A"), hexc("FF8A3A"), fy / 11)
    d = math.hypot(fx - 4.5, fy - 10)
    if d < 3 and fy <= 10:
        return mix(hexc("FFF4B0"), hexc("FFC83A"), d / 3)
    if fy >= 11:
        hill = 11 + int(1.5 * math.sin(fx * 0.8))
        return hexc("2A5A2A") if fy >= hill + 1 else hexc("3A7A34")
    return sky


def desert(fx, fy, f):
    if fy < 7:
        return mix(hexc("4AA8FF"), hexc("BFE6FF"), fy / 7)
    dune = 7 + int(1.6 * math.sin(fx * 0.7 + 1)) + (fy > 11) * 0
    if fy < dune:
        return hexc("BFE6FF")
    return mix(hexc("F2C46A"), hexc("C8903A"), (fy - 7) / 9 + 0.15 * math.sin(fx + fy))


def circuit(fx, fy, f):
    base = hexc("0E3A22")
    if (fx in (2, 7) and fy % 5 != 0) or (fy in (4, 11) and 2 <= fx <= 7):
        return hexc("3AE07A")
    if (fx, fy) in {(2, 4), (7, 11), (7, 4), (2, 11)}:
        return hexc("C8FFD8")
    if 4 <= fx <= 5 and 6 <= fy <= 9:
        return hexc("1A1A1A") if (fx + fy) % 2 else hexc("2A2A2A")
    return mix(base, hexc("124A2C"), h(fx, fy, 3) * 0.5)


def mountain(fx, fy, f):
    sky = mix(hexc("3A2A6A"), hexc("E8783A"), fy / 10)
    peak = abs(fx - 5) * 1.6 + 3
    if fy >= peak:
        if fy < peak + 2:
            return hexc("F4F8FF")
        return mix(hexc("4A4A6A"), hexc("2A2A44"), (fy - peak) / 8)
    peak2 = abs(fx - 1) * 1.4 + 7
    if fy >= peak2:
        return hexc("3A3A58")
    return sky


def coral(fx, fy, f):
    water = mix(hexc("1AA8D8"), hexc("0A4A8A"), fy / 15)
    if fy >= 10 and (fx % 3 == 1 or (fy >= 12 and fx % 3 == 0)):
        return [hexc("FF6A8A"), hexc("FFB43A"), hexc("C86AFF")][fx % 3]
    if fy >= 14:
        return hexc("E8D08A")
    if (fx, fy) in {(3, 4), (4, 4), (5, 4), (4, 3)}:
        return hexc("FFD23A")
    return water


def camo(fx, fy, f):
    v = h(fx // 2, fy // 2, 7)
    return [hexc("3A5A2A"), hexc("5A7A3A"), hexc("6A5A3A"), hexc("2A3A1A")][int(v * 3.99)]


def stripes(fx, fy, f):
    if fx in (3, 6):
        return hexc("F4F4F4")
    return mix(hexc("D8241A"), hexc("A8180E"), fy / 15)


def paw(fx, fy, f):
    base = hexc("F2E6D0")
    for (px, py) in ((2, 3), (7, 7), (3, 12)):
        if (fx, fy) in {(px, py), (px + 1, py), (px, py + 1), (px + 1, py + 1)}:
            return hexc("6A4A2A")
        if (fx, fy) in {(px - 1, py - 1), (px + 2, py - 1), (px, py - 2), (px + 1, py - 2)}:
            return hexc("6A4A2A")
    return base


def moon(fx, fy, f):
    sky = mix(hexc("0A0E2A"), hexc("1A2A5A"), fy / 15)
    d = math.hypot(fx - 5, fy - 6)
    d2 = math.hypot(fx - 6.5, fy - 5)
    if d < 3.5 and d2 >= 3:
        return hexc("FFF4C8")
    if h(fx, fy, 11) > 0.9:
        return hexc("CFE8FF")
    return sky


def blue_fire(fx, fy, f):
    t = fy / 15 + 0.25 * math.sin(fx * 1.3)
    if t < 0.35:
        return hexc("0A0E2A")
    return mix(hexc("8AE6FF"), hexc("1A3AD8"), 1 - (t - 0.35) / 0.65)


def maple(fx, fy, f):
    base = mix(hexc("F2E0B0"), hexc("E8C88A"), fy / 15)
    for (lx, ly, c) in ((2, 3, "D8241A"), (7, 6, "E8701A"), (3, 11, "B8180E"), (8, 13, "E8901A")):
        if abs(fx - lx) + abs(fy - ly) <= 1 or abs(fx - lx) == 1 and fy == ly - 1 or (fx == lx and fy == ly + 2):
            return hexc(c)
    return base


def pixel_art(fx, fy, f):
    heart = [".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."]
    if 4 <= fy <= 9 and 1 <= fx <= 7 and heart[fy - 4][fx - 1] == "#":
        return hexc("FF3A5A")
    if (fx, fy) in {(1, 1), (8, 2), (2, 13), (7, 14), (5, 11)}:
        return hexc("FFE04A")
    return hexc("1A1A3A")


def marble(fx, fy, f):
    v = math.sin(fx * 0.9 + fy * 0.5 + 3 * h(fx // 3, fy // 3, 5))
    if abs(v) < 0.12:
        return hexc("D8A83A")
    return mix(hexc("F8F8F4"), hexc("D8D8E0"), h(fx, fy, 9) * 0.6)


def glacier(fx, fy, f):
    c = mix(hexc("BFEFFF"), hexc("3A8AC8"), fy / 15)
    if (fx + fy * 2) % 7 == 0 or (fx * 3 - fy) % 9 == 0:
        return hexc("F4FCFF")
    return c


def dragon_scale(fx, fy, f):
    off = (fy // 2 % 2) * 1
    edge = (fx + off) % 2 == 0 and fy % 2 == 1
    base = mix(hexc("2A8A4A"), hexc("1A5A2A"), fy / 15)
    return mix(base, hexc("7AE0A0"), 0.5) if edge else base


def mushroom(fx, fy, f):
    dark = mix(hexc("0E1A1A"), hexc("1A2A3A"), fy / 15)
    for (mx, my, c) in ((2, 9, "3AF0C8"), (7, 11, "C83AFF"), (5, 5, "3AC8FF")):
        if fy == my and abs(fx - mx) <= 1 or fy == my - 1 and fx == mx:
            return hexc(c)
        if fx == mx and my < fy <= my + 2:
            return hexc("D8D8C8")
    if fy >= 14:
        return hexc("1A3A1A")
    return dark


def hearts(fx, fy, f):
    base = hexc("FFF4F8")
    for (hx, hy) in ((2, 2), (6, 6), (2, 10), (7, 13)):
        if (fx, fy) in {(hx, hy), (hx + 2, hy), (hx, hy + 1), (hx + 1, hy + 1), (hx + 2, hy + 1), (hx + 1, hy + 2)}:
            return hexc("FF6A9A")
    return base


def fireworks(fx, fy, f):
    sky = mix(hexc("05051A"), hexc("1A1A4A"), fy / 15)
    for n, (cx, cy, c) in enumerate(((3, 4, "FF5A8A"), (7, 8, "5AE8FF"), (4, 12, "FFE04A"))):
        age = (f + n * 3 + 3) % FRAMES
        r = age * 0.7
        d = math.hypot(fx - cx, fy - cy)
        if age > 0 and abs(d - r) < 0.6 and h(fx, fy, n) > 0.3:
            return mix(hexc(c), sky, age / FRAMES)
        if age == 0 and (fx, fy) == (cx, cy):
            return hexc("FFFFFF")
    return sky


def lava_lamp(fx, fy, f):
    t = f / FRAMES * 2 * math.pi
    v = 0
    for n in range(3):
        cy = 8 + 6 * math.sin(t + n * 2.1)
        cx = 2.5 + n * 2.5
        v += 2.2 / (0.5 + math.hypot(fx - cx, (fy - cy) * 0.8))
    if v > 1.6:
        return mix(hexc("FF8A2A"), hexc("FFE04A"), min(1, (v - 1.6)))
    return mix(hexc("8A0E5A"), hexc("3A0A3A"), fy / 15)


def storm(fx, fy, f):
    c = mix(hexc("1A1E2E"), hexc("2E3448"), fy / 15)
    if fy < 5 and h(fx, fy + f * 0, 13) > 0.4:
        c = mix(hexc("3A4058"), hexc("4A5068"), h(fx + f, fy, 2))
    if f in (0, 1):
        bolt = {(5, 4), (4, 5), (4, 6), (5, 7), (5, 8), (4, 9), (4, 10), (3, 11)}
        if (fx, fy) in bolt:
            return hexc("FFF6B0")
        return mix(c, hexc("8AA0D8"), 0.35 if f == 0 else 0.15)
    return c


def warp(fx, fy, f):
    t = f / FRAMES
    dx, dy = fx - 4.5, fy - 7.5
    ang = math.atan2(dy, dx)
    d = math.hypot(dx, dy)
    streak = h(int((ang + math.pi) * 4), 0, 17)
    pos = (d / 9 - t) % 1
    if streak > 0.6 and pos < 0.18:
        return mix(hexc("FFFFFF"), hexc("6AB4FF"), pos / 0.18)
    return mix(hexc("0A0A2A"), hexc("1A0A3A"), d / 9)


def rainbow(fx, fy, f):
    cols = ["FF5A5A", "FF9A3A", "FFE04A", "5AE85A", "3AC8FF", "8A5AFF"]
    i = (fy + f * 6 // FRAMES + int(math.sin(fx * 0.7) * 1.5)) % len(cols)
    return hexc(cols[i])


def winter(fx, fy, f):
    sky = mix(hexc("0A1A3A"), hexc("2A4A7A"), fy / 15)
    if fy >= 13:
        return hexc("F4F8FF")
    for n in range(6):
        sx = int(h(n, 0, 21) * 10)
        sy = (int(h(n, 1, 21) * 16) + f * 2) % 16
        if (fx, fy) == (sx, sy):
            return hexc("FFFFFF")
    return sky


def heartbeat(fx, fy, f):
    beat = 1.0 + 0.35 * max(0, math.sin(f / FRAMES * 4 * math.pi))
    x, y = (fx - 4.5) / (3.2 * beat), (7 - fy) / (3.2 * beat)
    inside = (x * x + y * y - 1) ** 3 - x * x * y ** 3 <= 0
    if inside:
        return mix(hexc("FF3A6A"), hexc("FFB4C8"), max(0, 0.6 - math.hypot(x + 0.3, y - 0.3)))
    return mix(hexc("2A0A1A"), hexc("4A0A2A"), fy / 15)


def swirl(fx, fy, f):
    t = f / FRAMES * 2 * math.pi
    dx, dy = fx - 4.5, fy - 7.5
    ang = math.atan2(dy, dx) + t
    d = math.hypot(dx, dy)
    v = math.sin(ang * 3 + d * 0.9)
    c = mix(hexc("2A0A5A"), hexc("B43AFF"), (v + 1) / 2)
    if d < 1.5:
        return hexc("F4D8FF")
    return mix(c, hexc("0A0A1A"), min(1, d / 11))


DESIGNS.update({"anim_fireworks": fireworks, "anim_lava_lamp": lava_lamp, "anim_storm": storm, "anim_warp": warp,
                "anim_rainbow": rainbow, "anim_winter": winter, "anim_heartbeat": heartbeat, "anim_swirl": swirl})
STATIC.update({"cape_sunrise": sunrise, "cape_desert": desert, "cape_circuit": circuit, "cape_mountain": mountain,
               "cape_coral": coral, "cape_camo": camo, "cape_stripes": stripes, "cape_paw": paw, "cape_moon": moon,
               "cape_blue_fire": blue_fire, "cape_maple": maple, "cape_pixel": pixel_art, "cape_marble": marble,
               "cape_glacier": glacier, "cape_dragon_scale": dragon_scale, "cape_mushroom": mushroom, "cape_hearts": hearts})


# ---------------------------------------------------------------- 1.0.45: the Winter Wonder capes and more

def _bg(fy, top, low):
    return mix(hexc(top), hexc(low), fy / 15)


def xmas_lights(fx, fy, f):
    base = _bg(fy, "0E3A22", "06200F")
    # three strings of lights sagging across the cape
    for row in (3, 8, 13):
        y = row + int(round(1.2 * math.sin(fx * 0.6)))
        if fy == y:
            k = (fx + row + f) % 4
            on = (fx + f // 2) % 2 == 0
            cols = ["FF3A4A", "FFD23A", "3AFF7A", "3A9AFF"]
            return hexc(cols[k]) if on else mix(hexc(cols[k]), base, 0.55)
        if fy == y - 1 and fx % 2 == 0:
            return hexc("1A1A1A")
    return base


def snow_night(fx, fy, f):
    c = _bg(fy, "0A0F2E", "26305E")
    if (fx - 7) ** 2 + (fy - 3) ** 2 <= 2.2:
        return hexc("F4F0D8")
    for k in range(7):
        sx = int(h(k, 3) * 10)
        sy = (int(h(k, 9) * 16) + f * 2) % 16
        if fx == sx and fy == sy:
            return hexc("FFFFFF")
    if fy >= 14:
        return hexc("E8F0FF")
    return c


def fireplace(fx, fy, f):
    if fy >= 12 or fx in (0, 9):
        brick = ((fx + (2 if fy % 2 else 0)) % 4 == 0) or fy % 2 == 0 and fx % 4 == 0
        return hexc("5A2418") if brick else hexc("A8442A")
    if fy < 3:
        return hexc("3A2A22")
    heat = (fy - 3) / 9 + 0.35 * math.sin(fx * 1.3 + f * 0.9) * h(fx, f) - 0.15
    if heat > 0.75:
        return hexc("FFE07A")
    if heat > 0.5:
        return hexc("FF9A2A")
    if heat > 0.3:
        return hexc("D8402A")
    return hexc("1A0E0A")


def tree_lights(fx, fy, f):
    c = _bg(fy, "101838", "1A2A50")
    half = (fy - 1) * 0.42
    if 2 <= fy <= 12 and abs(fx - 4.5) <= half:
        if (fx * 3 + fy * 5) % 7 == 0:
            cols = ["FF3A4A", "FFD23A", "3A9AFF", "FF7AE0"]
            k = (fx + fy + f) % 4
            return hexc(cols[k]) if (fx + fy + f) % 3 else hexc("FFFFFF")
        return hexc("1F7A3A") if (fx + fy) % 3 else hexc("2A9A4A")
    if fy == 1 and fx in (4, 5):
        return hexc("FFD23A") if f % 2 == 0 else hexc("FFF4B0")
    if 13 <= fy <= 14 and fx in (4, 5):
        return hexc("6A4428")
    return c


def shooting_star(fx, fy, f):
    c = _bg(fy, "060818", "1A1440")
    if h(fx, fy, 5) > 0.93:
        c = hexc("C8C8FF")
    hx, hy = (f * 1.6 + 4) % 13, (f * 1.2 + 4) % 10 + 1
    d = (fx - hx) + (fy - hy)
    if abs((fy - hy) - 0.75 * (fx - hx)) < 0.6 and -5 < d <= 0.5:
        return mix(hexc("FFFFFF"), c, min(1, -d / 5))
    return c


def matrix_rain(fx, fy, f):
    head = (int(h(fx, 1) * 16) + f * 2) % 20
    dist = head - fy
    if dist == 0:
        return hexc("D8FFD8")
    if 0 < dist < 7:
        return mix(hexc("3AFF5A"), hexc("021006"), dist / 7) if (fx + fy) % 2 == 0 or dist < 3 else hexc("0A3A12")
    return hexc("021006")


def bubbles(fx, fy, f):
    c = _bg(fy, "1A8ACF", "0A2A6A")
    for k in range(5):
        bx = 1 + int(h(k, 7) * 8)
        by = (int(h(k, 2) * 16) - f * 2) % 18
        if (fx - bx) ** 2 + (fy - by) ** 2 <= 1.2:
            return hexc("DFF6FF") if fx <= bx else hexc("9AD8FF")
    return c


def disco(fx, fy, f):
    cols = ["FF3AC8", "3AF0FF", "FFE03A", "7A3AFF", "3AFF8A"]
    k = (fx // 2 + fy // 2 * 3 + f) % 5
    lit = (fx // 2 + fy // 2 + f) % 3 == 0
    return hexc(cols[k]) if lit else mix(hexc(cols[k]), hexc("120820"), 0.7)


def candle(fx, fy, f):
    c = _bg(fy, "120A1A", "24121A")
    glow = max(0, 1 - ((fx - 4.5) ** 2 + (fy - 5) ** 2) / 22)
    c = mix(c, hexc("FF9A2A"), glow * (0.5 + 0.15 * math.sin(f * 1.7)))
    if 8 <= fy <= 15 and 3 <= fx <= 6:
        return hexc("F4EEDC") if fx != 6 else hexc("D8CFB8")
    sway = 1 if f % 4 in (1, 2) else 0
    if fy in (5, 6, 7) and fx in (4 + (sway if fy == 5 else 0), 5 + (sway if fy == 5 else 0) - (1 if fy == 5 else 0)):
        return hexc("FFE07A") if fy > 5 else hexc("FFF8D0")
    return c


def lighthouse(fx, fy, f):
    c = _bg(fy, "101A3A", "26305E")
    if fy >= 13:
        return hexc("1A3A6A") if (fx + f) % 3 else hexc("3A6A9A")
    angle = (f / 8) * 2 * math.pi
    bx, by = 5, 5
    dx, dy = fx - bx, fy - by
    if dx * math.sin(angle) - dy * 0 > 0 and abs(dy) < 1 + abs(dx) * 0.4 and math.cos(angle) * dx > 0:
        c = mix(c, hexc("FFF4B0"), 0.5)
    if 4 <= fx <= 5 and 6 <= fy <= 12:
        return hexc("F4F4F4") if (fy // 2) % 2 else hexc("D8202A")
    if 4 <= fx <= 5 and fy == 5:
        return hexc("FFE07A")
    return c


def xmas_tree(fx, fy, f):
    c = _bg(fy, "0A1838", "203058")
    if fy == 1 and fx in (4, 5):
        return hexc("FFD23A")
    half = (fy - 1) * 0.42
    if 2 <= fy <= 12 and abs(fx - 4.5) <= half:
        if (fx * 7 + fy * 3) % 9 == 0:
            return hexc("D8202A")
        if (fx * 5 + fy) % 11 == 0:
            return hexc("FFD23A")
        return hexc("1F7A3A")
    if 13 <= fy <= 14 and fx in (4, 5):
        return hexc("6A4428")
    if fy == 15:
        return hexc("F4F8FF")
    return hexc("FFFFFF") if h(fx, fy, 3) > 0.94 else c


def gingerbread(fx, fy, f):
    c = hexc("F4E6CC")
    body = abs(fx - 4.5) <= 1.6 and 3 <= fy <= 10 or (fx - 4.5) ** 2 + (fy - 2.5) ** 2 <= 3.2
    arms = 5 <= fy <= 6 and 1 <= fx <= 8
    legs = 10 <= fy <= 13 and fx in (2, 3, 6, 7)
    if body or arms or legs:
        if fy in (6, 8) and fx in (4, 5) or fy == 2 and fx in (3, 6):
            return hexc("FFFFFF")
        return hexc("B8723A")
    return c if (fx + fy) % 4 else hexc("E8D4B0")


def candy_cane(fx, fy, f):
    return hexc("E8202A") if ((fx + fy) // 2) % 2 == 0 else hexc("FFFFFF")


def present(fx, fy, f):
    if fx in (4, 5) or fy in (7, 8):
        return hexc("FFD24A") if (fx + fy) % 3 else hexc("FFF4B0")
    return hexc("D8202A") if (fx + fy) % 5 else hexc("B8182A")


def reindeer(fx, fy, f):
    c = _bg(fy, "1A2A4A", "3A5A8A")
    head = (fx - 4.5) ** 2 / 4 + (fy - 9) ** 2 / 9 <= 1
    if head:
        if fy == 12 and fx in (4, 5):
            return hexc("FF2A2A")
        if fy == 8 and fx in (3, 6):
            return hexc("1A1A1A")
        return hexc("8A5A34")
    if fy <= 5 and fx in (2, 7) or fy == 3 and fx in (1, 3, 6, 8) or fy == 1 and fx in (0, 9):
        return hexc("D8C49A")
    return c


def snowflake(fx, fy, f):
    c = _bg(fy, "3A7ACF", "1A3A8A")
    dx, dy = fx - 4.5, fy - 7.5
    if abs(dx) < 0.6 or abs(dy) < 0.6 or abs(abs(dx) - abs(dy)) < 0.6:
        if abs(dx) <= 4 and abs(dy) <= 5:
            return hexc("F4FAFF")
    return c


def ornaments(fx, fy, f):
    c = _bg(fy, "1A0E2A", "2A1640")
    for k, (bx, by, col) in enumerate(((2, 4, "D8202A"), (7, 6, "FFD23A"), (3, 11, "3A9AFF"), (7, 13, "2E9A4A"))):
        if (fx - bx) ** 2 + (fy - by) ** 2 <= 2.2:
            return hexc("FFFFFF") if (fx, fy) == (bx - 1, by - 1) else hexc(col)
        if fx == bx and fy < by - 1:
            return hexc("8A8A9A")
    return c


def north_pole(fx, fy, f):
    if 3 <= fx <= 6:
        return hexc("E8202A") if ((fy + fx) // 2) % 2 == 0 else hexc("FFFFFF")
    if fy <= 1 and 2 <= fx <= 7:
        return hexc("FFD23A")
    return mix(hexc("C8E4FF"), hexc("F4FAFF"), fy / 15)


def sweater(fx, fy, f):
    if fy in (2, 13):
        return hexc("FFFFFF")
    if 4 <= fy <= 11:
        dx, dy = abs(fx - 4.5), abs(fy - 7.5)
        if dx + dy <= 3.2 and (dx + dy) > 2.2:
            return hexc("FFFFFF")
        if fy == 7 and fx in (4, 5):
            return hexc("FFD23A")
        return hexc("1F7A3A")
    return hexc("C8202A") if (fx + fy) % 2 else hexc("B01A24")


def holly(fx, fy, f):
    c = hexc("F4F0E4")
    if (fx - 4) ** 2 + (fy - 8) ** 2 <= 1.3 or (fx - 6) ** 2 + (fy - 8) ** 2 <= 1.3 or (fx - 5) ** 2 + (fy - 6.6) ** 2 <= 1.3:
        return hexc("D8202A")
    if abs((fy - 9.5) - 0.6 * (fx - 2)) < 1 and 0 <= fx <= 4 or abs((fy - 9.5) + 0.6 * (fx - 7)) < 1 and 5 <= fx <= 9:
        return hexc("1F7A3A")
    return c


def palms(fx, fy, f):
    c = _bg(fy, "FF6A3A", "FFD23A")
    if fy >= 13:
        return hexc("3A9ACF") if fy < 15 else hexc("E8D49A")
    if fx == 7 and fy >= 5:
        return hexc("3A2418")
    if fy in (4, 5) and 4 <= fx <= 9 or fy == 6 and fx in (4, 9):
        return hexc("1A3A1A")
    if (fx - 3) ** 2 + (fy - 9) ** 2 <= 4:
        return hexc("FFF4B0")
    return c


def cherry_tree(fx, fy, f):
    c = _bg(fy, "BFE6FF", "F4FAFF")
    if fx in (4, 5) and fy >= 8:
        return hexc("5A3A2A")
    if (fx - 4.5) ** 2 / 20 + (fy - 5) ** 2 / 12 <= 1:
        return hexc("FFB7D5") if h(fx, fy) > 0.3 else hexc("FF8FBF")
    if fy >= 15:
        return hexc("8AC86A")
    return hexc("FFB7D5") if h(fx, fy, 9) > 0.93 else c


def volcano(fx, fy, f):
    c = _bg(fy, "2A0E0E", "5A1A0A")
    if fy >= 7 and abs(fx - 4.5) <= (fy - 7) * 0.6 + 1:
        if abs(fx - 4.5) <= 0.6 and fy <= 11:
            return hexc("FF9A2A")
        return hexc("3A2A2A")
    if fy < 7 and abs(fx - 4.5 + math.sin(fy) * 0.8) < 1.2 and fy > 1:
        return hexc("FF5A1A") if fy % 2 else hexc("FFD23A")
    return c


def deep_sea(fx, fy, f):
    c = _bg(fy, "0A3A6A", "020A1A")
    if (fx - 7) ** 2 + (fy - 7) ** 2 <= 1.0:
        return hexc("FFF07A")
    glow = max(0, 1 - ((fx - 7) ** 2 + (fy - 7) ** 2) / 10)
    c = mix(c, hexc("7AC8FF"), glow * 0.5)
    if fy == 6 and fx in (5, 6) or fx == 4 and fy in (7, 8):
        return hexc("8A9AB0")
    if (fx - 3) ** 2 / 6 + (fy - 10.5) ** 2 / 3 <= 1:
        if (fx, fy) == (4, 10):
            return hexc("FFF07A")
        return hexc("5A6A8A") if fy < 11 else hexc("3A4A6A")
    if fy == 12 and fx in (3, 5, 7) or fy == 11 and fx in (4, 6) and (fx - 3) ** 2 / 6 + (fy - 10.5) ** 2 / 3 > 1:
        return hexc("E8F0FF")
    return c


def neon_grid(fx, fy, f):
    if fy < 7:
        c = _bg(fy * 2, "120428", "FF3AC8")
        if (fx - 4.5) ** 2 + (fy - 6.5) ** 2 <= 8 and fy % 2 == 0:
            return hexc("FFD23A")
        return c
    if fy == 7 or (fy - 7) in (2, 5, 8) or (fx - 4.5) * (fy - 6) % 3 == 0 and abs(fx - 4.5) < 0.6:
        return hexc("3AF0FF")
    if abs((fx - 4.5) / (fy - 6.5)) in (1.0,) or round((fx - 4.5) / max(1, fy - 6.5) * 2) != (fx - 4.5) / max(1, fy - 6.5) * 2:
        return hexc("1A0A2E")
    return hexc("3AF0FF")


def tiger(fx, fy, f):
    stripe = math.sin(fy * 0.9 + math.sin(fx * 0.7) * 1.5) > 0.6
    return hexc("1A1A1A") if stripe else (hexc("FF8A1A") if (fx + fy) % 5 else hexc("FF9A3A"))


def skyline(fx, fy, f):
    c = _bg(fy, "1A0A3A", "FF7A4A")
    heights = [8, 5, 9, 3, 6, 10, 4, 7, 9, 6]
    top = heights[fx] + 2
    if fy >= top:
        if (fx * 7 + fy * 3) % 5 == 0 and fy < 15:
            return hexc("FFE07A")
        return hexc("1A1028") if fx % 2 else hexc("140C22")
    return hexc("FFFFFF") if h(fx, fy, 4) > 0.95 else c


def ice_cream(fx, fy, f):
    c = hexc("BFF0E4")
    if 9 <= fy <= 15 and abs(fx - 4.5) <= (15 - fy) * 0.45 + 0.3:
        return hexc("D8A05A") if (fx + fy) % 2 else hexc("B8803A")
    if (fx - 4.5) ** 2 + (fy - 7) ** 2 <= 6:
        return hexc("FFB7D5")
    if (fx - 4.5) ** 2 + (fy - 3.5) ** 2 <= 4:
        return hexc("6A3A2A")
    if (fx, fy) in ((5, 1), (4, 1)):
        return hexc("D8202A")
    return c


def lemon(fx, fy, f):
    c = hexc("FFF4A0")
    for cx, cy in ((3, 4), (7, 11), (6, 3), (2, 12)):
        d = (fx - cx) ** 2 + (fy - cy) ** 2
        if d <= 3.5:
            return hexc("FFFFFF") if d <= 0.4 or d >= 2.6 else hexc("FFD23A")
    return c


def chess(fx, fy, f):
    dark = (fx // 2 + fy // 2) % 2 == 0
    return hexc("2A2A2E") if dark else hexc("E8E4D8")


DESIGNS.update({"anim_xmas_lights": xmas_lights, "anim_snow_night": snow_night, "anim_fireplace": fireplace,
                "anim_tree_lights": tree_lights, "anim_shooting_star": shooting_star, "anim_matrix": matrix_rain,
                "anim_bubbles": bubbles, "anim_disco": disco, "anim_candle": candle, "anim_lighthouse": lighthouse})
STATIC.update({"cape_xmas_tree": xmas_tree, "cape_gingerbread": gingerbread, "cape_candy_cane": candy_cane,
               "cape_present": present, "cape_reindeer": reindeer, "cape_snowflake": snowflake, "cape_ornaments": ornaments,
               "cape_north_pole": north_pole, "cape_sweater": sweater, "cape_holly": holly, "cape_palms": palms,
               "cape_cherry_tree": cherry_tree, "cape_volcano": volcano, "cape_deep_sea": deep_sea, "cape_neon_grid": neon_grid,
               "cape_tiger": tiger, "cape_skyline": skyline, "cape_ice_cream": ice_cream, "cape_lemon": lemon, "cape_chess": chess})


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
