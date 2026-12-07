"""Solar Client 1.0.35 winter cape "Snowfall" (xmas_snow_cape), the prize behind door 24 of the advent calendar.
Original art: big six-armed snowflakes drift and turn past a pulsing gold star over snowy pine hills.
    python make-winter-cape.py
Output, like make-special-capes.py (HD, 16 frames, a 2 second loop; CapeCatalog.ANIMATED):
  capes/xmas_snow_cape_<n>.png and capes/xmas_snow_cape.png  -> mod (assets/rclient/textures/capes/) and the capes bucket
  previews/xmas_snow_cape.png                                -> launcher (assets/rclient_capes/) and website
"""
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
CID = "xmas_snow_cape"
FRAMES = 16
SCALE = 10                      # 64x32 -> 640x320: the front face is 100x160 pixels
FW, FH = 10 * SCALE, 16 * SCALE
SS = 4                          # supersampling for smooth flakes


def hexc(s, a=255):
    s = s.lstrip("#")
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


rng = random.Random(2026)
# (x, y, size, speed in cape heights per loop, sway amplitude, phase, spin direction)
FLAKES = [(rng.uniform(0, FW), rng.uniform(0, FH), rng.choice([6, 8, 10, 12]), rng.choice([1, 1, 2]),
           rng.uniform(2, 6), rng.uniform(0, math.tau), rng.choice([-1, 1])) for _ in range(10)]
DUST = [(rng.uniform(0, FW), rng.uniform(0, FH), rng.choice([1, 2])) for _ in range(40)]
STARS = [(rng.uniform(4, FW - 4), rng.uniform(4, FH * 0.45), rng.uniform(0, math.tau)) for _ in range(18)]


def background():
    img = Image.new("RGBA", (FW, FH))
    top, mid, low = hexc("070B24"), hexc("12285A"), hexc("2C5C8E")
    for y in range(FH):
        t = y / (FH - 1)
        c = mix(top, mid, t / 0.6) if t < 0.6 else mix(mid, low, (t - 0.6) / 0.4)
        for x in range(FW):
            img.putpixel((x, y), c)
    return img


def hills_and_trees(d):
    """Snowy hills with dark pines; drawn at SS scale."""
    s = SS
    far, near, snow, shadow = hexc("1A3A66"), hexc("0E2444"), hexc("EEF6FF"), hexc("B8D4F0")
    d.polygon([(0, 128 * s), (30 * s, 116 * s), (62 * s, 124 * s), (100 * s, 112 * s), (100 * s, 160 * s), (0, 160 * s)], fill=far)
    for cx, base, h, w in ((14, 140, 30, 13), (40, 136, 38, 16), (72, 142, 26, 12), (90, 134, 34, 14)):
        for k in range(3):                       # three stacked triangles per pine
            y1 = base - h + k * h * 0.28
            y2 = y1 + h * 0.45
            half = w * (0.45 + 0.28 * k)
            d.polygon([(cx * s, y1 * s), ((cx - half) * s, y2 * s), ((cx + half) * s, y2 * s)], fill=near)
            d.polygon([(cx * s, y1 * s), ((cx - half * 0.55) * s, (y1 + h * 0.2) * s), ((cx + half * 0.55) * s, (y1 + h * 0.2) * s)], fill=snow)
        d.rectangle(((cx - 1.5) * s, base * s, (cx + 1.5) * s, (base + 5) * s), fill=hexc("2A1A10"))
    d.polygon([(0, 146 * s), (25 * s, 140 * s), (55 * s, 147 * s), (80 * s, 141 * s), (100 * s, 145 * s), (100 * s, 160 * s), (0, 160 * s)], fill=snow)
    d.polygon([(0, 152 * s), (40 * s, 150 * s), (100 * s, 154 * s), (100 * s, 160 * s), (0, 160 * s)], fill=shadow)


def snowflake(d, cx, cy, size, angle, color, width):
    """A six-armed flake with two pairs of side branches per arm."""
    for k in range(6):
        a = angle + k * math.pi / 3
        ex, ey = cx + math.cos(a) * size, cy + math.sin(a) * size
        d.line([(cx, cy), (ex, ey)], fill=color, width=width)
        for frac, blen in ((0.45, 0.32), (0.72, 0.22)):
            bx, by = cx + math.cos(a) * size * frac, cy + math.sin(a) * size * frac
            for side in (-1, 1):
                b = a + side * math.pi / 3
                d.line([(bx, by), (bx + math.cos(b) * size * blen, by + math.sin(b) * size * blen)], fill=color, width=width)
    r = max(1, width)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color)


def star(d, cx, cy, r, color):
    pts = []
    for k in range(10):
        a = -math.pi / 2 + k * math.pi / 5
        rr = r if k % 2 == 0 else r * 0.45
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    d.polygon(pts, fill=color)


def make_front(f):
    t = f / FRAMES
    base = background()
    big = Image.new("RGBA", (FW * SS, FH * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    s = SS
    for x, y, ph in STARS:                       # twinkling sky
        a = int(120 + 120 * (0.5 + 0.5 * math.sin(math.tau * t * 2 + ph)))
        d.rectangle((x * s, y * s, x * s + s, y * s + s), fill=(255, 255, 255, a))
    # the star: a soft halo that breathes, then the star itself
    pulse = 0.5 + 0.5 * math.sin(math.tau * t)
    halo = Image.new("RGBA", big.size, (0, 0, 0, 0))
    ImageDraw.Draw(halo).ellipse(((50 - 16 - 4 * pulse) * s, (30 - 16 - 4 * pulse) * s,
                                  (50 + 16 + 4 * pulse) * s, (30 + 16 + 4 * pulse) * s), fill=hexc("FFD45A", 110))
    big = Image.alpha_composite(big, halo.filter(ImageFilter.GaussianBlur(8 * s)))
    d = ImageDraw.Draw(big)
    star(d, 50 * s, 30 * s, (10 + 1.5 * pulse) * s, hexc("FFE27A"))
    star(d, 50 * s, 30 * s, (5 + 0.8 * pulse) * s, hexc("FFF8DA"))
    hills_and_trees(d)
    # drifting dust and the big flakes (every motion loops after 16 frames)
    for x, y, sz in DUST:
        yy = (y + t * FH * 2) % FH
        xx = (x + 2 * math.sin(math.tau * t + x)) % FW
        d.ellipse(((xx - sz / 2) * s, (yy - sz / 2) * s, (xx + sz / 2) * s, (yy + sz / 2) * s), fill=(255, 255, 255, 190))
    for x, y, size, speed, sway, phase, spin in FLAKES:
        yy = (y + t * FH * speed) % (FH + 2 * size) - size
        xx = x + sway * math.sin(math.tau * t + phase)
        angle = spin * t * math.pi / 3 + phase   # turns 60 degrees per loop: looks the same at the loop point
        for dx in (-FW, 0, FW):                  # wrap around the sides
            snowflake(d, (xx + dx) * s, yy * s, size * s, angle, hexc("FFFFFF", 235), int(1.3 * s))
    small = big.resize((FW, FH), Image.LANCZOS)
    return Image.alpha_composite(base, small)


def cape_texture(front):
    """HD vanilla cape layout (as make-special-capes.py): front at (1,1), back mirrored and darker at (12,1), elytra."""
    tex = Image.new("RGBA", (64 * SCALE, 32 * SCALE), (0, 0, 0, 0))
    edge = front.resize((1, 1)).getpixel((0, 0))
    back = front.transpose(Image.FLIP_LEFT_RIGHT)
    back = Image.blend(back, Image.new("RGBA", back.size, (0, 0, 0, 255)), 0.35)
    tex.paste(front, (1 * SCALE, 1 * SCALE))
    tex.paste(back, (12 * SCALE, 1 * SCALE))
    ImageDraw.Draw(tex).rectangle((0, 1 * SCALE, 1 * SCALE - 1, 17 * SCALE - 1), fill=edge)
    ImageDraw.Draw(tex).rectangle((11 * SCALE, 1 * SCALE, 12 * SCALE - 1, 17 * SCALE - 1), fill=edge)
    ImageDraw.Draw(tex).rectangle((1 * SCALE, 0, 21 * SCALE - 1, 1 * SCALE - 1), fill=edge)
    wing = front.resize((10 * SCALE, 20 * SCALE))
    tex.paste(wing, (24 * SCALE, 2 * SCALE))
    tex.paste(wing.transpose(Image.FLIP_LEFT_RIGHT), (34 * SCALE, 2 * SCALE))
    ImageDraw.Draw(tex).rectangle((22 * SCALE, 0, 46 * SCALE - 1, 2 * SCALE - 1), fill=edge)
    return tex


def main():
    out = os.path.join(HERE, "capes")
    prev = os.path.join(HERE, "previews")
    os.makedirs(out, exist_ok=True)
    os.makedirs(prev, exist_ok=True)
    for f in range(FRAMES):
        front = make_front(f)
        cape_texture(front).save(os.path.join(out, f"{CID}_{f}.png"))
        if f == 0:
            cape_texture(front).save(os.path.join(out, f"{CID}.png"))
            front.resize((FW * 12 // SCALE, FH * 12 // SCALE), Image.NEAREST).save(os.path.join(prev, f"{CID}.png"))
    print("made", CID, "x", FRAMES, "frames")


if __name__ == "__main__":
    main()
