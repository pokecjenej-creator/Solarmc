"""Appends Solar's media and settings icons to textures/gui_icons.png (16x16 white pixel art, one row).

The first 24 icons of the atlas are kept as they are; this script redraws the ones after them, so it can run again.
Order must match the Icon enum: MUSIC, PLAY, PAUSE, PREV, NEXT, SEARCH, HUD, PROFILE.
Run: python tools/gen_media_icons.py
"""
from pathlib import Path

from PIL import Image, ImageDraw

ATLAS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/rclient/textures/gui_icons.png"
KEEP = 24
W = (255, 255, 255, 255)


def icon():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    return img, ImageDraw.Draw(img)


def music():
    img, d = icon()
    d.rectangle([6, 2, 7, 11], fill=W)      # stem
    d.rectangle([6, 2, 12, 3], fill=W)      # flag
    d.rectangle([11, 2, 12, 9], fill=W)     # second stem
    d.ellipse([2, 10, 7, 14], fill=W)       # heads
    d.ellipse([7, 8, 12, 12], fill=W)
    return img


def play():
    img, d = icon()
    d.polygon([(4, 2), (4, 13), (13, 7.5)], fill=W)
    return img


def pause():
    img, d = icon()
    d.rectangle([4, 3, 6, 12], fill=W)
    d.rectangle([9, 3, 11, 12], fill=W)
    return img


def prev():
    img, d = icon()
    d.rectangle([3, 3, 4, 12], fill=W)
    d.polygon([(13, 3), (13, 12), (5, 7.5)], fill=W)
    return img


def nxt():
    img, d = icon()
    d.polygon([(2, 3), (2, 12), (10, 7.5)], fill=W)
    d.rectangle([11, 3, 12, 12], fill=W)
    return img


def search():
    img, d = icon()
    d.ellipse([2, 2, 10, 10], outline=W, width=2)
    d.line([(9, 9), (13, 13)], fill=W, width=2)
    return img


def hud():
    img, d = icon()
    d.rectangle([1, 3, 14, 12], outline=W, width=1)
    d.rectangle([3, 5, 6, 6], fill=W)
    d.rectangle([10, 5, 12, 6], fill=W)
    d.rectangle([3, 9, 8, 10], fill=W)
    return img


def profile():
    img, d = icon()
    d.ellipse([5, 1, 10, 6], fill=W)
    d.pieslice([2, 8, 13, 19], 180, 360, fill=W)
    return img


ICONS = [music, play, pause, prev, nxt, search, hud, profile]

if __name__ == "__main__":
    old = Image.open(ATLAS).convert("RGBA")
    out = Image.new("RGBA", ((KEEP + len(ICONS)) * 16, 16), (0, 0, 0, 0))
    out.paste(old.crop((0, 0, KEEP * 16, 16)), (0, 0))
    for i, f in enumerate(ICONS):
        out.paste(f(), ((KEEP + i) * 16, 0))
    out.save(ATLAS)
    print("wrote", ATLAS, out.size)
