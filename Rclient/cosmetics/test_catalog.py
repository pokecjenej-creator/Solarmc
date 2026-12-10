"""Checks the catalogue of new cosmetics (catalog.json). Run: python -m unittest discover -s Rclient/cosmetics -p "test_*.py"."""
import re
import unittest
from pathlib import Path

import catalog

HERE = Path(__file__).resolve().parent
SERVER = HERE.parent / "server" / "rclient" / "index.ts"

# 1.0.22 set + the 1.0.45 collection (add_1045.py)
COUNTS = {"back": 276, "pet": 247, "face": 169, "emote": 65, "hat": 264, "aura": 182, "boots": 152, "cape": 55}


def existing_ids():
    """Ids already used by the server: store items, event rewards and hour/invite capes."""
    src = SERVER.read_text(encoding="utf-8")
    return set(re.findall(r'\{\s*id:\s*"([a-z0-9_]+)"', src))


class CatalogTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.items = catalog.load()

    def test_counts(self):
        per = {}
        for i in self.items:
            per[i["slot"]] = per.get(i["slot"], 0) + 1
        self.assertEqual(per, COUNTS)
        self.assertEqual(len(self.items), 1410)

    def test_ids_unique_and_valid(self):
        ids = [i["id"] for i in self.items]
        self.assertEqual(len(ids), len(set(ids)))
        for i in ids:
            self.assertRegex(i, r"^[a-z][a-z0-9_]{1,30}$")
        old = existing_ids()
        self.assertGreaterEqual(len(old), 60)
        self.assertEqual(set(ids) & old, set())

    def test_prices(self):
        for i in self.items:
            lo, hi = (200, 600) if i["slot"] == "emote" else (250, 1300)
            self.assertTrue(lo <= i["price"] <= hi, i["id"])

    def test_names_unique(self):
        names = [i["name"].lower() for i in self.items]
        self.assertEqual(len(names), len(set(names)))

    def test_cape_animated_count(self):
        self.assertEqual(sum(1 for i in self.items if i["slot"] == "cape" and i.get("animated")), 18)

    def test_validate_reports_nothing(self):
        self.assertEqual(catalog.validate(self.items), [])

    def test_server_catalog_matches(self):
        ts = (HERE.parent / "server" / "rclient" / "catalog.ts").read_text(encoding="utf-8").replace("\r\n", "\n")
        for i in self.items:
            self.assertEqual(ts.count('"id": "%s"' % i["id"]), 1, i["id"])
        self.assertEqual(ts, catalog.server_ts(self.items), "catalog.ts is stale: run python catalog.py server")

    def test_every_item_has_assets(self):
        mod = HERE.parent / "mod" / "src" / "main" / "resources" / "assets" / "rclient"
        missing = []
        for i in self.items:
            if i["slot"] == "emote":
                need = [mod / "emotes" / f"{i['id']}.json"]
                if i["id"].startswith("duo_"):
                    # what both players do once they pair up (DuoEmotes.java)
                    need.append(mod / "emotes" / f"{i['id']}_go.json")
            elif i["slot"] == "cape":
                need = [HERE / "capes" / f"{i['id']}.png", HERE / "previews" / f"{i['id']}.png"]
                if i.get("animated"):
                    need += [mod / "textures" / "capes" / f"{i['id']}_{f}.png" for f in range(8)]
                else:
                    need += [mod / "textures" / "capes" / f"{i['id']}.png"]
            else:
                need = [mod / "cosmetics" / f"{i['id']}.json", mod / "textures" / "cosmetics" / f"{i['id']}.png"]
            missing += [str(n.relative_to(HERE.parent)) for n in need if not n.exists()]
        self.assertEqual(missing, [], f"{len(missing)} missing, e.g. {missing[:3]}")

    def test_launcher_has_every_store_picture(self):
        launcher = HERE.parent.parent / "OneLauncher-src" / "packages" / "oneclient_app" / "assets"
        missing = [i["id"] for i in self.items
                   if not (launcher / ("rclient_capes" if i["slot"] == "cape" else "rclient_cosmetics") / f"{i['id']}.png").exists()]
        self.assertEqual(missing, [])


if __name__ == "__main__":
    unittest.main()
