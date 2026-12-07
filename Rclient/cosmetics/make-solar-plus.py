"""Solar+ cosmetics (server: solar-plus.ts / index.ts PLUS_ITEMS, special-capes.ts cape_solar_plus).
    python make-solar-plus.py
  cape_solar_plus   - animated cape (16 frames, HD vanilla layout like make-special-capes.py): the Solar sun in cyan
                      with turning rays, a pulsing plus and stars on deep blue
  wings_solar_plus  - the Crystal Wings model with a cyan texture
  halo_solar_plus   - the Sun Halo with a cyan texture
Writes capes/ and previews/ here and copies the textures and the wings model into the mod.
"""
import importlib.util
import json
import math
import os
import shutil
import colorsys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("special", os.path.join(HERE, "make-special-capes.py"))
sp = importlib.util.module_from_spec(spec)
spec.loader.exec_module(sp)
FRAMES, FW, FH, SCALE = sp.FRAMES, sp.FW, sp.FH, sp.SCALE
hexc, mix, font, sparkles, cape_texture = sp.hexc, sp.mix, sp.font, sp.sparkles, sp.cape_texture

MOD = os.path.join(HERE, "..", "mod", "src", "main", "resources", "assets", "rclient")
LOGO = os.path.join(HERE, "solar-logo-source.png")
CYAN, LIGHT, DEEP, NAVY = hexc("00E5FF"), hexc("CFFBFF"), hexc("063A5C"), hexc("050B1E")


def logo_mask(size):
    """The Solar logo's shape (its alpha), fitted into a size x size square."""
    src = Image.open(LOGO).convert("RGBA")
    src = src.crop(src.getbbox())
    src.thumbnail((size, size), Image.LANCZOS)
    out = Image.new("L", (size, size), 0)
    out.paste(src.getchannel("A"), ((size - src.width) // 2, (size - src.height) // 2))
    return out


def cape(f, mask):
    t = f / FRAMES
    pulse = 0.5 + 0.5 * math.sin(t * 2 * math.pi)
    img = Image.new("RGBA", (FW, FH), NAVY)
    d = ImageDraw.Draw(img)
    for y in range(FH):
        d.line((0, y, FW, y), fill=mix(NAVY, DEEP, y / FH))
    cx, cy = FW // 2, FH // 2 - 14
    # rays turning slowly behind the sun
    for i in range(12):
        a = (i / 12 + t / 12) * 2 * math.pi
        r0, r1 = 26, 62
        w = 0.09
        pts = [(cx + math.cos(a - w) * r0, cy + math.sin(a - w) * r0), (cx + math.cos(a) * r1, cy + math.sin(a) * r1),
               (cx + math.cos(a + w) * r0, cy + math.sin(a + w) * r0)]
        d.polygon(pts, fill=mix(DEEP, CYAN, 0.35 + 0.25 * pulse))
    # glow
    for r in range(40, 0, -4):
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=mix(DEEP, CYAN, (1 - r / 40) * (0.25 + 0.2 * pulse)))
    # the Solar sun in cyan
    size = 64
    logo = Image.new("RGBA", (size, size), mix(CYAN, LIGHT, pulse * 0.5))
    img.paste(logo, (cx - size // 2, cy - size // 2), mask)
    # pulsing plus, top right
    s = 9 + round(3 * pulse)
    px, py = FW - 22, 22
    d.rectangle((px - s, py - 2, px + s, py + 2), fill=LIGHT)
    d.rectangle((px - 2, py - s, px + 2, py + s), fill=LIGHT)
    d.text((FW / 2, FH - 36), "SOLAR+", font=font(20), fill=mix(CYAN, LIGHT, 0.4 + 0.4 * pulse), anchor="mm")
    d.text((FW / 2, FH - 18), "SUPPORTER", font=font(10), fill=hexc("7FD8E6"), anchor="mm")
    sparkles(img, f, 5, hexc("9FF6FF"), 12)
    return img


def to_cyan(src, dst):
    """Same pixels, cyan hue (keeps brightness and transparency)."""
    img = Image.open(src).convert("RGBA")
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
            nr, ng, nb = colorsys.hls_to_rgb(0.52, min(1.0, l * 1.05), max(s, 0.75))
            px[x, y] = (round(nr * 255), round(ng * 255), round(nb * 255), a)
    img.save(dst)


def main():
    out, prev = os.path.join(HERE, "capes"), os.path.join(HERE, "previews")
    mod_capes, mod_tex = os.path.join(MOD, "textures", "capes"), os.path.join(MOD, "textures", "cosmetics")
    for p in (out, prev, mod_capes, mod_tex):
        os.makedirs(p, exist_ok=True)
    mask = logo_mask(64)
    for f in range(FRAMES):
        front = cape(f, mask)
        tex = cape_texture(front)
        tex.save(os.path.join(out, f"cape_solar_plus_{f}.png"))
        shutil.copy(os.path.join(out, f"cape_solar_plus_{f}.png"), mod_capes)
        if f == 0:
            front.resize((FW * 12 // SCALE, FH * 12 // SCALE), Image.NEAREST).save(os.path.join(prev, "cape_solar_plus.png"))
            tex.save(os.path.join(out, "cape_solar_plus.png"))
            shutil.copy(os.path.join(out, "cape_solar_plus.png"), mod_capes)
    to_cyan(os.path.join(mod_tex, "halo_sun.png"), os.path.join(mod_tex, "halo_solar_plus.png"))
    to_cyan(os.path.join(mod_tex, "wings_crystal.png"), os.path.join(mod_tex, "wings_solar_plus.png"))
    model = json.load(open(os.path.join(MOD, "cosmetics", "wings_crystal.json"), encoding="utf-8"))
    model["id"] = "wings_solar_plus"
    with open(os.path.join(MOD, "cosmetics", "wings_solar_plus.json"), "w", encoding="utf-8") as fh:
        json.dump(model, fh, separators=(",", ":"))
    print("made cape_solar_plus, wings_solar_plus, halo_solar_plus")


if __name__ == "__main__":
    main()
