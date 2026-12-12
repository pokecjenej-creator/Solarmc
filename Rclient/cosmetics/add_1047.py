"""Adds the 1.0.47 collections to catalog.json (run once; running it again changes nothing):
Mythic Realms, Neon Future, Wild Nature and Sweet Party, 200 items each - 50 new shapes and 3 colour editions of
every shape in the collection's own themes. Every item carries "collection" so the store can group them.
    python add_1047.py
Shapes, textures and themes live in mod/tools/collections_1047.py.
"""
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
CATALOG = HERE / "catalog.json"
sys.path.insert(0, str(HERE.parent / "mod" / "tools"))
import gen_cosmetics  # noqa: E402  (defines COLLECTIONS)

WORDS = {
    "runic": ("Runic", "carved stone and cold blue runes"), "elven": ("Elven", "leaf green and silver"),
    "draconic": ("Draconic", "dark dragon red"),
    "neon": ("Neon", "hot pink neon"), "chrome": ("Chrome", "polished silver chrome"), "glitch": ("Glitch", "glitchy cyan"),
    "jungle": ("Jungle", "deep jungle green"), "desert": ("Desert", "warm desert sand"), "arctic": ("Arctic", "icy arctic white"),
    "bubblegum": ("Bubblegum", "bubblegum pink"), "lemon": ("Lemon", "sunny lemon yellow"), "mint": ("Mint", "cool mint green"),
    # used when an item's name already says the collection theme ("Neon Mohawk" gets no "Neon Neon Mohawk")
    "royal": ("Royal", "royal purple"), "golden": ("Golden", "polished gold"), "frost": ("Frost", "icy blue and white"),
}
FALLBACK = ("royal", "golden", "frost")


def entries():
    out = []
    for key, (_title, themes, items) in gen_cosmetics.COLLECTIONS.items():
        for cid, slot, name, price, desc, _b, _t in items:
            out.append({"id": cid, "slot": slot, "name": name, "price": price, "description": desc + ".", "collection": key})
            spare = iter(f for f in FALLBACK)
            for theme in themes:
                word, phrase = WORDS[theme]
                if word.lower() in name.lower():
                    theme = next(spare)
                    word, phrase = WORDS[theme]
                out.append({"id": f"{cid}_{theme}", "slot": slot, "name": f"{word} {name}",
                            "price": min(1300, round((price + 100) / 50) * 50),
                            "description": f"{desc}. {word} edition: {phrase}.", "collection": key})
    return out


def main():
    items = json.loads(CATALOG.read_text(encoding="utf-8"))
    have = {i["id"] for i in items}
    new = entries()
    assert len({e["id"] for e in new}) == 800, len({e["id"] for e in new})
    added = [e for e in new if e["id"] not in have]
    CATALOG.write_text("[\n" + ",\n".join("  " + json.dumps(i, ensure_ascii=False) for i in items + added) + "\n]\n",
                       encoding="utf-8", newline="\n")
    print(f"added {len(added)} items, catalog has {len(items) + len(added)}")


if __name__ == "__main__":
    main()
