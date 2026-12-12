"""The link preview for solarmc.fun (Discord, X, WhatsApp...): 1200 x 630, written to website/assets/og.png.
    python Rclient/release/make-og-image.py
Same sunrise as the update banners (make-banner.py): night sky, the sun half under the sea, the Solar icon,
the name and one line about the client.
"""
import os
import random

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
SITE = os.path.join(HERE, "..", "website", "assets")
W, H = 1200, 630
SEA = 520
TOP, MID, LOW = (16, 8, 22), (58, 20, 46), (255, 122, 26)
SUN, PALE, CREAM, NIGHT = (255, 196, 0), (255, 224, 102), (255, 243, 196), (26, 15, 28)


def font(name: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(os.path.join(SITE, "fonts", name), size)


def main() -> None:
    img = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(img)
    for y in range(SEA):
        t = y / (SEA - 1)
        c = [TOP[i] + (MID[i] - TOP[i]) * min(1, t * 1.4) for i in range(3)]
        if t > 0.6:
            k = (t - 0.6) / 0.4
            c = [c[i] + (LOW[i] - c[i]) * k * 0.6 for i in range(3)]
        d.line([(0, y), (W, y)], fill=tuple(int(v) for v in c))

    # the last stars of the night (fixed seed: the same picture every run)
    rnd = random.Random(11)
    for _ in range(110):
        x, y = rnd.randrange(W), rnd.randrange(0, 330)
        a = rnd.randrange(90, 230)
        s = 2 if rnd.random() < 0.8 else 3
        d.rectangle((x, y, x + s - 1, y + s - 1), fill=(min(255, 40 + a), min(255, 30 + a), min(255, 20 + a * 3 // 4)))

    # the sun on the right, half under the horizon, in a soft glow
    cx, cy, r = 1000, SEA - 20, 175
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    g = ImageDraw.Draw(glow)
    for k in range(7, 0, -1):
        g.ellipse((cx - r - k * 24, cy - r - k * 24, cx + r + k * 24, cy + r + k * 24), fill=(255, 170, 40, 14))
    glow = glow.filter(ImageFilter.GaussianBlur(20))
    img.paste(glow, (0, 0), glow)
    d = ImageDraw.Draw(img)
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=SUN)
    d.ellipse((cx - r * 0.6, cy - r * 0.75, cx + r * 0.3, cy + r * 0.15), fill=PALE)
    # sea with the sun's reflection
    d.rectangle((0, SEA, W, H), fill=NIGHT)
    for i, y in enumerate(range(SEA + 8, H, 11)):
        half = 150 - i * 15
        if half > 10:
            d.rectangle((cx - half, y, cx + half, y + 4), fill=(255, max(0, 196 - i * 14), 0))

    icon = Image.open(os.path.join(SITE, "icon.png")).convert("RGBA").resize((96, 96), Image.LANCZOS)
    img.paste(icon, (80, 120), icon)
    d.text((196, 128), "SOLAR CLIENT", font=font("Poppins-Bold.ttf", 40), fill=CREAM)
    d.text((196, 178), "solarmc.fun", font=font("Poppins-Medium.ttf", 24), fill=(255, 196, 0))
    d.text((80, 262), "Free Minecraft launcher", font=font("Poppins-ExtraBold.ttf", 60), fill=(255, 255, 255))
    small = font("Poppins-Medium.ttf", 28)
    for i, line in enumerate(["Performance mods preinstalled, more FPS", "Cosmetics you earn by playing. No cheats."]):
        d.text((80, 352 + i * 44), line, font=small, fill=CREAM)

    out = os.path.join(SITE, "og.png")
    img.save(out, optimize=True)
    print(out, os.path.getsize(out) // 1024, "KB")


if __name__ == "__main__":
    main()
