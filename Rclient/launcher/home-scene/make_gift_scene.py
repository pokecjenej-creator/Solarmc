"""The second winter scene: LilReaper6 and VETRIXX swap Christmas presents by the tree.

Same background, size and animated region as make_scene.py (the snowman), so the launcher plays the two
one after the other. Both scenes start and end with VETRIXX at x 330 and LilReaper6 at x 456.
Outputs, into OneLauncher-src/packages/oneclient_app/assets/backgrounds/:
  solar_gifts_frames.png   FRAMES cells of REGION size, COLS per row
and gifts_preview.gif / gifts_preview.png next to this script.
Run: python make_gift_scene.py
"""
import math
import random

from PIL import Image

import make_scene as ms
from make_scene import (COLS, FPS, FRAMES, GROUND, HERE, OUT, RH, RW, RX, RY, W, H, Canvas, character, ease,
                        lerp, mix, paste_char, seg, shadow, sparkle)

V_HOME, L_HOME = 330, 456          # where the snowman scene starts and ends
V_SPOT, L_SPOT = 352, 424          # where they stand to swap
HAND_DX, HAND_Y = 17, GROUND - 13  # a held present's centre, from the holder's x (facing the other)

GIFTS = {
    # box, box shade, ribbon, ribbon shade
    "red": ((206, 40, 52), (150, 26, 38), (255, 212, 72), (214, 160, 40)),
    "blue": ((52, 110, 214), (34, 74, 160), (240, 244, 255), (180, 196, 230)),
}
HEART = [".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."]
CONFETTI = [(255, 70, 80), (255, 210, 70), (80, 220, 120), (90, 160, 255), (255, 140, 230), (255, 255, 255)]


def present(c, cx, cy, kind, lid=0.0, open_=False):
    """A 10x9 present centred on (cx, cy). lid lifts the lid by that many pixels; open_ hides it."""
    box, shade, rib, rib_d = GIFTS[kind]
    x0, y0 = int(cx) - 5, int(cy) - 3
    c.rect(x0, y0, 10, 7, box)
    c.rect(x0 + 7, y0, 3, 7, shade)
    c.rect(x0 + 4, y0, 2, 7, rib)
    c.rect(x0, y0 + 6, 10, 1, shade)
    for x in range(x0 - 1, x0 + 11):  # outline
        c.put(x, y0 + 7, ms.OUTLINE)
    for y in range(y0, y0 + 7):
        c.put(x0 - 1, y, ms.OUTLINE)
        c.put(x0 + 10, y, ms.OUTLINE)
    if open_:
        c.rect(x0, y0, 10, 1, mix(box, (20, 10, 20), 0.5))  # the dark inside
        return
    ly = y0 - 3 - int(lid)
    c.rect(x0 - 1, ly, 12, 3, box)
    c.rect(x0 + 8, ly, 3, 3, shade)
    c.rect(x0 + 4, ly, 2, 3, rib)
    for x in range(x0 - 1, x0 + 11):
        c.put(x, ly - 1, ms.OUTLINE)
    # bow
    for dx, dy in ((-2, -2), (-1, -3), (2, -2), (1, -3), (0, -2), (1, -2)):
        c.put(x0 + 4 + dx, ly + dy, rib if dy == -2 else rib_d)


def lid_flight(c, cx, cy, kind, t):
    """The lid of an opened present flying up and tumbling down beside it (t 0..1)."""
    box, shade, rib, _ = GIFTS[kind]
    x = cx + t * 9
    y = cy - 6 - math.sin(t * math.pi) * 16 + t * 10
    tilt = int(t * 3)
    for i in range(12):
        yy = y + (i * tilt) // 6
        c.put(x - 6 + i, yy, box if i < 9 else shade)
        c.put(x - 6 + i, yy + 1, rib if 4 <= i < 6 else box)


def heart(c, x, y, a, col=(255, 96, 150)):
    for j, row in enumerate(HEART):
        for i, ch in enumerate(row):
            if ch == "#":
                c.put(x + i, y + j, col if j or i % 3 else (255, 200, 220), a)


class Confetti:
    def __init__(self, seed, x, y, start, life=22, count=26):
        rnd = random.Random(seed)
        self.parts = [(x, y, rnd.uniform(-1.6, 1.6), rnd.uniform(-3.4, -1.4), rnd.choice(CONFETTI),
                       rnd.choice((1, 1, 2))) for _ in range(count)]
        self.start, self.life = start, life

    def draw(self, c, f):
        t = f - self.start
        if t < 0 or t >= self.life:
            return
        k = t / self.life
        for x, y, vx, vy, col, s in self.parts:
            px, py = x + vx * t, y + vy * t + 0.16 * t * t
            c.rect(px, py, s, 1 if (t + int(x)) % 3 == 0 else s, col, int(255 * (1 - k ** 2)))


BURST_V = Confetti(31, L_SPOT - HAND_DX, HAND_Y - 4, 50)
BURST_L = Confetti(32, V_SPOT + HAND_DX, HAND_Y - 4, 52)


def frame_state(f):
    """Positions and poses at frame f. VETRIXX starts with the red present, LilReaper6 with the blue one."""
    st = {"vface": 1, "lface": -1}
    if f < 18:  # walk to the swapping spots, presents in hand
        t = ease(seg(f, 0, 18))
        st["vx"], st["lx"] = lerp(V_HOME, V_SPOT, t), lerp(L_HOME, L_SPOT, t)
        pose = dict(arms="push", step=(f // 2) % 4)
        st["vpose"], st["lpose"] = pose, dict(pose)
    else:
        st["vx"], st["lx"] = V_SPOT, L_SPOT
        st["vpose"] = dict(arms="push", bob=(f // 5) % 2)
        st["lpose"] = dict(arms="push", bob=((f + 2) // 5) % 2)
    vh = (st["vx"] + HAND_DX, HAND_Y)
    lh = (st["lx"] - HAND_DX, HAND_Y)
    # the presents: red goes from VETRIXX to LilReaper6, blue the other way, in two crossing arcs
    if f < 28:
        st["red"], st["blue"] = ("held", *vh), ("held", *lh)
    elif f < 40:
        t = ease(seg(f, 28, 40))
        st["red"] = ("air", lerp(vh[0], lh[0], t), lerp(vh[1], lh[1], t) - math.sin(t * math.pi) * 24)
        st["blue"] = ("air", lerp(lh[0], vh[0], t), lerp(lh[1], vh[1], t) - math.sin(t * math.pi) * 14)
        st["vpose"] = dict(arms="up" if f < 33 else "push")
        st["lpose"] = dict(arms="up" if f < 34 else "push")
    else:
        st["red"], st["blue"] = ("held", *lh), ("held", *vh)
    # opening: the lid jiggles, then flies off
    st["lid_v"] = st["lid_l"] = 0.0
    st["open_v"] = st["open_l"] = False
    if 44 <= f < 50:
        st["lid_v"] = (0, 1, 2, 1)[f % 4]
        st["lid_l"] = (1, 0, 1, 2)[f % 4]
    if f >= 50:
        st["open_v"] = True  # VETRIXX holds the blue one
    if f >= 52:
        st["open_l"] = True
    # joy: cheering with the open presents put down at their feet
    if 64 <= f < 96:
        st["vpose"] = dict(arms="cheer", step=f // 2, bob=(f // 2) % 2 * -3)
        st["lpose"] = dict(arms="cheer", step=f // 2 + 1, bob=((f + 1) // 2) % 2 * -3)
        st["red"] = ("ground", lh[0] + 4, GROUND - 3)
        st["blue"] = ("ground", vh[0] - 4, GROUND - 3)
    if 96 <= f < 104:  # a wave goodbye... and pick them back up
        st["vpose"] = dict(arms="wave", step=f // 2)
        st["lpose"] = dict(arms="wave", step=f // 2 + 1)
        st["red"] = ("ground", lh[0] + 4, GROUND - 3)
        st["blue"] = ("ground", vh[0] - 4, GROUND - 3)
    if f >= 104:  # back home, carrying the opened presents
        t = ease(seg(f, 104, 119))
        st["vx"], st["lx"] = lerp(V_SPOT, V_HOME, t), lerp(L_SPOT, L_HOME, t)
        st["vface"], st["lface"] = -1, 1
        st["vpose"] = dict(arms="push", step=(f // 2) % 4)
        st["lpose"] = dict(arms="push", step=(f // 2) % 4)
        st["blue"] = ("held", st["vx"] - HAND_DX, HAND_Y)
        st["red"] = ("held", st["lx"] + HAND_DX, HAND_Y)
    return st


def draw_frame(bg, roof, f, sprites):
    img = bg.copy()
    c = Canvas(img)
    ms_lights(c, roof, f)
    ms.draw_ornaments(c, f)
    st = frame_state(f)

    # presents on the ground are behind the people
    for kind, key in (("red", "open_l"), ("blue", "open_v")):
        p = st[kind]
        if p[0] == "ground":
            shadow(c, p[1], GROUND, 6)
            present(c, p[1], p[2], kind, open_=st[key])

    shadow(c, st["vx"], GROUND, 9)
    shadow(c, st["lx"], GROUND, 9)
    paste_char(c, character(sprites["v"], "green", st["vpose"]), st["vx"], GROUND + 1, st["vface"])
    paste_char(c, character(sprites["l"], "red", st["lpose"]), st["lx"], GROUND + 1, st["lface"])

    for kind, lid, key in (("red", "lid_l", "open_l"), ("blue", "lid_v", "open_v")):
        p = st[kind]
        if p[0] in ("held", "air"):
            present(c, p[1], p[2], kind, lid=st[lid], open_=st[key])
    # lids flying off
    if 50 <= f < 62:
        lid_flight(c, V_SPOT + HAND_DX, HAND_Y, "blue", seg(f, 50, 62))
    if 52 <= f < 64:
        lid_flight(c, L_SPOT - HAND_DX, HAND_Y, "red", seg(f, 52, 64))
    BURST_V.draw(c, f)
    BURST_L.draw(c, f)
    # what was inside: a glowing star rising out of each present
    for i, (x, start) in enumerate(((V_SPOT + HAND_DX, 50), (L_SPOT - HAND_DX, 52))):
        t = f - start
        if 0 <= t < 30:
            y = HAND_Y - 8 - min(t, 12) * 1.6
            sparkle(c, x, y, t // 2 + i)
            sparkle(c, x, y, t // 2 + i + 1)
    # hearts floating up between them
    mid = (V_SPOT + L_SPOT) // 2
    for k in range(5):
        t = f - 62 - k * 7
        if 0 <= t < 30:
            a = int(255 * (1 - t / 30) ** 0.7)
            heart(c, mid - 3 + math.sin(t / 4 + k) * 5 + (k - 2) * 3, GROUND - 46 - t * 1.3, a)
    # sparkles around the tree while they cheer
    if 64 <= f < 100:
        for i, (dx, dy) in enumerate(((-14, -40), (12, -54), (16, -22), (-18, -26))):
            sparkle(c, ms.XMAS_TREE[0] + dx, ms.XMAS_TREE[1] + dy, f // 2 + i)
    return img


def ms_lights(c, roof, f):
    """The cabin's Christmas lights and chimney smoke, as in make_scene.draw_frame."""
    for k in range(3):
        t = ((f + k * 40) % 120) / 40.0
        if t < 1:
            sx = 288 + math.sin(t * 5 + k) * 3 + t * 10
            sy = 150 - t * 34
            r = 2 + t * 4
            a = int(150 * (1 - t))
            for y in range(int(sy - r), int(sy + r) + 1):
                for x in range(int(sx - r), int(sx + r) + 1):
                    if math.hypot(x - sx, y - sy) <= r:
                        c.put(x, y, (214, 220, 240), a)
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


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    bg, roof = ms.make_background()
    sprites = {"l": ms.skin_parts(HERE / "skins" / "LilReaper6.png"), "v": ms.VETRIXX}
    rows = math.ceil(FRAMES / COLS)
    sheet = Image.new("RGB", (RW * COLS, RH * rows))
    preview = []
    for f in range(FRAMES):
        frame = draw_frame(bg, roof, f, sprites)
        sheet.paste(frame.crop((RX, RY, RX + RW, RY + RH)).convert("RGB"), ((f % COLS) * RW, (f // COLS) * RH))
        preview.append(frame.convert("RGB").resize((W * 2, H * 2), Image.NEAREST))
    sheet.save(OUT / "solar_gifts_frames.png", optimize=True)
    preview[0].save(HERE / "gifts_preview.gif", save_all=True, append_images=preview[1:], duration=1000 // FPS,
                    loop=0)
    preview[70].save(HERE / "gifts_preview.png")
    print("gifts frames", (OUT / "solar_gifts_frames.png").stat().st_size, sheet.size)


if __name__ == "__main__":
    main()
