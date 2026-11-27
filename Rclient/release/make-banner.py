"""Update banner for the automatic news post: release.ps1 runs it for every version.
    python make-banner.py <version> <out.png> [notes]
Dark sunrise background, the Solar sun, "SOLAR CLIENT <version>" and up to three lines of the notes.
"""
import os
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
    small = font("Poppins-Medium.ttf", 24)
    for i, line in enumerate(lines[:3]):
        if len(line) > 50:
            line = line[:48].rstrip() + "..."
        d.text((66, 268 + i * 34), line, font=small, fill=(255, 243, 196))
    img.save(out, optimize=True)
    print(out)


if __name__ == "__main__":
    main()
