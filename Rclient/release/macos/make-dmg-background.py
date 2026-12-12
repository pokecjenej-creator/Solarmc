"""The Solar Client .dmg window background (600 x 400, plus @2x for Retina).

Writes OneLauncher-src/packages/oneclient_app/distribution/dmg-background.png, dmg-background@2x.png and
dmg-background.tiff (both sizes, which Finder picks from). The icons sit where Cargo.toml's
[package.metadata.packager.dmg] puts them: the app at (160, 190), Applications at (440, 190).

    python Rclient/release/macos/make-dmg-background.py
"""
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont, TiffImagePlugin

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
FONTS = os.path.join(ROOT, "Rclient", "website", "assets", "fonts")
OUT = os.path.join(ROOT, "OneLauncher-src", "packages", "oneclient_app", "distribution")

W, H = 600, 400
APP, APPS, ICON_Y = 160, 440, 190
NIGHT, PLUM, EMBER, SUN, CREAM = (26, 15, 28), (58, 20, 46), (255, 122, 26), (255, 196, 0), (255, 243, 196)


def font(name: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(os.path.join(FONTS, name), size)


def lerp(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def draw(s: int) -> Image.Image:
    """The background at scale `s` (1 or 2)."""
    w, h = W * s, H * s
    img = Image.new("RGB", (w, h), NIGHT)
    px = ImageDraw.Draw(img)
    # night sky into plum near the horizon
    for y in range(h):
        t = y / (h - 1)
        px.line([(0, y), (w, y)], fill=lerp(NIGHT, PLUM, max(0.0, t - 0.35) / 0.65))

    # the sun rising behind the bottom edge, blurred into a glow
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    g = ImageDraw.Draw(glow)
    r = 260 * s
    g.ellipse([w // 2 - r, h - 110 * s, w // 2 + r, h - 110 * s + 2 * r], fill=EMBER + (170,))
    r2 = 140 * s
    g.ellipse([w // 2 - r2, h - 60 * s, w // 2 + r2, h - 60 * s + 2 * r2], fill=SUN + (210,))
    glow = glow.filter(ImageFilter.GaussianBlur(50 * s))
    img = Image.alpha_composite(img.convert("RGBA"), glow)

    # see-through things go on their own layer: ImageDraw replaces pixels instead of blending them
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    # a soft slot under each icon
    slot = 76 * s
    for cx in (APP, APPS):
        x, y = cx * s, ICON_Y * s
        d.rounded_rectangle([x - slot, y - slot, x + slot, y + slot], radius=26 * s, fill=(255, 255, 255, 14), outline=(255, 243, 196, 40), width=s)

    # arrow from the app to Applications
    y = ICON_Y * s
    x0, x1 = (APP + 92) * s, (APPS - 98) * s
    d.rounded_rectangle([x0, y - 3 * s, x1 - 10 * s, y + 3 * s], radius=3 * s, fill=SUN)
    d.polygon([(x1 - 16 * s, y - 13 * s), (x1 + 6 * s, y), (x1 - 16 * s, y + 13 * s)], fill=SUN)

    def centered(text, f, top, fill):
        tw = d.textlength(text, font=f)
        d.text(((w - tw) / 2, top), text, font=f, fill=fill)

    centered("Install Solar Client", font("Poppins-Bold.ttf", 28 * s), 30 * s, CREAM)
    centered("Drag Solar Client into the Applications folder", font("Poppins-Medium.ttf", 14 * s), 300 * s, CREAM + (200,))
    return Image.alpha_composite(img, layer).convert("RGB")


def main() -> None:
    one, two = draw(1), draw(2)
    one.save(os.path.join(OUT, "dmg-background.png"))
    two.save(os.path.join(OUT, "dmg-background@2x.png"))
    # one TIFF with both sizes, 72 and 144 dpi, the way tiffutil -cathidpicheck makes it (each page its own dpi)
    with open(os.path.join(OUT, "dmg-background.tiff"), "w+b") as f:
        tf = TiffImagePlugin.AppendingTiffWriter(f)
        # like Pillow's own save_all: a new frame after every page
        for im, dpi in ((one, 72), (two, 144)):
            im.save(tf, format="TIFF", dpi=(dpi, dpi))
            tf.newFrame()
        # finish the writer while the file is still open (its finalizer would touch a closed file)
        tf.close()
        del tf
    tiff = Image.open(os.path.join(OUT, "dmg-background.tiff"))
    print("pages:", tiff.n_frames)


if __name__ == "__main__":
    main()
