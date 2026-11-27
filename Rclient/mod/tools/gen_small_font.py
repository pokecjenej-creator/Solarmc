"""Generates the small caps pixel font used for player tags after names in the tab list (font rclient:small):
  src/main/resources/assets/rclient/textures/font/solar_small.png  (16 glyphs per row, 6x6 cells, white)
  src/main/resources/assets/rclient/font/small.json                (bitmap provider + space provider)
Glyphs are 5 px tall (vanilla capitals are 7), drawn 1:1, vertically centred on the vanilla capitals.
Lower-case letters and accents are mapped to these capitals in SolarBadge, so only capitals are drawn here.
Run: python tools/gen_small_font.py
"""
import json
import os

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "rclient")
CELL = 6
PER_ROW = 16

G = {
    "A": [".##.", "#..#", "####", "#..#", "#..#"],
    "B": ["###.", "#..#", "###.", "#..#", "###."],
    "C": [".###", "#...", "#...", "#...", ".###"],
    "D": ["###.", "#..#", "#..#", "#..#", "###."],
    "E": ["####", "#...", "###.", "#...", "####"],
    "F": ["####", "#...", "###.", "#...", "#..."],
    "G": [".###", "#...", "#.##", "#..#", ".###"],
    "H": ["#..#", "#..#", "####", "#..#", "#..#"],
    "I": ["###", ".#.", ".#.", ".#.", "###"],
    "J": ["...#", "...#", "...#", "#..#", ".##."],
    "K": ["#..#", "#.#.", "##..", "#.#.", "#..#"],
    "L": ["#...", "#...", "#...", "#...", "####"],
    "M": ["#...#", "##.##", "#.#.#", "#...#", "#...#"],
    "N": ["#..#", "##.#", "#.##", "#..#", "#..#"],
    "O": [".##.", "#..#", "#..#", "#..#", ".##."],
    "P": ["###.", "#..#", "###.", "#...", "#..."],
    "Q": [".##.", "#..#", "#..#", "#.#.", ".#.#"],
    "R": ["###.", "#..#", "###.", "#.#.", "#..#"],
    "S": [".###", "#...", ".##.", "...#", "###."],
    "T": ["###", ".#.", ".#.", ".#.", ".#."],
    "U": ["#..#", "#..#", "#..#", "#..#", ".##."],
    "V": ["#...#", "#...#", ".#.#.", ".#.#.", "..#.."],
    "W": ["#...#", "#...#", "#.#.#", "##.##", "#...#"],
    "X": ["#..#", "#..#", ".##.", "#..#", "#..#"],
    "Y": ["#.#", "#.#", ".#.", ".#.", ".#."],
    "Z": ["####", "...#", ".##.", "#...", "####"],
    "0": ["###", "#.#", "#.#", "#.#", "###"],
    "1": [".#.", "##.", ".#.", ".#.", "###"],
    "2": ["###.", "...#", ".##.", "#...", "####"],
    "3": ["###.", "...#", ".##.", "...#", "###."],
    "4": ["#..#", "#..#", "####", "...#", "...#"],
    "5": ["####", "#...", "###.", "...#", "###."],
    "6": [".##.", "#...", "###.", "#..#", ".##."],
    "7": ["####", "...#", "..#.", ".#..", ".#.."],
    "8": [".##.", "#..#", ".##.", "#..#", ".##."],
    "9": [".##.", "#..#", ".###", "...#", ".##."],
    "!": ["#", "#", "#", ".", "#"],
    "?": ["###.", "...#", ".##.", "....", ".#.."],
    ".": [".", ".", ".", ".", "#"],
    ",": [".", ".", ".", "#", "#"],
    "-": ["...", "...", "###", "...", "..."],
    "_": ["....", "....", "....", "....", "####"],
    "'": ["#", "#", ".", ".", "."],
    ":": [".", "#", ".", "#", "."],
    "/": ["..#", "..#", ".#.", "#..", "#.."],
    "+": ["...", ".#.", "###", ".#.", "..."],
    "&": [".##.", "#..#", ".##.", "#.#.", ".#.#"],
    "#": [".#.#.", "#####", ".#.#.", "#####", ".#.#."],
    "(": [".#", "#.", "#.", "#.", ".#"],
    ")": ["#.", ".#", ".#", ".#", "#."],
    "[": ["##", "#.", "#.", "#.", "##"],
    "]": ["##", ".#", ".#", ".#", "##"],
    "*": ["#.#", ".#.", "#.#", "...", "..."],
    "★": ["..#..", "#####", ".###.", ".#.#.", "#...#"],  # star
    "♥": ["##.##", "#####", "#####", ".###.", "..#.."],  # heart
}


def main():
    chars = list(G.keys())
    rows = (len(chars) + PER_ROW - 1) // PER_ROW
    img = Image.new("RGBA", (PER_ROW * CELL, rows * CELL), (0, 0, 0, 0))
    grid = []
    for r in range(rows):
        line = ""
        for c in range(PER_ROW):
            i = r * PER_ROW + c
            if i >= len(chars):
                line += "\u0000"
                continue
            ch = chars[i]
            line += ch
            for y, row in enumerate(G[ch]):
                assert len(row) <= CELL - 1, ch
                for x, px in enumerate(row):
                    if px == "#":
                        img.putpixel((c * CELL + x, r * CELL + y), (255, 255, 255, 255))
        grid.append(line)
    os.makedirs(os.path.join(ROOT, "textures", "font"), exist_ok=True)
    img.save(os.path.join(ROOT, "textures", "font", "solar_small.png"))
    font = {
        "providers": [
            {"type": "space", "advances": {" ": 3}},
            # 6 px cells drawn at height 6 (1:1); glyph rows 0..4, so ascent 6 centres them on vanilla capitals
            {"type": "bitmap", "file": "rclient:font/solar_small.png", "ascent": 6, "height": 6, "chars": grid},
        ]
    }
    with open(os.path.join(ROOT, "font", "small.json"), "w", encoding="utf-8") as f:
        json.dump(font, f, indent=2, ensure_ascii=True)
        f.write("\n")
    # the Java side needs the same character set
    print("".join(chars).encode("ascii", "backslashreplace").decode())


if __name__ == "__main__":
    main()
