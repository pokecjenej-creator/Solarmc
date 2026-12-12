"""Update banner for the automatic news post: release.ps1 runs it for every version.
    python make-banner.py <version> <out.png> [notes]
Dark sunrise background, the Solar sun, "SOLAR CLIENT <version>" and up to three lines of the notes.
"""
import os
import random
import re
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
SITE = os.path.join(HERE, "..", "website", "assets")
W, H = 1200, 420


def font(name, size):
    return ImageFont.truetype(os.path.join(SITE, "fonts", name), size)


def main():
    version, out = sys.argv[1], sys.argv[2]
    notes = sys.argv[3] if len(sys.argv) > 3 else ""

    img = Image.new("RGB", (W, H))
    px = img.load()
    top, mid, low = (16, 8, 22), (58, 20, 46), (255, 122, 26)
    for y in range(H):
        t = y / (H - 1)
        c = [int(top[i] + (mid[i] - top[i]) * min(1, t * 1.4)) for i in range(3)]
        if t > 0.6:
            k = (t - 0.6) / 0.4
            c = [int(c[i] + (low[i] - c[i]) * k * 0.55) for i in range(3)]
        for x in range(W):
            px[x, y] = tuple(c)

    # the last stars of the night (fixed seed: the same picture every run)
    rnd = random.Random(7)
    d0 = ImageDraw.Draw(img)
    for _ in range(70):
        x, y = rnd.randrange(W), rnd.randrange(0, 230)
        a = rnd.randrange(90, 230)
        s = 2 if rnd.random() < 0.8 else 3
        d0.rectangle((x, y, x + s - 1, y + s - 1), fill=(min(255, 40 + a), min(255, 30 + a), min(255, 20 + a * 3 // 4)))

    # glowing sun on the right, half under the horizon
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    g = ImageDraw.Draw(glow)
    cx, cy, r = 930, 330, 150
    for k in range(6, 0, -1):
        g.ellipse((cx - r - k * 22, cy - r - k * 22, cx + r + k * 22, cy + r + k * 22), fill=(255, 170, 40, 14))
    glow = glow.filter(ImageFilter.GaussianBlur(18))
    img.paste(glow, (0, 0), glow)
    d = ImageDraw.Draw(img)
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(255, 196, 0))
    d.ellipse((cx - r * 0.6, cy - r * 0.75, cx + r * 0.3, cy + r * 0.15), fill=(255, 224, 102))
    # sea with reflection streaks
    d.rectangle((0, 360, W, H), fill=(26, 15, 28))
    for i, y in enumerate(range(366, H, 9)):
        half = 120 - i * 14
        if half > 10:
            d.rectangle((cx - half, y, cx + half, y + 3), fill=(255, 196 - i * 12, 0))

    icon = Image.open(os.path.join(SITE, "icon.png")).convert("RGBA").resize((76, 76), Image.LANCZOS)
    img.paste(icon, (64, 56), icon)
    d.text((156, 66), "SOLAR CLIENT", font=font("Poppins-Bold.ttf", 34), fill=(255, 243, 196))
    d.text((60, 140), f"Update {version}", font=font("Poppins-ExtraBold.ttf", 92), fill=(255, 196, 0))
    lines = [l.strip().lstrip("-* ").strip() for l in notes.splitlines() if l.strip() and not l.strip().startswith("#")]
    # "Launcher: ..." prefixes read as noise in three short lines
    lines = [re.sub(r"^(Launcher|Game|In game|Mod):\s*", "", l, flags=re.I) for l in lines]
    lines = [l[:1].upper() + l[1:] for l in lines]
    small = font("Poppins-Medium.ttf", 24)
    for i, line in enumerate(lines[:3]):
        if len(line) > 48:
            line = line[:46].rstrip() + "..."
        y = 268 + i * 34
        cy0 = y + 17
        d.polygon([(70, cy0 - 6), (76, cy0), (70, cy0 + 6), (64, cy0)], fill=(255, 122, 26))
        d.text((88, y), line, font=small, fill=(255, 243, 196))
    # every update is built for all three systems
    chip = font("Poppins-Bold.ttf", 18)
    x = W - 48
    for name in reversed(["Windows", "macOS", "Linux"]):
        w = d.textlength(name, font=chip) + 28
        x -= w
        d.rounded_rectangle((x, 56, x + w, 92), radius=18, outline=(255, 196, 0), width=2, fill=(42, 22, 38))
        d.text((x + 14, 61), name, font=chip, fill=(255, 196, 0))
        x -= 10
    img.save(out, optimize=True)
    print(out)


if __name__ == "__main__":
    main()
