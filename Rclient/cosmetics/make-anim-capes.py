"""Animated Solar Client capes: 8 frames each (the mod shows one frame every 125 ms, a 1 second loop).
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


DESIGNS = {"anim_plasma": plasma, "anim_pulse": pulse, "anim_rain": rain, "anim_inferno": inferno}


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
                img.crop((1, 1, 11, 17)).resize((120, 192), Image.NEAREST).save(os.path.join(HERE, "previews", f"{cid}.png"))
    print("made", len(DESIGNS), "animated capes x", FRAMES, "frames")


if __name__ == "__main__":
    main()
