"""Generates the Cosmetics Store model textures (src/main/resources/assets/rclient/textures/cosmetics/<id>.png).

Each texture is 64x64 and holds 8 swatches of 32x16 pixels (swatch i at u=(i%2)*32, v=(i//2)*16). Every cube of a
cosmetic model (CosmeticModels.java) points its box-UV at one swatch, so a swatch is a small pixel-art material
(noisy colour, gradient, rune glyphs, ...) rather than a hand-painted UV map. Run: python tools/gen_cosmetic_textures.py
"""
import os
import random
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "rclient", "textures", "cosmetics")


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, f):
    return (clamp(c[0] * f), clamp(c[1] * f), clamp(c[2] * f), c[3])


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(4))


def noise(img, ox, oy, base, amount=0.12, rng=None):
    """Base colour with per-pixel brightness noise and a lighter top edge (pixel-art 'material')."""
    for y in range(16):
        for x in range(32):
            f = 1 + rng.uniform(-amount, amount)
            if y < 2:
                f += 0.10
            img.putpixel((ox + x, oy + y), shade(base, f))


def gradient(img, ox, oy, top, bottom, rng, amount=0.06):
    """Vertical gradient (texture v grows downwards, i.e. towards the bottom of a cube's side faces)."""
    for y in range(16):
        c = mix(top, bottom, y / 15)
        for x in range(32):
            img.putpixel((ox + x, oy + y), shade(c, 1 + rng.uniform(-amount, amount)))


def runes(img, ox, oy, base, glyph, rng):
    """Dark tile with bright rune strokes (enchanting-table style glyphs, made up)."""
    noise(img, ox, oy, base, 0.08, rng)
    for gx in range(0, 32, 4):
        for gy in range(0, 16, 4):
            pattern = rng.randrange(1, 15)
            cells = [(0, 0), (1, 0), (0, 1), (1, 1)]
            for i, (cx, cy) in enumerate(cells):
                if pattern >> i & 1:
                    img.putpixel((ox + gx + 1 + cx, oy + gy + 1 + cy), glyph)


def sparkle(img, ox, oy, base, spark, density=0.10, rng=None):
    noise(img, ox, oy, base, 0.10, rng)
    for y in range(16):
        for x in range(32):
            if rng.random() < density:
                img.putpixel((ox + x, oy + y), spark)


def make(name, swatches):
    rng = random.Random(name)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for i, s in enumerate(swatches):
        ox, oy = (i % 2) * 32, (i // 2) * 16
        kind, *args = s
        if kind == "noise":
            noise(img, ox, oy, *args, rng=rng)
        elif kind == "grad":
            gradient(img, ox, oy, *args, rng=rng)
        elif kind == "runes":
            runes(img, ox, oy, *args, rng=rng)
        elif kind == "sparkle":
            sparkle(img, ox, oy, *args, rng=rng)
    os.makedirs(OUT, exist_ok=True)
    img.save(os.path.join(OUT, name + ".png"))


make("halo_sun", [
    ("noise", hexc("FFC83A"), 0.10),            # 0 gold ring
    ("noise", hexc("FFF07A"), 0.06),            # 1 bright rays
    ("noise", hexc("FF9A1F"), 0.10),            # 2 orange
    ("noise", hexc("FFFBD8"), 0.04),            # 3 white-hot core
])
make("halo_frost", [
    ("sparkle", hexc("9FE6FF", 210), hexc("FFFFFF", 230), 0.08),  # 0 ice ring
    ("noise", hexc("F0FCFF", 235), 0.05),                         # 1 snow-white icicles
    ("noise", hexc("4FA8E8", 225), 0.10),                         # 2 deep-blue crystals
])
make("crown_flame", [
    ("noise", hexc("B87A14"), 0.12),                    # 0 dark gold band
    ("noise", hexc("F2B53A"), 0.08),                    # 1 gold rim
    ("grad", hexc("FFB43A"), hexc("FF5A14")),            # 2 flame body (orange)
    ("grad", hexc("FFF6B0"), hexc("FFC83A")),            # 3 flame tip (yellow)
    ("noise", hexc("E0242E"), 0.10),                    # 4 ruby
    ("grad", hexc("FF7A1A"), hexc("D8281A")),            # 5 flame base (red)
])
make("crown_star", [
    ("noise", hexc("E0A830"), 0.12),            # 0 gold band
    ("noise", hexc("FFE08A"), 0.08),            # 1 light gold rim / points
    ("noise", hexc("FFFBE0"), 0.03),            # 2 star white
    ("noise", hexc("3A6CFF"), 0.10),            # 3 sapphire
])
make("aura_sparks", [
    ("noise", hexc("3FC8FF", 200), 0.10),       # 0 electric shard
    ("noise", hexc("E8FAFF"), 0.04),            # 1 white-hot core
    ("noise", hexc("2A6CFF", 220), 0.10),       # 2 deep blue
])
make("aura_enchant", [
    ("noise", hexc("A64DFF", 200), 0.10),                     # 0 purple
    ("runes", hexc("4A1690", 215), hexc("F0D0FF")),           # 1 rune tile
    ("noise", hexc("E2B8FF", 220), 0.06),                     # 2 light violet
])
make("aura_cherry", [
    ("grad", hexc("FFC4DC", 235), hexc("F27AAE", 235)),       # 0 petal
    ("noise", hexc("FFE4EF", 235), 0.05),                     # 1 petal tip
    ("noise", hexc("D85C94", 235), 0.08),                     # 2 petal base
])
make("boots_cloud", [
    ("noise", hexc("F8FBFF"), 0.04),            # 0 cloud white
    ("noise", hexc("DCE7F2"), 0.05),            # 1 soft grey-blue
    ("noise", hexc("B8C6D6"), 0.05),            # 2 shadow
])
make("boots_flame", [
    ("noise", hexc("3A1A12"), 0.14),                    # 0 charred boot
    ("noise", hexc("C8321A"), 0.12),                    # 1 ember sole
    ("grad", hexc("FFB43A"), hexc("FF5A14")),            # 2 flame body
    ("grad", hexc("FFF6B0"), hexc("FFC83A")),            # 3 flame tip
])
make("boots_snow", [
    ("noise", hexc("F4F8FF"), 0.04),            # 0 white boot
    ("noise", hexc("8CCBF0"), 0.08),            # 1 ice sole
    ("noise", hexc("7FA6C8"), 0.08),            # 2 toe cap
    ("sparkle", hexc("E4F4FF"), hexc("FFFFFF"), 0.12),  # 3 fur cuff
    ("noise", hexc("BFEFFF", 230), 0.05),       # 4 ice crystal
])
make("cat_ears", [
    ("noise", hexc("2A2630"), 0.14),            # 0 black fur
    ("noise", hexc("F4A6C0"), 0.06),            # 1 pink inner ear
])
make("horns_devil", [
    ("grad", hexc("D8322A"), hexc("7A1010")),    # 0 red horn, darker towards the base
    ("noise", hexc("2A0E0E"), 0.10),            # 1 dark tip
])
make("wizard_hat", [
    ("sparkle", hexc("4A2A9A"), hexc("B9A2FF"), 0.05),  # 0 purple felt with sparkles
    ("noise", hexc("3A1F7A"), 0.10),                    # 1 darker purple
    ("noise", hexc("F2C23A"), 0.08),                    # 2 gold band
    ("noise", hexc("FFF3B0"), 0.03),                    # 3 glowing star
])
make("aura_orbit", [
    ("sparkle", hexc("3A8CE0"), hexc("6FD86A"), 0.30),  # 0 blue-green world
    ("noise", hexc("E0582A"), 0.12),                    # 1 red planet
    ("noise", hexc("E8C27A"), 0.08),                    # 2 sand planet
    ("noise", hexc("FFF0C8", 200), 0.05),               # 3 planet ring
])
make("aura_hearts", [
    ("noise", hexc("FF3A6A", 235), 0.06),       # 0 heart red
    ("noise", hexc("FFD0DC", 240), 0.03),       # 1 highlight
])
make("boots_winged", [
    ("noise", hexc("F2B53A"), 0.10),            # 0 gold boot
    ("noise", hexc("9A6A14"), 0.10),            # 1 dark gold sole
    ("noise", hexc("FFFFFF"), 0.04),            # 2 white feathers
    ("noise", hexc("DCE6F2"), 0.05),            # 3 feather tips
])
make("boots_slime", [
    ("noise", hexc("7ED86A", 150), 0.10),       # 0 translucent slime
    ("noise", hexc("4CA83A"), 0.10),            # 1 slime core
])
make("headphones", [
    ("noise", hexc("1C1C24"), 0.10),            # 0 black band / cups
    ("noise", hexc("2FD8FF"), 0.06),            # 1 cyan glow ring
    ("noise", hexc("5A5A6A"), 0.08),            # 2 grey cushion
])
make("aura_bubbles", [
    ("noise", hexc("8FD8FF", 120), 0.06),       # 0 bubble (see-through)
    ("noise", hexc("FFFFFF", 230), 0.02),       # 1 shine
])
make("boots_rocket", [
    ("noise", hexc("8A94A6"), 0.10),            # 0 metal
    ("noise", hexc("D8322A"), 0.08),            # 1 red stripe
    ("noise", hexc("3A3F4A"), 0.10),            # 2 nozzle
    ("grad", hexc("E8FBFF"), hexc("2F8CFF")),    # 3 rocket flame
])

# 1.0.20
make("bunny_ears", [
    ("noise", hexc("F6F2EE"), 0.05),            # 0 white fur
    ("noise", hexc("F4A6C0"), 0.06),            # 1 pink inside
])
make("top_hat", [
    ("noise", hexc("1E1E26"), 0.10),            # 0 black felt
    ("noise", hexc("1E1E26"), 0.10),            # 1 black felt (the brim's UV runs into this swatch)
    ("noise", hexc("B8202A"), 0.08),            # 2 red band
    ("noise", hexc("F2C23A"), 0.06),            # 3 gold buckle
    ("noise", hexc("2C2C36"), 0.08),            # 4 top
])
make("propeller_cap", [
    ("noise", hexc("E0302A"), 0.08),            # 0 red
    ("noise", hexc("F2C83A"), 0.08),            # 1 yellow
    ("noise", hexc("2A6CE0"), 0.08),            # 2 blue
    ("noise", hexc("3AB84A"), 0.08),            # 3 green
    ("noise", hexc("8A8A96"), 0.08),            # 4 grey stem / hub
    ("noise", hexc("ECECF4"), 0.04),            # 5 white blades
])
make("viking_helmet", [
    ("noise", hexc("9AA0AA"), 0.10),            # 0 iron
    ("noise", hexc("9AA0AA"), 0.10),            # 1 iron (UV overflow)
    ("noise", hexc("B87A3A"), 0.10),            # 2 bronze
    ("noise", hexc("B87A3A"), 0.10),            # 3 bronze (UV overflow)
    ("grad", hexc("F4ECD4"), hexc("D8C8A0")),    # 4 ivory horn
    ("noise", hexc("8A7050"), 0.10),            # 5 horn tip
])
make("flower_crown", [
    ("noise", hexc("4CA83A"), 0.12),            # 0 green vine
    ("noise", hexc("FF8AB8"), 0.06),            # 1 pink petals
    ("noise", hexc("FAFAFA"), 0.03),            # 2 white petals
    ("noise", hexc("FFD23A"), 0.06),            # 3 yellow centre
    ("noise", hexc("C8A0FF"), 0.06),            # 4 lilac petals
    ("noise", hexc("2E7A2A"), 0.10),            # 5 dark leaves
])
make("aura_fireflies", [
    ("noise", hexc("F4FF8A"), 0.04),            # 0 bright core
    ("noise", hexc("C8FF4A", 90), 0.06),        # 1 soft glow (see-through)
])
make("aura_snow", [
    ("noise", hexc("F6FBFF", 240), 0.03),       # 0 white flake
    ("noise", hexc("BFE8FF"), 0.04),            # 1 light blue centre
])
make("aura_notes", [
    ("noise", hexc("FFFFFF"), 0.04),            # 0 white (tinted per note in game)
    ("noise", hexc("E0E0EC"), 0.04),            # 1 shade
])
make("aura_butterflies", [
    ("sparkle", hexc("F4F4F4"), hexc("2A2A2A"), 0.10),  # 0 white wing with dark spots (tinted per butterfly)
    ("noise", hexc("1E1E24"), 0.08),                    # 1 dark wing edge
    ("noise", hexc("2A2430"), 0.10),                    # 2 body
])
make("aura_galaxy", [
    ("noise", hexc("FFF6D8"), 0.03),            # 0 core
    ("noise", hexc("FFD27A"), 0.06),            # 1 inner stars (yellow)
    ("noise", hexc("F07AD8"), 0.06),            # 2 pink
    ("noise", hexc("8A5AFF"), 0.06),            # 3 purple
    ("noise", hexc("4A8CFF"), 0.06),            # 4 blue
    ("noise", hexc("FFFFFF"), 0.02),            # 5 white star
])
make("boots_skates", [
    ("noise", hexc("F2F2F4"), 0.04),            # 0 white leather
    ("noise", hexc("7A7E8A"), 0.08),            # 1 grey holders
    ("noise", hexc("C8CCD6"), 0.05),            # 2 laces
    ("grad", hexc("F4FAFF"), hexc("9AA8B8")),    # 3 silver blade
    ("noise", hexc("2A2A30"), 0.08),            # 4 dark sole
])
make("boots_lava", [
    ("sparkle", hexc("1A1028"), hexc("3A2458"), 0.10),  # 0 obsidian
    ("noise", hexc("FF6A14"), 0.10),                    # 1 molten orange
    ("noise", hexc("FFD24A"), 0.06),                    # 2 bright lava
])
make("boots_ninja", [
    ("noise", hexc("1C1C22"), 0.10),            # 0 black cloth
    ("noise", hexc("C8202A"), 0.08),            # 1 red wrap / ribbon
    ("noise", hexc("3A3A44"), 0.08),            # 2 dark grey sole
])
make("boots_crystal", [
    ("noise", hexc("C8A0FF"), 0.06),            # 0 lilac sole
    ("noise", hexc("EBD2FF", 225), 0.05),       # 1 glowing crystal
    ("sparkle", hexc("5A2A9A"), hexc("9A6AE0"), 0.12),  # 2 amethyst
])
make("boots_bunny", [
    ("noise", hexc("FBF4F6"), 0.04),            # 0 fluffy white
    ("noise", hexc("F7A6C4"), 0.05),            # 1 pink
    ("noise", hexc("1A1A1E"), 0.02),            # 2 black eyes
])

# Corrupted Universe community event: purple and black
make("cu_crown", [
    ("sparkle", hexc("15091F"), hexc("5A1C9A"), 0.06),  # 0 black band with corrupted pixels
    ("noise", hexc("A030FF"), 0.10),                    # 1 purple glow
    ("noise", hexc("E7B6FF"), 0.04),                    # 2 white-violet tip
    ("noise", hexc("4A0E80"), 0.10),                    # 3 dark purple
])
make("cu_aura", [
    ("sparkle", hexc("0A0410", 235), hexc("6A1FB5", 235), 0.08),  # 0 void shard
    ("noise", hexc("A030FF", 220), 0.10),                         # 1 purple glow
    ("noise", hexc("E7B6FF", 235), 0.04),                         # 2 bright core
])
make("cu_boots", [
    ("sparkle", hexc("120818"), hexc("3E0F6B"), 0.08),  # 0 black boot
    ("noise", hexc("A030FF"), 0.08),                    # 1 purple cracks / sole
    ("noise", hexc("E7B6FF"), 0.04),                    # 2 void bits
])
print("wrote", sorted(os.listdir(OUT)))
