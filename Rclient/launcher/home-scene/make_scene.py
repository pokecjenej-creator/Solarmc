"""Draws the launcher's home background: a winter evening where LilReaper6 and VETRIXX build a snowman.

Pixel art at 480x270 (the launcher scales it up with nearest-neighbour sampling).
Outputs, into OneLauncher-src/packages/oneclient_app/assets/backgrounds/:
  solar_winter.png         the still background (sky, hills, trees, cabin, ground)
  solar_winter_frames.png  the animated part: FRAMES cells of REGION size, COLS per row
and preview.gif next to this script (3x, for looking at it).
The launcher draws the background, then the current cell at REGION's position, then its own snowfall.
Run: python make_scene.py
"""
import math
import random
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
OUT = HERE.parents[2] / "OneLauncher-src" / "packages" / "oneclient_app" / "assets" / "backgrounds"

W, H = 480, 270
FRAMES, FPS, COLS = 120, 10, 8
RX, RY, RW, RH = 224, 104, 256, 144  # animated region (keep in sync with home_scene.rs)
GROUND = 214  # y of the snow surface where everyone stands

OUTLINE = (24, 26, 52)


def rgb(c, a=255):
    return (c[0], c[1], c[2], a)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


class Canvas:
    def __init__(self, img):
        self.img = img
        self.px = img.load()
        self.w, self.h = img.size

    def put(self, x, y, c, a=255):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h:
            if a >= 255:
                self.px[x, y] = rgb(c)
            elif a > 0:
                o = self.px[x, y]
                t = a / 255
                self.px[x, y] = (round(o[0] + (c[0] - o[0]) * t), round(o[1] + (c[1] - o[1]) * t),
                                 round(o[2] + (c[2] - o[2]) * t), max(o[3], a))

    def rect(self, x, y, w, h, c, a=255):
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)):
                self.put(xx, yy, c, a)

    def get(self, x, y):
        return self.px[int(x), int(y)]


# ---------------------------------------------------------------- background

SKY = [(20, 26, 72), (26, 36, 94), (34, 50, 118), (46, 68, 146), (62, 90, 172),
       (86, 118, 196), (118, 150, 214), (156, 180, 228), (192, 204, 238)]


def draw_sky(c, rnd):
    band_h = 150 / len(SKY)
    for y in range(H):
        f = min(y / band_h, len(SKY) - 1.001)
        i = int(f)
        frac = f - i
        for x in range(W):
            col = SKY[i]
            # ordered dither into the next band near its edge (the Mob Vote style banding)
            if i + 1 < len(SKY) and frac > 0.72 and (x + y) % 2 == 0:
                col = SKY[i + 1]
            if i + 1 < len(SKY) and frac > 0.88 and (x // 2 + y) % 2 == 1:
                col = SKY[i + 1]
            c.put(x, y, col)
    # stars
    for _ in range(90):
        x, y = rnd.randrange(W), rnd.randrange(0, 110)
        b = rnd.random()
        col = (255, 255, 236) if b > 0.5 else (196, 210, 255)
        c.put(x, y, col, 255 if b > 0.3 else 150)
        if b > 0.93:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                c.put(x + dx, y + dy, col, 120)


def draw_moon(c):
    mx, my, r = 398, 44, 13
    # square glow rings, like a pixel sun
    for i, (pad, a) in enumerate(((24, 12), (16, 18), (9, 26))):
        for y in range(my - r - pad, my + r + pad + 1):
            for x in range(mx - r - pad, mx + r + pad + 1):
                c.put(x, y, (226, 232, 255), a)
    for y in range(my - r, my + r + 1):
        for x in range(mx - r, mx + r + 1):
            d = math.hypot(x - mx, y - my)
            if d <= r + 0.3:
                col = (250, 246, 226)
                if d > r - 1.5:
                    col = (232, 226, 204)
                c.put(x, y, col)
    for cx, cy, cr in ((-4, -3, 3), (4, 3, 2), (-2, 6, 2), (5, -5, 1)):
        for y in range(-cr, cr + 1):
            for x in range(-cr, cr + 1):
                if x * x + y * y <= cr * cr:
                    c.put(mx + cx + x, my + cy + y, (226, 220, 196))


def stepped_ridge(rnd, base, amp, step, seed_off):
    heights = []
    h = base
    for _ in range(W // step + 2):
        h += rnd.choice((-step, -step // 2, 0, step // 2, step))
        h = max(base - amp, min(base + amp // 3, h))
        heights.append(h)
    return heights


def draw_mountains(c, rnd):
    layers = [  # base y, amplitude, block, rock colour, snow colour
        (112, 34, 8, (70, 86, 150), (176, 192, 232)),
        (138, 26, 8, (84, 106, 168), (204, 216, 244)),
    ]
    for base, amp, step, rock, snow in layers:
        hs = stepped_ridge(rnd, base, amp, step, 0)
        for i, top in enumerate(hs):
            for x in range(i * step, i * step + step):
                for y in range(top, GROUND):
                    depth = y - top
                    col = snow if depth < 5 + (x * 7 % 4) else rock
                    if col == rock and (x // 4 * 73 + y // 4 * 151) % 7 == 0:
                        col = mix(rock, (40, 50, 100), 0.22)
                    elif col == rock and (x // 4 * 31 + y // 4 * 17) % 9 == 0:
                        col = mix(rock, snow, 0.18)
                    c.put(x, y, col)


def spruce(c, x, base_y, size, tint=0.0):
    leaf = mix((30, 82, 72), (110, 132, 186), tint)
    leaf_d = mix((20, 58, 56), (96, 116, 172), tint)
    snow = mix((236, 244, 255), (190, 204, 240), tint * 0.6)
    trunk = mix((92, 60, 40), (110, 120, 170), tint)
    b = max(2, size // 6)
    c.rect(x - b // 2, base_y - b * 2, b, b * 2, trunk)
    tiers = 4
    y = base_y - b * 2
    for t in range(tiers):
        half = (tiers - t) * b + b // 2
        th = b * 2
        for row in range(th):
            w = half - (row * b) // (th)
            for xx in range(x - w, x + w):
                col = leaf if xx < x + w // 3 else leaf_d
                c.put(xx, y - row, col)
        # snow on the tier's top edge
        for xx in range(x - half + b, x + half - b // 2):
            c.put(xx, y - th + 1, snow)
            if (xx * 3) % 5 < 3:
                c.put(xx, y - th + 2, snow)
        y -= th - b // 2
    c.rect(x - b // 2, y - b, b, b, snow)


def draw_trees(c, rnd):
    for x in range(-4, W + 8, 13):
        if 250 < x < 320:
            continue
        spruce(c, x + rnd.randrange(-3, 4), 160 + rnd.randrange(-2, 3), 18, tint=0.65)
    for x, s in ((18, 34), (60, 28), (120, 30), (196, 36), (232, 26), (338, 22)):
        spruce(c, x, 198 + (s // 12), s, tint=0.25)


XMAS_TREE = (462, 214, 42)
ORNAMENTS = [(-10, -12), (6, -14), (-4, -20), (12, -8), (-14, -6), (2, -26), (-6, -32), (8, -30), (0, -40),
             (-12, -18), (14, -16), (4, -6), (-2, -12), (-8, -26)]


def draw_ornaments(c, f):
    x0, y0, _ = XMAS_TREE
    cols = [(255, 70, 80), (255, 210, 70), (90, 160, 255), (255, 140, 230), (120, 230, 140)]
    for i, (dx, dy) in enumerate(ORNAMENTS):
        col = cols[i % len(cols)]
        on = ((f // 3) + i * 2) % 7 != 0
        c.rect(x0 + dx, y0 - 10 + dy, 2, 2, col if on else mix(col, (30, 40, 60), 0.5))
        if on and i % 3 == 0:
            c.put(x0 + dx - 1, y0 - 10 + dy, col, 80)
    # star on top
    sx, sy = x0, y0 - 60
    glow = (f // 5) % 2
    for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, -2), (0, 2)):
        c.put(sx + dx, sy + dy, (255, 226, 90))
    c.put(sx, sy, (255, 255, 220))
    if glow:
        for dx, dy in ((3, 0), (-3, 0), (0, 3), (0, -3), (1, 1), (-1, -1), (1, -1), (-1, 1)):
            c.put(sx + dx, sy + dy, (255, 236, 140), 140)


def draw_cabin(c):
    x0, y0, w, h = 248, 170, 52, 32  # walls
    log, log_d, log_l = (128, 82, 48), (96, 60, 36), (156, 104, 62)
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            row = (y - y0) // 4
            col = log if (y - y0) % 4 else log_d
            if (y - y0) % 4 == 1:
                col = log_l
            if x in (x0, x0 + w - 1):
                col = log_d
            c.put(x, y, col)
        # log ends sticking out
        if (y - y0) % 4 in (1, 2):
            c.put(x0 - 1, y, (170, 120, 76))
            c.put(x0 + w, y, (170, 120, 76))
    # roof
    roof, roof_d, snow, snow_d = (70, 44, 40), (52, 32, 30), (240, 246, 255), (196, 210, 240)
    peak_x, peak_y = x0 + w // 2, y0 - 20
    for y in range(peak_y, y0 + 1):
        half = (y - peak_y) * 3 // 2 + 3
        for x in range(peak_x - half, peak_x + half):
            col = roof if x < peak_x else roof_d
            c.put(x, y, col)
        for x in (peak_x - half, peak_x - half + 1, peak_x + half - 1, peak_x + half - 2):
            c.put(x, y, snow)
    for y in range(peak_y - 2, peak_y + 7):
        half = (y - peak_y) * 3 // 2 + 6
        for x in range(peak_x - half, peak_x + half):
            if y < peak_y + 5 or (x * 5) % 7 < 4:
                c.put(x, y, snow if y < peak_y + 4 else snow_d)
    # snow lying on the roof edge
    for x in range(peak_x - 34, peak_x + 34):
        c.put(x, y0, snow)
        c.put(x, y0 + 1, snow_d if x % 3 else snow)
    # chimney
    cx, cy = x0 + w - 14, peak_y + 2
    c.rect(cx, cy, 7, 14, (112, 112, 128))
    for yy in range(cy, cy + 14, 3):
        c.rect(cx, yy, 7, 1, (88, 88, 104))
    c.rect(cx - 1, cy - 2, 9, 3, snow)
    # window with warm light and its glow on the snow
    wx, wy = x0 + 8, y0 + 10
    for pad, a in ((6, 30), (3, 60)):
        c.rect(wx - pad, wy - pad, 12 + pad * 2, 10 + pad * 2, (255, 196, 96), a)
    c.rect(wx - 1, wy - 1, 14, 12, (70, 42, 26))
    c.rect(wx, wy, 12, 10, (255, 206, 104))
    c.rect(wx, wy, 12, 3, (255, 232, 160))
    c.rect(wx + 5, wy, 2, 10, (70, 42, 26))
    c.rect(wx, wy + 4, 12, 1, (70, 42, 26))
    # door
    dx, dy = x0 + 30, y0 + 12
    c.rect(dx - 1, dy - 1, 13, 21, (64, 38, 24))
    c.rect(dx, dy, 11, 20, (150, 96, 54))
    for yy in range(dy + 2, dy + 20, 5):
        c.rect(dx, yy, 11, 1, (120, 76, 44))
    c.put(dx + 8, dy + 11, (240, 200, 80))
    # wreath
    for a in range(0, 360, 30):
        c.put(dx + 5 + round(3 * math.cos(math.radians(a))), dy + 5 + round(3 * math.sin(math.radians(a))),
              (40, 120, 60))
    c.put(dx + 5, dy + 8, (220, 40, 50))
    return peak_x, y0  # roof edge for the lights


def draw_ground(c, rnd):
    top_col, mid, low, shadow = (246, 250, 255), (226, 236, 252), (204, 220, 246), (178, 198, 236)
    for y in range(GROUND, H):
        for x in range(W):
            d = y - GROUND
            col = top_col if d < 3 else mid if d < 20 else low
            # faint 16px block seams, so it reads as Minecraft snow
            if d >= 3 and (x % 16 == 0 or (d - 3) % 16 == 0):
                col = mix(col, shadow, 0.35)
            if d >= 20 and (x * 7 + y * 3) % 11 == 0:
                col = mix(col, shadow, 0.5)
            c.put(x, y, col)
    # soft drifts along the horizon line
    for x in range(W):
        bump = int(2 + 2 * math.sin(x / 9.0) + math.sin(x / 3.7))
        for y in range(GROUND - bump, GROUND):
            c.put(x, y, top_col)
    # darker toward the bottom edge
    for y in range(H - 24, H):
        for x in range(W):
            if (x + y) % 2 or y > H - 12:
                c.put(x, y, shadow, 70)


def make_background():
    img = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    c = Canvas(img)
    rnd = random.Random(7)
    draw_sky(c, rnd)
    draw_moon(c)
    draw_mountains(c, rnd)
    draw_trees(c, rnd)
    spruce(c, XMAS_TREE[0], XMAS_TREE[1], XMAS_TREE[2], tint=0.1)
    roof = draw_cabin(c)
    draw_ground(c, rnd)
    # lamp post with a wreath near the right edge
    return img, roof


# ---------------------------------------------------------------- characters

def skin_parts(path):
    sk = Image.open(path).convert("RGBA")

    def area(x, y, w, h, ox=None, oy=None):
        base = sk.crop((x, y, x + w, y + h))
        if ox is not None and sk.height >= 64:
            over = sk.crop((ox, oy, ox + w, oy + h))
            base.alpha_composite(over)
        return base

    return {
        "face": area(8, 8, 8, 8, 40, 8),
        "body": area(20, 20, 8, 12, 20, 36),
        "arm": area(44, 20, 4, 12, 44, 36),
        "leg": area(4, 20, 4, 12, 4, 36),
    }


def drawn_parts(face_rows, palette, body_rows, arm_rows, leg_rows):
    def build(rows, w):
        im = Image.new("RGBA", (w, len(rows)))
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch != ".":
                    im.putpixel((x, y), rgb(palette[ch]))
        return im

    return {"face": build(face_rows, 8), "body": build(body_rows, 8), "arm": build(arm_rows, 4),
            "leg": build(leg_rows, 4)}


VETRIXX_PALETTE = {"k": (16, 16, 22), "d": (28, 28, 36), "g": (44, 44, 56), "b": (36, 118, 224),
                   "l": (130, 204, 255), "s": (30, 104, 200), "h": (58, 58, 72)}
VETRIXX = drawn_parts(
    ["dddddddd", "dkkkkkkd", "dkkkkkkd", "dkkkkkkd", "dklkklkd", "dkbkkbkd", "dkkkkkkd", "gdkkkkdg"],
    VETRIXX_PALETTE,
    ["gddhhddg", "ddkhhkdd", "ddkkkkdd", "ddkkkkdd", "ddkkkkdd", "dkkkkkkd", "dddddddd", "kkkkkkkk",
     "kkkkkkkk", "kkkkkkkk", "kkkkkkkk", "kkkkkkkk"],
    ["dddd", "ssss", "kkkk", "ssss", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "gggg"],
    ["kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "kkkk", "hhhh", "hhhh"],
)

HATS = {"red": ((206, 36, 46), (160, 24, 34)), "green": ((44, 156, 70), (28, 112, 50))}


def blit_scaled(dst, src, rows, cols, x, y, s):
    for j, sy in enumerate(rows):
        for i, sx in enumerate(cols):
            p = src.getpixel((sx, sy))
            if p[3] > 0:
                for yy in range(s):
                    for xx in range(s):
                        dst.putpixel((x + i * s + xx, y + j * s + yy), p)


def outline(sprite):
    w, h = sprite.size
    src = sprite.copy()
    sp = src.load()
    out = sprite.load()
    for y in range(h):
        for x in range(w):
            if sp[x, y][3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and sp[nx, ny][3] > 0:
                        out[x, y] = rgb(OUTLINE)
                        break


SPR_W, SPR_H, FEET = 64, 72, 66


def character(parts, hat, pose):
    """pose: dict(arms='down'|'up'|'push'|'wave'|'cheer', step=0..3, bob=0|1, crouch=bool)"""
    s = Image.new("RGBA", (SPR_W, SPR_H))
    cx = SPR_W // 2
    step = pose.get("step", 0)
    crouch = 3 if pose.get("crouch") else 0
    bob = pose.get("bob", 0) + crouch
    # legs (3 rows: hip, knee, shoe)
    lift = {0: (0, 0), 1: (2, 0), 2: (0, 0), 3: (0, 2)}[step % 4]
    leg_rows = [0, 6, 11]
    blit_scaled(s, parts["leg"], leg_rows, range(4), cx - 8, FEET - 6 - lift[0], 2)
    blit_scaled(s, parts["leg"], leg_rows, range(4), cx, FEET - 6 - lift[1], 2)
    # body (top half of the torso)
    body_y = FEET - 18 + bob
    blit_scaled(s, parts["body"], range(6), range(8), cx - 8, body_y, 2)
    # arms
    arms = pose.get("arms", "down")
    arm_rows = [0, 1, 2, 3, 11]

    def arm(x, y, horizontal=False):
        if horizontal:
            src = parts["arm"].rotate(90, expand=True)
            blit_scaled(s, src, [1, 2], range(5), x, y, 2)
        else:
            blit_scaled(s, parts["arm"], arm_rows, [1, 2], x, y, 2)

    if arms == "down":
        arm(cx - 12, body_y)
        arm(cx + 8, body_y)
    elif arms == "push":
        arm(cx + 8, body_y + 2, horizontal=True)
        arm(cx - 12, body_y)
        arm(cx + 10, body_y + 6, horizontal=True)
    elif arms == "wave":
        arm(cx - 12, body_y)
    # head
    head_y = FEET - 42 + bob
    blit_scaled(s, parts["face"], range(8), range(8), cx - 12, head_y, 3)
    hp = s.load()
    for y in range(head_y, head_y + 24):  # shade the head's right side, light the top
        for x in (cx + 9, cx + 10, cx + 11):
            p = hp[x, y]
            if p[3]:
                hp[x, y] = rgb(mix(p, (20, 24, 60), 0.28))
        if y == head_y:
            for x in range(cx - 12, cx + 12):
                p = hp[x, y]
                if p[3]:
                    hp[x, y] = rgb(mix(p, (255, 255, 255), 0.18))
    # santa hat: white brim over the forehead, a cone leaning back, a pom-pom
    main, dark = HATS[hat]
    for y in range(head_y + 1, head_y + 6):
        for x in range(cx - 13, cx + 13):
            hp[x, y] = rgb((244, 246, 252) if y < head_y + 5 else (206, 214, 232))
    widths = [26, 24, 22, 18, 14, 10, 7]
    for i, wd in enumerate(widths):
        y = head_y - i
        lean = i * 2
        for x in range(cx - wd // 2 - lean + 1, cx + wd // 2 - lean + 1):
            hp[x, y] = rgb(main if x < cx - lean + wd // 4 else dark)
    tip_x, tip_y = cx - widths[-1] // 2 - 12 - 1, head_y - 6
    for y in range(tip_y, tip_y + 9):
        hp[tip_x + 2, y] = rgb(main)
        hp[tip_x + 3, y] = rgb(dark)
    for y in range(5):
        for x in range(5):
            if (x, y) not in ((0, 0), (4, 0), (0, 4), (4, 4)):
                hp[tip_x + x, tip_y + 8 + y] = rgb((250, 250, 255) if x + y < 5 else (210, 218, 236))
    # raised arms go over the head's sides, so draw them last
    if arms in ("up", "cheer"):
        lift_a = 24 if arms == "up" else 18 + (step % 2) * 4
        arm(cx - 17, body_y - lift_a)
        arm(cx + 13, body_y - lift_a)
    elif arms == "wave":
        arm(cx + 13, body_y - 16 + (step % 2) * 3)
    outline(s)
    return s


def paste_char(c, sprite, x, feet, facing):
    spr = sprite if facing > 0 else sprite.transpose(Image.FLIP_LEFT_RIGHT)
    ox, oy = int(x) - SPR_W // 2, int(feet) - FEET
    sp = spr.load()
    for y in range(SPR_H):
        for xx in range(SPR_W):
            p = sp[xx, y]
            if p[3]:
                c.put(ox + xx, oy + y, p[:3])


# ---------------------------------------------------------------- snow, snowman, effects

SNOW_L, SNOW_M, SNOW_D, SNOW_O = (252, 254, 255), (226, 236, 252), (184, 202, 238), (96, 112, 168)


def snowball(c, cx, cy, r, roll=0.0):
    if r < 1:
        return
    for y in range(int(cy - r - 1), int(cy + r + 2)):
        for x in range(int(cx - r - 1), int(cx + r + 2)):
            d = math.hypot(x - cx, y - cy)
            if d <= r + 0.35:
                nx, ny = (x - cx) / r, (y - cy) / r
                lit = -nx * 0.5 - ny * 0.7 + math.sqrt(max(0.0, 1 - nx * nx - ny * ny)) * 0.6
                col = SNOW_L if lit > 0.55 else SNOW_M if lit > 0.05 else SNOW_D
                if d > r - 0.8:
                    col = SNOW_O
                c.put(x, y, col)
    if roll and r >= 3:  # streaks that turn while it rolls
        for k in range(3):
            a = roll + k * 2.1
            for t in range(2):
                rr = r * (0.45 + 0.2 * t)
                c.put(cx + math.cos(a) * rr, cy + math.sin(a) * rr, SNOW_D)


def shadow(c, cx, y, half):
    for x in range(int(cx - half), int(cx + half) + 1):
        w = 1 - abs(x - cx) / (half + 1)
        c.put(x, y, (150, 172, 222), int(170 * w) + 40)
        if abs(x - cx) < half * 0.6:
            c.put(x, y + 1, (170, 190, 230), 90)


def sparkle(c, x, y, phase):
    size = (1, 2, 3, 2)[phase % 4]
    col = (255, 236, 140)
    c.put(x, y, (255, 255, 240))
    for i in range(1, size + 1):
        a = 255 - i * 60
        for dx, dy in ((i, 0), (-i, 0), (0, i), (0, -i)):
            c.put(x + dx, y + dy, col, a)


class Puff:
    def __init__(self, seed, x, y, count, spread, start, life):
        rnd = random.Random(seed)
        self.parts = [(x + rnd.uniform(-spread, spread) * 0.4, y + rnd.uniform(-4, 2),
                       rnd.uniform(-1, 1) * spread / life * 1.6, rnd.uniform(-1.6, -0.2) * spread / life,
                       rnd.choice((1, 2, 2, 3))) for _ in range(count)]
        self.start, self.life = start, life

    def draw(self, c, f):
        t = f - self.start
        if t < 0 or t >= self.life:
            return
        k = t / self.life
        for x, y, vx, vy, s in self.parts:
            px, py = x + vx * t, y + vy * t + 0.09 * t * t
            a = int(255 * (1 - k) ** 0.8)
            c.rect(px, py, s, s, SNOW_L, a)


# ---------------------------------------------------------------- timeline

SNOWMAN_X = 390
BASE_R, MID_R, HEAD_R = 17, 12, 9
BASE_CY = GROUND - BASE_R + 1
MID_CY = BASE_CY - BASE_R - MID_R + 4
HEAD_CY = MID_CY - MID_R - HEAD_R + 3


def lerp(a, b, t):
    return a + (b - a) * max(0.0, min(1.0, t))


def ease(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def seg(f, a, b):
    return (f - a) / (b - a)


PUFF_LAND_MID = Puff(11, SNOWMAN_X, MID_CY + MID_R, 10, 10, 66, 8)
PUFF_LAND_HEAD = Puff(12, SNOWMAN_X, HEAD_CY + HEAD_R, 8, 8, 80, 8)
PUFF_POOF = Puff(13, SNOWMAN_X, MID_CY + 4, 46, 34, 104, 15)


def frame_state(f):
    """Where everything is at frame f. Positions are scene x/y."""
    st = {}
    # ---- VETRIXX: rolls the base, then the head
    if f < 10:
        vx, vpose = 330, dict(arms="push", crouch=True, step=0)
        base = (336 + 0, 3 + f * 0.1, 0.0)
    elif f < 40:
        t = seg(f, 10, 40)
        bx = lerp(338, SNOWMAN_X, t)
        r = lerp(4, BASE_R, t)
        vx = bx - r - 10
        vpose = dict(arms="push", step=(f // 2) % 4, crouch=True)
        base = (bx, r, (bx - 338) / max(r, 1))
    else:
        base = (SNOWMAN_X, BASE_R, 0.0)
        vx, vpose = SNOWMAN_X - BASE_R - 10, dict(arms="down", bob=(f // 6) % 2)
    if 40 <= f < 48:
        vpose = dict(arms="wave", step=f // 2)
    head = None
    if 58 <= f < 72:  # rolls a small ball for the head right next to him
        t = seg(f, 58, 72)
        vx = lerp(SNOWMAN_X - BASE_R - 10, 350, ease(t * 2))
        vpose = dict(arms="push", crouch=True, step=(f // 2) % 4)
        head = ("ground", vx + 9, lerp(3, HEAD_R, t))
    elif 72 <= f < 80:  # throws it up onto the snowman
        t = seg(f, 72, 80)
        vx = 350
        vpose = dict(arms="up" if f < 75 else "cheer", step=f)
        hx = lerp(361, SNOWMAN_X, t)
        hy = lerp(GROUND - HEAD_R, HEAD_CY, t) - math.sin(t * math.pi) * 26
        head = ("air", hx, hy)
    elif f >= 80:
        head = ("on", SNOWMAN_X, HEAD_CY)
        vx = 350
    if 80 <= f < 100:
        vpose = dict(arms="cheer", step=f // 2, bob=(f // 2) % 2 * -3)
    # ---- LilReaper6: rolls the middle ball from the right and lifts it on
    if f < 12:
        lx, lpose = 456, dict(arms="wave", step=f // 3)
        mid = ("ground", 446, 3)
    elif f < 44:
        t = seg(f, 12, 44)
        mx = lerp(446, 432, t)
        r = lerp(3, MID_R, t)
        lx = mx + r + 10
        lpose = dict(arms="push", crouch=True, step=(f // 2) % 4)
        mid = ("roll", mx, r, (446 - mx) / max(r, 1))
    elif f < 52:  # picks it up
        lx, lpose = 440, dict(arms="up", crouch=f < 48)
        mid = ("held", lx, GROUND - 43 - MID_R)
    elif f < 60:  # carries it over
        t = seg(f, 52, 60)
        lx = lerp(440, 426, t)
        lpose = dict(arms="up", step=(f // 2) % 4)
        mid = ("held", lx, GROUND - 43 - MID_R)
    elif f < 66:  # puts it on the base
        t = ease(seg(f, 60, 66))
        lx = 426
        lpose = dict(arms="up", step=0)
        mid = ("air", lerp(426, SNOWMAN_X, t), lerp(GROUND - 43 - MID_R, MID_CY, t) - math.sin(t * math.pi) * 6)
    else:
        lx = 426
        lpose = dict(arms="down", bob=(f // 6) % 2)
        mid = ("on", SNOWMAN_X, MID_CY)
    if 80 <= f < 86:
        lpose = dict(arms="push", step=0)  # pokes in the carrot
    if 86 <= f < 100:
        lpose = dict(arms="cheer", step=f // 2 + 1, bob=((f + 1) // 2) % 2 * -3)
    # ---- the snowman pops, both walk back to where they started
    gone = f >= 106
    if f >= 100:
        lpose = dict(arms="down")
        vpose = dict(arms="down")
    if 104 <= f < 108:
        lpose = dict(arms="up", bob=-2)
        vpose = dict(arms="up", bob=-2)
    if f >= 108:
        t = seg(f, 108, 119)
        vx = lerp(350, 330, t)
        lx = lerp(426, 456, t)
        vpose = dict(arms="down", step=(f // 2) % 4)
        lpose = dict(arms="down", step=(f // 2) % 4)
    st.update(vx=vx, vpose=vpose, lx=lx, lpose=lpose, base=base, mid=mid, head=head, gone=gone)
    return st


def squeeze(x):
    """For the cape: pulls the walk-in/walk-out spots towards the snowman so everyone fits on it."""
    lo, hi = 350, 426
    return lo - (lo - x) * 0.15 if x < lo else hi + (x - hi) * 0.15 if x > hi else x


def squeezed(st):
    st = dict(st)
    st["vx"], st["lx"] = squeeze(st["vx"]), squeeze(st["lx"])
    bx, br, broll = st["base"]
    st["base"] = (squeeze(bx), br, broll)
    m = st["mid"]
    st["mid"] = (m[0], squeeze(m[1])) + tuple(m[2:])
    if st["head"]:
        h = st["head"]
        st["head"] = (h[0], squeeze(h[1])) + tuple(h[2:])
    return st


def draw_frame(bg, roof, f, sprites, cape=False):
    img = bg.copy()
    c = Canvas(img)
    st = frame_state(f)
    if cape:
        st = squeezed(st)

    # chimney smoke: 3 puffs, each living 40 frames
    for k in range(3):
        t = ((f + k * 40) % 120) / 120 * 3 % 1.0 if False else ((f + k * 40) % 120) / 40.0
        if t < 1:
            sx = 288 + math.sin(t * 5 + k) * 3 + t * 10
            sy = 150 - t * 34
            r = 2 + t * 4
            a = int(150 * (1 - t))
            for y in range(int(sy - r), int(sy + r) + 1):
                for x in range(int(sx - r), int(sx + r) + 1):
                    if math.hypot(x - sx, y - sy) <= r:
                        c.put(x, y, (214, 220, 240), a)

    # christmas lights along the roof edge
    peak_x, edge_y = roof
    colors = [(255, 70, 80), (255, 210, 70), (80, 220, 120), (90, 160, 255), (255, 140, 230)]
    for i, x in enumerate(range(peak_x - 30, peak_x + 31, 5)):
        sag = 2 + round(math.sin((x - peak_x) / 5 * math.pi) * 1)
        col = colors[i % len(colors)]
        on = ((f // 4) + i) % 5 != 0
        c.put(x, edge_y + sag, col if on else mix(col, (40, 40, 60), 0.6))
        c.put(x, edge_y + sag + 1, col if on else mix(col, (40, 40, 60), 0.6))
        if on:
            for dx, dy in ((1, 0), (-1, 0), (0, -1), (0, 2), (1, 1), (-1, 1)):
                c.put(x + dx, edge_y + sag + dy, col, 70)

    draw_ornaments(c, f)

    # snowman (or what there is of it)
    if not st["gone"]:
        bx, br, broll = st["base"]
        shadow(c, bx, GROUND, br + 2)
        snowball(c, bx, GROUND - br + 1, br, broll)
        mid = st["mid"]
        if mid[0] in ("ground", "roll"):
            r = mid[2]
            shadow(c, mid[1], GROUND, r + 1)
            snowball(c, mid[1], GROUND - r + 1, r, mid[3] if mid[0] == "roll" else 0)
        elif mid[0] in ("air", "on"):
            snowball(c, mid[1], mid[2], MID_R)
        head = st["head"]
        if head and head[0] == "ground":
            shadow(c, head[1], GROUND, head[2] + 1)
            snowball(c, head[1], GROUND - head[2] + 1, head[2], (f - 58) * 0.6)
        elif head and head[0] in ("air", "on"):
            snowball(c, head[1], head[2], HEAD_R)
        if head and head[0] == "on":
            hx, hy = SNOWMAN_X, HEAD_CY
            wob = 0
            if 100 <= f < 106:
                wob = (1, -1)[f % 2]
            if f >= 82:  # coal eyes and smile
                for ex in (-3, 2):
                    c.rect(hx + ex + wob, hy - 2, 2, 2, (30, 30, 40))
                for sx, sy in ((-3, 2), (-2, 3), (-1, 3), (0, 3), (1, 3), (2, 2)):
                    c.put(hx + sx + wob, hy + sy, (40, 40, 52))
            if f >= 84:  # carrot nose
                for i in range(5):
                    c.put(hx + i + wob, hy, (244, 132, 40))
                    if i < 3:
                        c.put(hx + i + wob, hy + 1, (206, 96, 28))
            if f >= 88:  # scarf
                sw = (f // 3) % 2
                c.rect(hx - 8, hy + HEAD_R - 2, 16, 3, (210, 40, 52))
                c.rect(hx - 8, hy + HEAD_R - 2, 16, 1, (240, 80, 90))
                c.rect(hx + 3 + sw, hy + HEAD_R, 3, 7, (180, 30, 44))
            if f >= 90:  # stick arms
                for i in range(9):
                    c.put(SNOWMAN_X - MID_R - i, MID_CY - i // 2, (110, 70, 40))
                    c.put(SNOWMAN_X + MID_R + i, MID_CY - i // 2 - (1 if i > 6 else 0), (110, 70, 40))
                c.put(SNOWMAN_X - MID_R - 7, MID_CY - 5, (110, 70, 40))
                c.put(SNOWMAN_X + MID_R + 6, MID_CY - 5, (110, 70, 40))
            if f >= 86:  # coal buttons
                for by in (-4, 0, 4):
                    c.rect(SNOWMAN_X - 1, MID_CY + by, 2, 2, (30, 30, 40))
        if 90 <= f < 104:
            for i, (dx, dy) in enumerate(((-22, -40), (20, -46), (26, -20), (-26, -16))):
                sparkle(c, SNOWMAN_X + dx, HEAD_CY + dy + 30, f // 2 + i)
    for p in (PUFF_LAND_MID, PUFF_LAND_HEAD, PUFF_POOF):
        p.draw(c, f)

    # characters
    shadow(c, st["vx"], GROUND, 9)
    shadow(c, st["lx"], GROUND, 9)
    paste_char(c, character(sprites["v"], "green", st["vpose"]), st["vx"], GROUND + 1, 1 if f < 108 else -1)
    paste_char(c, character(sprites["l"], "red", st["lpose"]), st["lx"], GROUND + 1, -1 if f < 108 else 1)
    mid = st["mid"]
    if mid[0] == "held":
        snowball(c, mid[1], mid[2], MID_R)
    return img


# ---------------------------------------------------------------- cape (owner + admins)

CAPE_SCALE = 12                      # HD cape layout 64x32 x 12: the front face is 120x192 pixels
CAPE_FW, CAPE_FH = 10 * CAPE_SCALE, 16 * CAPE_SCALE
CAPE_X, CAPE_Y = 329, 50             # the part of the scene on the cape: both builders and the snowman
CAPE_FRAMES, CAPE_STEP = 60, 2       # every 2nd scene frame, shown 200 ms each by the mod (CapeCatalog)
COSMETICS = HERE.parents[1] / "cosmetics"
MOD_CAPES = HERE.parents[1] / "mod" / "src" / "main" / "resources" / "assets" / "rclient" / "textures" / "capes"


def cape_snow(c, f):
    """Pixel snow falling over the cape, looping with the 60 frames."""
    rnd = random.Random(21)
    for _ in range(26):
        x0, y0 = rnd.randrange(CAPE_FW), rnd.randrange(CAPE_FH)
        k = rnd.choice((1, 1, 2))               # whole screens fallen per loop, so it loops
        size = 1 if k == 1 else 2
        y = (y0 + f * CAPE_FH * k / CAPE_FRAMES) % CAPE_FH
        x = (x0 + math.sin(f / CAPE_FRAMES * 2 * math.pi * 2 + x0) * 2) % CAPE_FW
        c.rect(x, y, size, size, (255, 255, 255), 210 if size == 2 else 160)


def cape_texture(front):
    """HD vanilla cape layout (as in cosmetics/make-special-capes.py): front at (1,1), back mirrored and darker,
    edges, elytra at x22..45."""
    S = CAPE_SCALE
    tex = Image.new("RGBA", (64 * S, 32 * S), (0, 0, 0, 0))
    edge = front.resize((1, 1)).getpixel((0, 0))
    back = front.transpose(Image.FLIP_LEFT_RIGHT)
    back = Image.blend(back, Image.new("RGBA", back.size, (0, 0, 0, 255)), 0.35)
    tex.paste(front, (1 * S, 1 * S))
    tex.paste(back, (12 * S, 1 * S))
    c = Canvas(tex)
    c.rect(0, 1 * S, 1 * S, 16 * S, edge)
    c.rect(11 * S, 1 * S, 1 * S, 16 * S, edge)
    c.rect(1 * S, 0, 20 * S, 1 * S, edge)
    wing = front.resize((10 * S, 20 * S), Image.NEAREST)
    tex.paste(wing, (24 * S, 2 * S))
    tex.paste(wing.transpose(Image.FLIP_LEFT_RIGHT), (34 * S, 2 * S))
    c.rect(22 * S, 0, 24 * S, 2 * S, edge)
    return tex


def make_cape(bg, roof, sprites):
    for d in (COSMETICS / "capes", COSMETICS / "previews", MOD_CAPES):
        d.mkdir(parents=True, exist_ok=True)
    for n in range(CAPE_FRAMES):
        frame = draw_frame(bg, roof, n * CAPE_STEP, sprites, cape=True)
        front = frame.crop((CAPE_X, CAPE_Y, CAPE_X + CAPE_FW, CAPE_Y + CAPE_FH)).convert("RGBA")
        cape_snow(Canvas(front), n)
        tex = cape_texture(front)
        for d in (COSMETICS / "capes", MOD_CAPES):
            tex.save(d / f"cape_snowman_{n}.png", optimize=True)
        if n == 45:  # the finished snowman: still texture and wardrobe preview
            for d in (COSMETICS / "capes", MOD_CAPES):
                tex.save(d / "cape_snowman.png", optimize=True)
            front.resize((CAPE_FW, CAPE_FH), Image.NEAREST).save(COSMETICS / "previews" / "cape_snowman.png")
    print("cape_snowman:", CAPE_FRAMES, "frames", tex.size)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    bg, roof = make_background()
    sprites = {"l": skin_parts(HERE / "skins" / "LilReaper6.png"), "v": VETRIXX}
    still = bg.convert("RGB")
    still.save(OUT / "solar_winter.png", optimize=True)

    rows = math.ceil(FRAMES / COLS)
    sheet = Image.new("RGB", (RW * COLS, RH * rows))
    preview = []
    for f in range(FRAMES):
        frame = draw_frame(bg, roof, f, sprites)
        cell = frame.crop((RX, RY, RX + RW, RY + RH)).convert("RGB")
        sheet.paste(cell, ((f % COLS) * RW, (f // COLS) * RH))
        preview.append(frame.convert("RGB").resize((W * 2, H * 2), Image.NEAREST))
    # still image ≠ frame 0 outside the region? keep them identical: the background has no lights/smoke
    sheet.save(OUT / "solar_winter_frames.png", optimize=True)
    preview[0].save(HERE / "preview.gif", save_all=True, append_images=preview[1:], duration=1000 // FPS,
                    loop=0)
    preview[86].save(HERE / "preview.png")
    make_cape(bg, roof, sprites)
    print("background", (OUT / "solar_winter.png").stat().st_size, "frames",
          (OUT / "solar_winter_frames.png").stat().st_size, sheet.size)


if __name__ == "__main__":
    main()
