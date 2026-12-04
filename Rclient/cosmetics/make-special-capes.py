"""Solar Client special capes: animated, not for sale, only unlocked by a player tag (or for one player).
    python make-special-capes.py
  cape_beta   - players tagged "Beta Tester"
  cape_admin  - players tagged "Admin"
  cape_owner  - the "Owner" tag: a mini LilReaper6 (his own skin) climbs a big gold S
  cape_myval  - only myval_peta: a raccoon cape
Output, like make-anim-capes.py:
  capes/<id>_<n>.png  -> mod (assets/rclient/textures/capes/); HD vanilla cape layout (64x32 x SCALE)
  previews/<id>.png   -> launcher wardrobe and website (frame 0 of the front)
16 frames: the mod shows one every 125 ms, a 2 second loop (CapeCatalog.ANIMATED).
"""
import math
import os

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
FRAMES = 16
SCALE = 10                      # 64x32 -> 640x320: the front face is 100x160 pixels
FW, FH = 10 * SCALE, 16 * SCALE
SKIN = os.path.join(HERE, "special", "owner-skin.png")   # LilReaper6's skin (fetched once, see README)
FONT = os.path.join(HERE, "..", "..", "OneLauncher-src", "packages", "oneclient_app", "assets", "fonts", "Poppins", "Poppins-Bold.ttf")


def hexc(s):
    s = s.lstrip("#")
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def font(size):
    return ImageFont.truetype(FONT, size)


def greek(size):
    """Poppins has no Greek letters: the beta symbol uses Segoe UI (Windows) or DejaVu."""
    for path in ("C:/Windows/Fonts/segoeuib.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"):
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return font(size)


def sparkles(img, f, seed, color, count=14):
    """Twinkling stars: each one blinks at its own phase."""
    d = ImageDraw.Draw(img)
    for i in range(count):
        x = (i * 37 + seed * 11) % FW
        y = (i * 53 + seed * 7) % FH
        phase = (f + i * 3) % FRAMES
        a = max(0.0, math.sin(phase / FRAMES * 2 * math.pi))
        if a < 0.25:
            continue
        r = 1 + round(a * 2)
        c = mix((0, 0, 0), color, a)
        d.line((x - r, y, x + r, y), fill=c)
        d.line((x, y - r, x, y + r), fill=c)


# ---------------------------------------------------------------- beta tester
def beta(f):
    img = Image.new("RGBA", (FW, FH), hexc("0B1026"))
    d = ImageDraw.Draw(img)
    # vertical gradient
    for y in range(FH):
        d.line((0, y, FW, y), fill=mix(hexc("0B1026"), hexc("1D2A6B"), y / FH))
    # caution stripes at top and bottom, scrolling
    shift = f * 4
    for band_y in (0, FH - 18):
        for x in range(-40, FW + 40, 16):
            x0 = x + shift % 16
            d.polygon([(x0, band_y), (x0 + 8, band_y), (x0 + 8 + 18, band_y + 18), (x0 + 18, band_y + 18)], fill=hexc("FFC400"))
        d.line((0, band_y, FW, band_y), fill=hexc("111111"), width=1)
    # moving scanline
    sy = 20 + (f * 8) % (FH - 40)
    for dy in range(-3, 4):
        d.line((0, sy + dy, FW, sy + dy), fill=mix(hexc("1D2A6B"), hexc("6FE3FF"), 1 - abs(dy) / 4))
    # pulsing beta symbol
    glow = 0.5 + 0.5 * math.sin(f / FRAMES * 2 * math.pi)
    d.text((FW / 2, FH / 2 - 6), "β", font=greek(int(66 + 6 * glow)), fill=mix(hexc("FFC400"), hexc("FFF6C8"), glow), anchor="mm")
    d.text((FW / 2, FH / 2 + 42), "BETA", font=font(18), fill=hexc("FFF6C8"), anchor="mm")
    d.text((FW / 2, FH / 2 + 60), "TESTER", font=font(11), fill=hexc("9FB4FF"), anchor="mm")
    sparkles(img, f, 1, hexc("9FE8FF"), 10)
    return img


# ---------------------------------------------------------------- admin
def admin(f):
    img = Image.new("RGBA", (FW, FH), hexc("12030A"))
    d = ImageDraw.Draw(img)
    for y in range(FH):
        d.line((0, y, FW, y), fill=mix(hexc("2A0611"), hexc("0A0205"), y / FH))
    # energy running around the edge
    per = 2 * (FW + FH)
    head = f / FRAMES * per
    for k in range(0, per, 2):
        dist = (head - k) % per
        if dist > 70:
            continue
        a = 1 - dist / 70
        if k < FW:
            x, y = k, 2
        elif k < FW + FH:
            x, y = FW - 3, k - FW
        elif k < 2 * FW + FH:
            x, y = FW - (k - FW - FH), FH - 3
        else:
            x, y = 2, FH - (k - 2 * FW - FH)
        d.rectangle((x - 2, y - 2, x + 2, y + 2), fill=mix(hexc("2A0611"), hexc("FF5A3C"), a))
    # shield
    pulse = 0.5 + 0.5 * math.sin(f / FRAMES * 2 * math.pi)
    cx, top = FW / 2, 38
    shield = [(cx - 30, top), (cx + 30, top), (cx + 30, top + 40), (cx, top + 72), (cx - 30, top + 40)]
    d.polygon([(x, y - 3) for x, y in shield], fill=mix(hexc("7A0F1E"), hexc("FF7A3C"), pulse))
    d.polygon([(x, y) for x, y in shield], fill=hexc("B3122A"))
    inner = [(cx - 22, top + 6), (cx + 22, top + 6), (cx + 22, top + 38), (cx, top + 62), (cx - 22, top + 38)]
    d.polygon(inner, fill=hexc("3A0710"))
    d.text((cx, top + 30), "A", font=font(34), fill=mix(hexc("FFC400"), hexc("FFF3C4"), pulse), anchor="mm")
    d.text((cx, FH - 34), "ADMIN", font=font(18), fill=hexc("FFE0D0"), anchor="mm")
    sparkles(img, f, 4, hexc("FF9A6A"), 8)
    return img


# ---------------------------------------------------------------- owner: LilReaper6 runs on a big crown
def skin_parts():
    s = Image.open(SKIN).convert("RGBA")
    def part(x, y, w, h, ox=None, oy=None):
        p = s.crop((x, y, x + w, y + h))
        if ox is not None:  # second layer (hat, jacket...)
            o = s.crop((ox, oy, ox + w, oy + h))
            p.alpha_composite(o)
        return p
    return {
        "head": part(8, 8, 8, 8, 40, 8),
        "body": part(20, 20, 8, 12, 20, 36),
        "rarm": part(44, 20, 4, 12, 44, 36),
        "larm": part(36, 52, 4, 12, 52, 52),
        "rleg": part(4, 20, 4, 12, 4, 36),
        "lleg": part(20, 52, 4, 12, 4, 52),
    }


def figure(parts, pose, t):
    """LilReaper6 seen from the front, 16x32. pose: run (legs and arms swing), climb (arms up), wave."""
    fig = Image.new("RGBA", (16, 34), (0, 0, 0, 0))
    swing = round(2 * math.sin(t * 2 * math.pi))
    if pose == "run":
        fig.alpha_composite(parts["rleg"], (4, 20 + max(0, swing)))
        fig.alpha_composite(parts["lleg"], (8, 20 + max(0, -swing)))
        fig.alpha_composite(parts["rarm"], (0, 8 + max(0, -swing)))
        fig.alpha_composite(parts["larm"], (12, 8 + max(0, swing)))
    elif pose == "climb":
        fig.alpha_composite(parts["rleg"], (4, 20 + max(0, swing)))
        fig.alpha_composite(parts["lleg"], (8, 20 + max(0, -swing)))
        up = parts["rarm"].rotate(180)
        fig.alpha_composite(up, (0, max(0, -2 + swing)))
        fig.alpha_composite(parts["larm"].rotate(180), (12, max(0, -2 - swing)))
    else:  # wave on the top
        fig.alpha_composite(parts["rleg"], (4, 20))
        fig.alpha_composite(parts["lleg"], (8, 20))
        fig.alpha_composite(parts["rarm"], (0, 8))
        fig.alpha_composite(parts["larm"].rotate(180 if t % 0.5 < 0.25 else 160, expand=False), (12, 0))
    fig.alpha_composite(parts["body"], (4, 8))
    fig.alpha_composite(parts["head"], (4, 0))
    return fig


FIG_SCALE = 1.0                 # a mini LilReaper6 (16x34 plus a 2 px outline)
S_WIDTH = 16                    # thickness of the big S
# The big S is two arcs: the top one opens to the right, the bottom one to the left (screen y grows downwards).
S_TOP, S_BOTTOM, S_R = (50, 62), (50, 106), 22


def s_point(u):
    """Point on the middle line of the big S, u = 0 at its lower-left end .. 1 at its upper-right end."""
    if u < 0.5:   # bottom arc: lower-left end -> under the bottom -> right side -> the middle
        a = math.radians(-160 + (u / 0.5) * 250)          # -160 .. 90 degrees
        cx, cy = S_BOTTOM
    else:         # top arc: the middle -> left side -> over the top -> upper-right end
        a = math.radians(270 - ((u - 0.5) / 0.5) * 250)   # 270 .. 20 degrees
        cx, cy = S_TOP
    return cx + S_R * math.cos(a), cy - S_R * math.sin(a)


def big_s(d):
    """A thick gold S with a dark edge and a highlight, drawn along s_point."""
    gold, dark, shine = hexc("FFB300"), hexc("6B3F00"), hexc("FFE58A")
    pts = [s_point(i / 200) for i in range(201)]
    for w, c in ((S_WIDTH + 4, dark), (S_WIDTH, gold), (S_WIDTH - 10, shine)):
        r = w / 2
        for x, y in pts:
            d.ellipse((x - r, y - r, x + r, y + r), fill=c)
    for x, y in pts[::4]:
        d.point((x - 3, y - 3), fill=hexc("FFF6D0"))


def owner_path(t):
    """LilReaper6 climbs the S from its lower-left end to its upper-right end, then waves there."""
    climb = 13 / FRAMES
    u = min(1.0, t / climb)
    x, y = s_point(u)
    if t >= climb:
        return x, y, "wave", (t - climb) / (1 - climb)
    # steep parts of the S are climbed, flat parts are run along
    x2, y2 = s_point(min(1.0, u + 0.02))
    steep = abs(y2 - y) > abs(x2 - x)
    return x, y, "climb" if steep else "run", t * 6


def owner(f, parts):
    img = Image.new("RGBA", (FW, FH), hexc("14061F"))
    d = ImageDraw.Draw(img)
    for y in range(FH):
        d.line((0, y, FW, y), fill=mix(hexc("2B0B45"), hexc("0A0410"), y / FH))
    sparkles(img, f, 7, hexc("FFE680"), 16)
    big_s(d)
    t = f / FRAMES
    x, y, pose, pt = owner_path(t)
    fig = figure(parts, pose, pt)
    fig = fig.resize((round(fig.width * FIG_SCALE), round(fig.height * FIG_SCALE)), Image.NEAREST)
    outline = Image.new("RGBA", (fig.width + 4, fig.height + 4), (0, 0, 0, 0))
    shadow = Image.new("RGBA", fig.size, hexc("1A0826"))
    shadow.putalpha(fig.getchannel("A"))
    for ox, oy in ((0, 2), (4, 2), (2, 0), (2, 4), (0, 0), (4, 4), (0, 4), (4, 0)):
        outline.alpha_composite(shadow, (ox, oy))
    outline.alpha_composite(fig, (2, 2))
    # feet on the S: the figure stands on the middle line of the letter
    img.alpha_composite(outline, (round(x - outline.width / 2), round(y - outline.height + 6)))
    d.text((FW / 2, FH - 11), "OWNER", font=font(14), fill=hexc("FFE680"), anchor="mm")
    return img


# ---------------------------------------------------------------- myval_peta: raccoon
def myval(f):
    grey, light, black, white = hexc("6E6A66"), hexc("A8A29C"), hexc("1E1C1B"), hexc("F2EFEA")
    img = Image.new("RGBA", (FW, FH), grey)
    d = ImageDraw.Draw(img)
    # tail rings sliding down the lower half
    shift = (f * 3) % 24
    for y in range(70 - 24 + shift, FH, 24):
        d.rectangle((0, y, FW, y + 11), fill=black)
    d.rectangle((0, 0, FW, 74), fill=light)
    # raccoon face: ears, mask, eyes that blink, nose
    cx = FW / 2
    d.polygon([(cx - 34, 26), (cx - 22, 6), (cx - 12, 24)], fill=grey)
    d.polygon([(cx + 34, 26), (cx + 22, 6), (cx + 12, 24)], fill=grey)
    d.ellipse((cx - 38, 14, cx + 38, 72), fill=white)
    d.polygon([(cx - 36, 36), (cx - 6, 30), (cx, 44), (cx + 6, 30), (cx + 36, 36), (cx + 30, 52), (cx, 48), (cx - 30, 52)], fill=black)
    blink = f in (11, 12)
    for ex in (cx - 16, cx + 16):
        if blink:
            d.line((ex - 5, 41, ex + 5, 41), fill=white, width=2)
        else:
            d.ellipse((ex - 5, 36, ex + 5, 46), fill=white)
            d.ellipse((ex - 2, 38, ex + 3, 44), fill=black)
    d.ellipse((cx - 5, 54, cx + 5, 61), fill=black)
    d.text((cx, FH - 14), "myval_peta", font=font(12), fill=white, anchor="mm")
    return img


# ---------------------------------------------------------------- cape texture layout
def cape_texture(front):
    """HD vanilla cape layout: front at (1,1), back (mirrored, darker) at (12,1), edges, elytra at x22..45."""
    tex = Image.new("RGBA", (64 * SCALE, 32 * SCALE), (0, 0, 0, 0))
    edge = front.resize((1, 1)).getpixel((0, 0))
    back = front.transpose(Image.FLIP_LEFT_RIGHT)
    back = Image.blend(back, Image.new("RGBA", back.size, (0, 0, 0, 255)), 0.35)
    tex.paste(front, (1 * SCALE, 1 * SCALE))
    tex.paste(back, (12 * SCALE, 1 * SCALE))
    ImageDraw.Draw(tex).rectangle((0, 1 * SCALE, 1 * SCALE - 1, 17 * SCALE - 1), fill=edge)
    ImageDraw.Draw(tex).rectangle((11 * SCALE, 1 * SCALE, 12 * SCALE - 1, 17 * SCALE - 1), fill=edge)
    ImageDraw.Draw(tex).rectangle((1 * SCALE, 0, 21 * SCALE - 1, 1 * SCALE - 1), fill=edge)
    # elytra: the same picture, squeezed into the wing area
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
    parts = skin_parts()
    makers = {
        "cape_beta": beta,
        "cape_admin": admin,
        "cape_owner": lambda f: owner(f, parts),
        "cape_myval": myval,
    }
    for cid, make in makers.items():
        for f in range(FRAMES):
            front = make(f).convert("RGBA")
            cape_texture(front).save(os.path.join(out, f"{cid}_{f}.png"))
            if f == 0:
                front.resize((FW * 12 // SCALE, FH * 12 // SCALE), Image.NEAREST).save(os.path.join(prev, f"{cid}.png"))
                cape_texture(front).save(os.path.join(out, f"{cid}.png"))
    print("made", ", ".join(makers))


if __name__ == "__main__":
    main()
