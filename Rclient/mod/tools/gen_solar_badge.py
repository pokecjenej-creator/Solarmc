"""Generates the 9x8 Solar Client badge glyph (rising sun, from assets/rclient/icon.png) used next to the names of
Solar Client players: src/main/resources/assets/rclient/textures/font/solar_badge.png (font rclient:badge, char U+E000).
Run: python tools/gen_solar_badge.py
"""
import os
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "rclient", "textures", "font")

ART = [
    "....r....",
    ".r..r..r.",
    "..r...r..",
    "r..sss..r",
    "..sssss..",
    ".sssssss.",
    "hhhhhhhhh",
    ".hh...hh.",
]
COLORS = {
    # white shades: the text colour tints the glyph by role (BadgeColors.java)
    "r": (255, 255, 255, 255),  # rays (light)
    "s": (238, 238, 238, 255),  # sun
    "h": (212, 212, 212, 255),  # horizon / water
}

img = Image.new("RGBA", (9, 8), (0, 0, 0, 0))
for y, row in enumerate(ART):
    for x, ch in enumerate(row):
        if ch in COLORS:
            img.putpixel((x, y), COLORS[ch])
os.makedirs(OUT, exist_ok=True)
img.save(os.path.join(OUT, "solar_badge.png"))
print("wrote solar_badge.png")
