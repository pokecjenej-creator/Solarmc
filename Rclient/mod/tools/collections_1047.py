"""1.0.47: four collections of 200 cosmetics each - Mythic Realms, Neon Future, Wild Nature and Sweet Party.
Each has 50 new shapes and 3 colour editions of every shape in the collection's own themes (150).
Loaded by gen_cosmetics.py (exec'd into its namespace); cosmetics/add_1047.py reads COLLECTIONS for the catalog."""
# names from gen_cosmetics: M, math, item, pal, wings, wing_*, critter, brim_hat, cone_hat, glasses, orbit_aura,
# boot_shell, trail, ears, THEMES

THEMES.update({
    # Mythic Realms
    "runic": (0.55, 1.15, 0.85), "elven": (0.30, 0.8, 1.1), "draconic": (0.99, 1.2, 0.75),
    # Neon Future
    "neon": (0.86, 1.4, 1.2), "chrome": (None, 0.08, 1.15), "glitch": (0.49, 1.3, 1.1),
    # Wild Nature
    "jungle": (0.36, 1.15, 0.85), "desert": (0.09, 0.6, 1.05), "arctic": (0.54, 0.25, 1.25),
    # Sweet Party
    "bubblegum": (0.90, 0.75, 1.2), "lemon": (0.15, 0.9, 1.2), "mint": (0.43, 0.5, 1.15),
})


# ---------------------------------------------------------------- shared helpers

def _e(m, name, pivot=(0, 0, 0), rot=(0, 0, 0), parent=None):
    """An empty pivot to hang and animate other parts from."""
    return m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=pivot, rot=rot, sw=0, parent=parent, name=name)


def _g(c):
    return [("glow", c), ("glow", c)]


def px_art(m, art, cx, cy, z, px=1.0, depth=0.4, glow="", parent=None, plane="xy"):
    """Pixel art from rows of characters: '.' is empty, digits 0-3 pick swatches 0/2/4/6; runs merge into one cube.
    plane "xy" faces forward (a mask, a flag), "xz" lies flat."""
    rows = [r for r in art.strip("\n").split("\n")]
    h, w = len(rows), max(len(r) for r in rows)
    for j, row in enumerate(rows):
        i = 0
        while i < len(row):
            ch = row[i]
            if ch in ". ":
                i += 1
                continue
            k = i
            while k < len(row) and row[k] == ch:
                k += 1
            sw = int(ch) * 2
            if plane == "xy":
                m.cube((cx + (i - w / 2) * px, cy + (j - h / 2) * px, z), ((k - i) * px, px, depth), parent=parent, sw=sw, glow=ch in glow)
            else:
                m.cube((cx + (i - w / 2) * px, cy, z + (j - h / 2) * px), ((k - i) * px, depth, px), parent=parent, sw=sw, glow=ch in glow)
            i = k


def floater(art, y=-12.5, px=0.7, spin=0, bob=0.7, glow="", depth=0.8, attach="head"):
    """A pixel sprite floating above the head (hat) or by the shoulder (pet), turning slowly."""
    def build():
        m = M(attach)
        root = _e(m, "sprite", (0, y if attach == "head" else 0, 0))
        px_art(m, art, 0, 0, -depth / 2, px=px, depth=depth, glow=glow, parent=root)
        if spin:
            m.anim("spin", [spin, 1], root)
        else:
            m.anim("sway", [14, 0.05], root)  # turns a little but always shows its face
        m.anim("bob", [bob, 0.08], root)
        if attach == "shoulder":
            m.anim("follow", [8])
        return m
    return build


def crown(points=5, height=2.4, band=1.6, sw=0, gem_sw=2, glow_gems=True, tip_sw=None, r=4.7):
    def build():
        m = M("head")
        m.box(-r, -8 - band, -r, 2 * r, band, 2 * r, sw=sw)
        for i in range(points * 4):
            side, k = divmod(i, points)
            t = -r + (k + 0.5) * (2 * r / points)
            x, z = [(t, -r), (r, t), (-t, r), (-r, -t)][side]
            m.cube((-0.5, -height, -0.5), (1, height, 1), pivot=(x * 0.97, -8 - band, z * 0.97), sw=sw if tip_sw is None else tip_sw)
        for x in (-2.4, 0, 2.4):
            m.box(x - 0.5, -8 - band + 0.3, -r - 0.25, 1, 1, 0.3, sw=gem_sw, glow=glow_gems)
        return m
    return build


def horns(base=(1.8, 1.8), segs=3, curl=18, spread=2.6, z=-1.0, tip_glow=False, sw=0, tip_sw=2, up=0):
    def build():
        m = M("head")
        for ex in (-1, 1):
            w, h = base
            p = m.cube((-w / 2, -h, -w / 2), (w, h, w), pivot=(ex * spread, -8, z), rot=(up, 0, ex * curl), sw=sw)
            for s in range(1, segs):
                w2 = w * (1 - s / (segs + 1))
                last = s == segs - 1
                p = m.cube((-w2 / 2, -h, -w2 / 2), (w2, h, w2), pivot=(0, -h, 0), rot=(up * 0.5, 0, ex * curl),
                           parent=p, sw=tip_sw if last else sw, glow=tip_glow and last)
        return m
    return build


def helm(top=3.2, sw=0, trim_sw=2, nose=True, inflate=0.15, extra=None):
    def build():
        m = M("head")
        m.box(-4.7, -8 - top + 1.8, -4.7, 9.4, top, 9.4, sw=sw, inflate=inflate)
        m.box(-4.8, -6.6, -4.8, 9.6, 0.8, 9.6, sw=trim_sw)
        if nose:
            m.box(-0.5, -6.6, -5.0, 1, 3, 0.5, sw=trim_sw)
        if extra:
            extra(m)
        return m
    return build


def pet_extra(base, extra):
    """A critter (or other pet) plus a few extra parts."""
    def build():
        m = base()
        extra(m)
        return m
    return build


def stick_pack(length=14, rot=20, head=None, sw=0, head_sw=2, sway=0):
    """Something long carried on the back at an angle (a sword, a staff, a fishing rod), with a head on top."""
    def build():
        m = M("back")
        r = _e(m, "pole", (0, 7, 1.2), (0, 0, rot))
        m.cube((-0.5, -length / 2, -0.5), (1, length, 1), parent=r, sw=sw)
        if head:
            head(m, r, -length / 2)
        if sway:
            m.anim("sway", [sway, 0.1], r)
        return m
    return build


def gear_boots(top=8, sw=0, sole_sw=2, extra=None, n=0, trail_sw=4, inflate=0.3, toe=0.0, **kw):
    def build():
        m = M("legs")
        boot_shell(m, top=top, sw=sw, sole_sw=sole_sw, toe=toe, inflate=inflate)
        if extra:
            extra(m)
        if n:
            trail(m, n, trail_sw, **kw)
        return m
    return build


def mask(art, glow="", y=-4.0, px=1.0, z=-4.75, depth=0.45, extra=None):
    def build():
        m = M("head")
        px_art(m, art, 0, y, z, px=px, depth=depth, glow=glow)
        if extra:
            extra(m)
        return m
    return build


def orb_pet(r=2.2, ring=False, eye=True, glow=False, sats=0, wings_kind=None, extra=None):
    def build():
        m = M("shoulder")
        body = _e(m, "orb")
        m.cube((-r, -r, -r), (2 * r, 2 * r, 2 * r), parent=body, sw=0, glow=glow, inflate=0.1)
        if eye:
            m.cube((-r * 0.5, -r * 0.5, -r - 0.15), (r, r, 0.3), parent=body, sw=6)
            m.cube((-r * 0.2, -r * 0.2, -r - 0.25), (r * 0.4, r * 0.4, 0.2), parent=body, sw=4, glow=True)
        if ring:
            rr = _e(m, "ring", rot=(18, 0, 0))
            for i in range(10):
                a = i / 10 * math.tau
                m.cube((-0.5, -0.15, -0.5), (1, 0.3, 1), pivot=(math.cos(a) * (r + 1.6), 0, math.sin(a) * (r + 1.6)), parent=rr, sw=2, glow=True)
            m.anim("spin", [3, 1], rr)
        for i in range(sats):
            s = _e(m, f"sat{i}", rot=(0, i * 120, 0))
            m.cube((r + 1.2, -0.5, -0.5), (1, 1, 1), parent=s, sw=2, glow=True)
            m.anim("spin", [4 + i, 1], s)
        if wings_kind:
            for ex in (-1, 1):
                w = m.cube((0 if ex > 0 else -3, -1.2, -0.2), (3, 2.4, 0.4), pivot=(ex * r, -0.5, 0.5), sw=2, name=f"w{ex}")
                m.anim("flap", [0, ex * -35, 0.25, 0.4], w)
        if extra:
            extra(m)
        m.anim("bob", [1.2, 0.1])
        m.anim("follow", [8])
        return m
    return build


def aura(shape, count, radius, y, speed, cols, **kw):
    """orbit_aura with one swatch per colour."""
    sws = tuple(range(0, 2 * len(cols), 2))
    return orbit_aura(shape, count, radius, y, speed, sws=sws, **kw), [x for c in cols for x in (("glow", c) if kw.get("glow", True) else ("noise", c),) * 2]


# pixel art used by several items
STAR = """
...3...
..333..
3333333
.33333.
.3...3.
"""
HEART = """
.33.33.
3333333
3333333
.33333.
..333..
...3...
"""


# ================================================================ MYTHIC REALMS

def _hat_dragon_helm():
    m = helm(top=3.2, sw=0, trim_sw=2)()
    for z in (-1.4, 0.8, 3):
        m.cube((-0.2, -2.2, -0.9), (0.4, 2.2, 1.8), pivot=(0, -9.6, z), rot=(40, 0, 0), sw=2)
    for ex in (-1, 1):
        p = m.cube((-0.7, -1.8, -0.7), (1.4, 1.8, 1.4), pivot=(ex * 3.8, -9, 1.5), rot=(-30, 0, ex * 25), sw=4)
        m.cube((-0.5, -1.8, -0.5), (1, 1.8, 1), pivot=(0, -1.8, 0), rot=(-25, 0, 0), parent=p, sw=4)
    return m


def _hat_elf_circlet():
    m = M("head")
    m.box(-4.65, -6.6, -4.65, 9.3, 0.6, 9.3, sw=0)
    for ex in (-1, 1):
        for k in range(3):
            m.cube((-0.4, -1.6, -0.2), (0.8, 1.6, 0.4), pivot=(ex * (1.2 + k * 1.1), -6.6, -4.7), rot=(0, 0, ex * (15 + k * 15)), sw=2)
    g = m.cube((-0.6, -0.6, -0.2), (1.2, 1.2, 0.4), pivot=(0, -6.3, -4.9), sw=4, glow=True)
    m.anim("pulse", [0.7, 1.0, 0.15], g)
    return m


def _hat_phoenix_crest():
    m = M("head")
    for i, (z, h) in enumerate(((-3, 4), (-1.5, 5.5), (0, 6), (1.5, 5), (3, 3.5))):
        f = m.cube((-0.4, -h, -0.6), (0.8, h, 1.2), pivot=(0, -8, z), rot=(-20 + i * 12, 0, 0), sw=0 if i % 2 else 2, glow=True, name=f"f{i}")
        m.anim("sway", [5, 0.1 + i * 0.02], f)
    return m


def _hat_valkyrie_helm():
    def extra(m):
        for ex in (-1, 1):
            w = m.cube((0 if ex > 0 else -4, -3.5, -0.3), (4, 3.5, 0.6), pivot=(ex * 4.8, -7.6, 0), rot=(0, ex * -20, ex * -25), sw=4, name=f"w{ex}")
            m.anim("flap", [0, ex * -10, 0.1, 0.2], w)
    return helm(top=3.0, sw=0, trim_sw=2, extra=extra)()


def _hat_thorn_crown():
    m = crown(points=4, height=3, sw=0, gem_sw=4, tip_sw=2)()
    return m


def _pack_greatsword():
    def head(m, r, top):
        m.cube((-2.4, top + 3.4, -0.6), (4.8, 0.8, 1.2), parent=r, sw=2)
        m.cube((-0.5, top + 4.2, -0.5), (1, 3.2, 1), parent=r, sw=4)
        m.cube((-0.8, top + 7.4, -0.8), (1.6, 1.6, 1.6), parent=r, sw=6, glow=True)
    def build():
        m = M("back")
        r = _e(m, "blade", (0, 6, 1.2), (0, 0, 180 - 25))
        m.cube((-1, -7, -0.3), (2, 10.4, 0.6), parent=r, sw=0)
        m.cube((-0.3, -7.8, -0.3), (0.6, 0.8, 0.6), parent=r, sw=0)
        head(m, r, -7)
        return m
    return build()


def _pack_spellbook():
    m = M("back")
    b = _e(m, "book", (0, 5, 2.5), (0, 0, 8))
    m.cube((-3.5, -4.5, -1.5), (7, 9, 3), parent=b, sw=0)
    m.cube((-3.2, -4.2, -1.6), (6.4, 8.4, 3.2), parent=b, sw=2)
    m.cube((-1.2, -1.2, 1.5), (2.4, 2.4, 0.3), parent=b, sw=4, glow=True)
    m.box(-0.4, 0, -0.3, 0.8, 11, 0.3, sw=6)
    m.anim("sway", [4, 0.06], b)
    return m


def _pack_quiver():
    m = M("back")
    q = _e(m, "quiver", (1.5, 6, 1.6), (0, 0, -20))
    m.cube((-1.8, -5, -1.4), (3.6, 10, 2.8), parent=q, sw=0)
    m.cube((-1.9, -5.2, -1.5), (3.8, 1, 3), parent=q, sw=2)
    for i, x in enumerate((-1, 0, 1)):
        m.cube((-0.15, -9, -0.15), (0.3, 4, 0.3), pivot=(x * 0.9, -4.2, 0), parent=q, sw=2)
        m.cube((-0.5, -10.4, -0.15), (1, 1.6, 0.3), pivot=(x * 0.9, -4.2, 0), parent=q, sw=4)
    return m


def _pack_war_banner():
    m = M("back")
    m.box(-0.4, -12, 0.6, 0.8, 23, 0.8, sw=2)
    f = _e(m, "flag", (0.4, -11.5, 1))
    px_art(m, """
00000
01110
01310
01110
00000
00.00
0...0
""", 3, 3.5, -0.2, px=1.2, depth=0.3, glow="3", parent=f)
    m.anim("sway", [8, 0.08], f)
    return m


def _pet_mini_unicorn():
    m = critter(body=(4.6, 4, 6), head=(3.4, 3.4, 3.6), ears="pointy", tail="fluffy", tail_sw=4)()
    m.cube((-0.4, -2.6, -0.4), (0.8, 2.6, 0.8), pivot=(0, -1.7, -1.4), rot=(-20, 0, 0), parent="head", sw=4, glow=True)
    return m


def _pet_mimic():
    m = M("shoulder")
    m.box(-2.6, -0.4, -2.2, 5.2, 2.8, 4.4, sw=0)
    lid = m.cube((-2.6, -1.8, -4.4), (5.2, 1.8, 4.4), pivot=(0, -0.4, 2.2), sw=0, name="lid")
    m.anim("bob", [0.5, 0.3], lid)
    for x in (-1.8, -0.6, 0.6, 1.8):
        m.cube((-0.3, 0, -0.3), (0.6, 0.7, 0.4), pivot=(x, -0.4, -2.1), sw=2)
    m.cube((-0.5, -0.6, -0.2), (1, 1, 0.3), pivot=(0, 0.6, -2.3), sw=4, glow=True)
    m.anim("bob", [1.2, 0.18])
    m.anim("follow", [8])
    return m


def _pet_golem():
    m = M("shoulder")
    m.box(-2.4, -1.6, -1.6, 4.8, 4, 3.2, sw=0)
    m.box(-1.4, -3.8, -1.4, 2.8, 2.2, 2.8, sw=0)
    m.box(-0.9, -3, -1.5, 0.6, 0.5, 0.2, sw=4, glow=True)
    m.box(0.3, -3, -1.5, 0.6, 0.5, 0.2, sw=4, glow=True)
    for ex in (-1, 1):
        a = m.cube((-0.8, 0, -0.8), (1.6, 3.6, 1.6), pivot=(ex * 3.2, -1.4, 0), sw=2, name=f"a{ex}")
        m.anim("sway", [ex * 6, 0.1], a)
    m.box(-1.6, -0.4, -1.7, 3.2, 1, 0.2, sw=6, glow=True)
    m.anim("bob", [0.8, 0.07])
    m.anim("follow", [6])
    return m


def _pet_dragon_egg():
    m = M("shoulder")
    e = _e(m, "egg")
    for k, (w, h, y) in enumerate(((2.6, 1.4, -3.6), (3.8, 2, -2.2), (4.2, 2.4, -0.2), (3.6, 1.6, 2.2))):
        m.cube((-w / 2, y, -w / 2), (w, h, w), parent=e, sw=0 if k % 2 == 0 else 2)
    for x, y, z in ((-1.5, -1, -2.15), (1, 0.6, -2.15), (0.4, -2.4, -1.95)):
        m.cube((-0.4, -0.4, -0.1), (0.8, 0.8, 0.2), pivot=(x, y, z), parent=e, sw=4, glow=True)
    m.anim("sway", [10, 0.25], e)
    m.anim("bob", [0.6, 0.12])
    m.anim("follow", [8])
    return m


def _pet_spellbook():
    m = M("shoulder")
    for ex in (-1, 1):
        c = m.cube((0 if ex > 0 else -3, -2.2, -0.3), (3, 4.4, 0.6), pivot=(0, 0, 0), sw=0, name=f"c{ex}")
        m.cube((0 if ex > 0 else -2.7, -2, ex * 0.2 - 0.1), (2.7, 4, 0.3), pivot=(0, 0, 0), parent=c, sw=2)
        m.anim("flap", [0, ex * -30, 0.15, 0.25], c)
    s = m.cube((-0.5, -0.5, -0.5), (1, 1, 1), pivot=(0, -3.6, 0), sw=4, glow=True, name="spark")
    m.anim("spin", [6, 1], s)
    m.anim("bob", [1.4, 0.1])
    m.anim("follow", [8])
    return m


def _face_wizard_beard():
    return mask("""
.00000.
0000000
0000000
.00000.
..000..
...0...
""", y=0.8, z=-4.9, depth=0.8, px=1.1)()


MYTHIC = [
    # hats
    ("hat_dragon_helm", "hat", "Dragon Helm", 1050, "A scaled helm with back spikes and two swept horns", _hat_dragon_helm, pal("4A2A2A", "C8A040", "E8D8B0")),
    ("hat_elf_circlet", "hat", "Elf Circlet", 600, "A thin silver circlet with leaves and a glowing gem", _hat_elf_circlet, pal("D8DCE4", "5AB84A") + _g("7AF0FF")),
    ("hat_runic_crown", "hat", "Runic Crown", 950, "A stone crown carved with glowing runes", crown(points=4, height=2.2, sw=0, gem_sw=2), pal("5A6070") + _g("3AC8FF")),
    ("hat_phoenix_crest", "hat", "Phoenix Crest", 900, "A crest of burning feathers swaying on your head", _hat_phoenix_crest, _g("FF6A1A") + _g("FFD23A")),
    ("hat_floating_tome", "hat", "Floating Tome", 700, "An open book of spells turning slowly above you",
     floater("""
00.00
01.10
01.10
01310
00000
""", glow="3"), pal("6A2A1A", "F2E8D0") + pal("8A3AFF", "C87AFF")),
    ("hat_minotaur_horns", "hat", "Minotaur Horns", 650, "Two thick bull horns that curve forward", horns(base=(2.2, 1.8), segs=3, curl=-30, spread=3.8, z=-0.5, up=-20), pal("E8DCC0", "3A3A3A")),
    ("hat_valkyrie_helm", "hat", "Valkyrie Helm", 900, "A shining helm with white wings on the sides", _hat_valkyrie_helm, pal("C8CCD4", "E8B43A", "FFFFFF")),
    ("hat_crystal_spire", "hat", "Crystal Spire", 800, "A tall magic crystal hovering over your head",
     floater("""
..3..
.333.
.323.
33223
.323.
.333.
..3..
""", glow="23", px=0.8, y=-13.5), _g("B87AFF") * 2 + _g("E8C8FF") + _g("FFFFFF")),
    ("hat_oracle_eye", "hat", "Oracle Eye", 850, "An all-seeing eye floating above you",
     floater("""
..000..
.01110.
0112110
0123210
0112110
.01110.
..000..
""", glow="23", px=0.6), pal("C8A040", "F2EEE4") + _g("3AC8FF") + _g("1A1A40")),
    ("hat_thorn_crown", "hat", "Thorn Crown", 550, "A dark crown of thorns with red stones", _hat_thorn_crown, pal("3A2A2A", "5A3A2A") + _g("FF2A3A")),
    # back
    ("wings_seraph", "back", "Seraph Wings", 1200, "Six rows of shining white feathers", wings(wing_feather, base_sw=0, tip_sw=2, span=16, rows=6, glow=True, flap=20), _g("FFFFFF") + _g("FFE98A")),
    ("wings_wyvern", "back", "Wyvern Wings", 1100, "Huge green dragon wings with claws", wings(wing_membrane, bone_sw=0, skin_sw=2, span=15, flap=32), pal("2A4A2A", "4E8A3A")),
    ("wings_fae", "back", "Fae Wings", 750, "Glimmering wings of the forest folk", wings(wing_insect, upper_sw=0, lower_sw=2, size=(6, 9), lower=(5, 6), glow=True), [("clear", "BFFFD8", 150)] * 2 + [("clear", "E8C8FF", 150)] * 2),
    ("wings_griffin", "back", "Griffin Wings", 950, "Golden brown wings of a griffin", wings(wing_feather, base_sw=0, tip_sw=2, span=13, rows=5, flap=26), pal("C8963A", "6A4A2A")),
    ("wings_runic", "back", "Runic Wings", 1050, "Stone shards held together by glowing runes", wings(wing_shards, sws=[0, 2, 4], count=6, length=11), pal("5A6070") + _g("3AC8FF") + pal("3A4050")),
    ("wings_shadow_drake", "back", "Shadow Drake Wings", 1150, "Dark ragged wings that drink the light", wings(wing_membrane, bone_sw=0, skin_sw=2, span=14, flap=36), pal("1A1420", "3A1A4A")),
    ("pack_greatsword", "back", "Greatsword", 900, "A huge sword with a glowing pommel stone", _pack_greatsword, pal("D8E2EC", "6A4A2A", "C8A040") + _g("FF3A3A")),
    ("pack_spellbook", "back", "Spellbook", 700, "A heavy book of spells with a glowing seal", _pack_spellbook, pal("5A2A6A", "F2E8D0") + _g("C87AFF") + pal("3A2A1A")),
    ("pack_ranger_quiver", "back", "Ranger Quiver", 550, "A leather quiver full of feathered arrows", _pack_quiver, pal("8A5A2A", "D8D8D8", "E8E8F0")),
    ("pack_war_banner", "back", "War Banner", 800, "A tall banner with your clan's sun", _pack_war_banner, pal("1A3A8A", "C8202A", "8A6A3A") + _g("FFD24A")),
    # pets
    ("pet_baby_griffin", "pet", "Baby Griffin", 950, "A golden griffin chick flapping its wings", critter(body=(4.6, 4, 5.6), head=(3.4, 3.2, 3.4), ears="tufts", tail="thin", wings="bird"), pal("C8963A", "F2E8D0", "8A5A2A", "1A1A1A")),
    ("pet_mini_unicorn", "pet", "Mini Unicorn", 950, "A little white unicorn with a glowing horn", _pet_mini_unicorn, pal("F6F2F6", "FFB0D0") + _g("B87AFF") + pal("1A1A1A")),
    ("pet_phoenix_chick", "pet", "Phoenix Chick", 1000, "A tiny burning bird that never goes out", critter(body=(3.6, 3.6, 4), head=(3, 3, 3), wings="bird", tail="fluffy", legs=False, glow=True), _g("FF6A1A") + _g("FFD23A") + _g("FF8A2A") + pal("1A1A1A")),
    ("pet_baby_wyvern", "pet", "Baby Wyvern", 1000, "A green baby dragon with leathery wings", critter(body=(4.4, 3.8, 6), head=(3.4, 3, 4), ears="pointy", tail="thin", wings="fast"), pal("4E8A3A", "E8C860", "2A4A2A", "FFD23A")),
    ("pet_mimic", "pet", "Mimic", 750, "A treasure chest with teeth. Do not open it", _pet_mimic, pal("8A5A2A", "F2F2F2") + _g("FFD24A")),
    ("pet_floating_eye", "pet", "Watcher Eye", 800, "A floating eye with a ring of runes", orb_pet(r=2, ring=True), pal("5A2A6A") + _g("C87AFF") + _g("FF3A3A") + pal("F2EEE4")),
    ("pet_golem", "pet", "Stone Golem", 850, "A small stone golem with glowing runes", _pet_golem, pal("7A7A80", "5A5A60") + _g("3AC8FF") + _g("3AC8FF")),
    ("pet_fairy", "pet", "Fairy", 700, "A tiny glowing fairy buzzing around you", orb_pet(r=1, eye=False, glow=True, wings_kind=True), _g("FFF2A0") + [("clear", "BFFFD8", 150)] * 2),
    ("pet_dragon_egg", "pet", "Dragon Egg", 700, "A wobbling egg with something glowing inside", _pet_dragon_egg, pal("3A1A4A", "5A2A6A") + _g("C87AFF")),
    ("pet_spellbook", "pet", "Living Spellbook", 750, "A book that flaps its covers like wings", _pet_spellbook, pal("6A2A1A", "F2E8D0") + _g("FFD24A")),
    # auras
    ("aura_rune_circle", "aura", "Rune Circle", 850, "Glowing runes spinning at your feet", *aura("flat", 10, 8, 1, 0.02, ["3AC8FF", "8AE8FF"], spin=[2, 1], size=1.1)),
    ("aura_fairy_dust", "aura", "Fairy Dust", 600, "Glittering dust drifting around you", *aura("cube", 16, 7, 8, 0.015, ["FFF2A0", "BFFFD8"], bob=[8, 0.07], size=0.4)),
    ("aura_dragon_fire", "aura", "Dragon Fire", 1000, "Fireballs racing around you", *aura("comet", 5, 9, 10, 0.05, ["FF5A1A", "FFB43A"], bob=[2, 0.1], size=1.2)),
    ("aura_holy_light", "aura", "Holy Light", 900, "A golden spiral of light rising around you", *aura("helix", 10, 7, 8, 0.03, ["FFE98A", "FFFFFF"], size=0.9)),
    ("aura_spirit_orbs", "aura", "Spirit Orbs", 750, "Pale spirits circling you slowly", *aura("cube", 6, 9, 10, 0.012, ["BFEFFF", "E8F4FF"], bob=[5, 0.05], size=1)),
    ("aura_enchant_glyphs", "aura", "Enchant Glyphs", 700, "Enchanting table letters floating around you", *aura("coin", 9, 8, 12, 0.02, ["B87AFF", "E8C8FF"], bob=[3, 0.08], spin=[4, 1], size=0.8)),
    ("aura_moon_shards", "aura", "Moon Shards", 800, "Silver crescent shards orbiting you", *aura("petal", 7, 9, 8, 0.025, ["E8ECF2", "BFD8FF"], spin=[3, 1], size=1.3)),
    # boots
    ("boots_knight_greaves", "boots", "Knight Greaves", 650, "Heavy steel boots with golden trim", gear_boots(top=7, sw=0, sole_sw=2, toe=0.4, extra=lambda m: m.box(-2.6, 8.6, -2.6, 5.2, 0.8, 5.2, sw=2)), pal("C8CCD4", "C8A040")),
    ("boots_elven", "boots", "Elven Boots", 600, "Soft green boots that leave leaves behind", gear_boots(top=6, sw=0, sole_sw=2, n=5, trail_sw=4, glow=False, size=0.8), pal("3A6A2A", "8A6A3A", "6AC84A")),
    ("boots_dragon_claw", "boots", "Dragon Claws", 850, "Scaled feet with sharp claws", gear_boots(top=8, sw=0, sole_sw=0, toe=0.8, extra=lambda m: [m.cube((-0.3, -0.3, -1.4), (0.6, 0.6, 1.4), pivot=(x, 11.6, -2.6), rot=(25, 0, 0), sw=2) for x in (-1.6, 0, 1.6)]), pal("2A4A2A", "E8DCC0")),
    ("boots_runic", "boots", "Runic Boots", 800, "Stone boots that leave glowing runes", gear_boots(top=7, sw=0, sole_sw=2, n=6, trail_sw=4, size=0.7), pal("5A6070", "3A4050") + _g("3AC8FF")),
    ("boots_pegasus", "boots", "Pegasus Boots", 950, "White boots with feathered wings", gear_boots(top=8, sw=0, sole_sw=2, extra=lambda m: [m.anim("flap", [0, ex * -25, 0.3, 0.5], m.cube((0 if ex > 0 else -3, -1.6, -0.2), (3, 2, 0.4), pivot=(ex * 2.3, 8.8, 1), rot=(0, ex * 25, ex * -20), sw=4, name=f"w{ex}")) for ex in (-1, 1)]), pal("F6F6F6", "C8A040", "FFFFFF")),
    ("boots_shadow_step", "boots", "Shadow Step", 750, "Dark boots that leave smoke behind", gear_boots(top=8, sw=0, sole_sw=2, n=7, trail_sw=4, glow=False, size=0.9, rise=3), pal("1A1420", "2A1A3A", "4A3A5A")),
    # face
    ("face_knight_visor", "face", "Knight Visor", 650, "A steel visor with breathing slits", mask("""
000000000
0.......0
011111110
000000000
010101010
000000000
""", y=-3.6), pal("C8CCD4", "1A1A1A")),
    ("face_elf_markings", "face", "Elf Markings", 400, "Glowing green marks under your eyes", mask("""
1.......1
.1.....1.
..1...1..
""", glow="1", y=-2.8, depth=0.1, z=-4.62), pal("000000") + _g("6AFF8A")),
    ("face_dragon_mask", "face", "Dragon Mask", 900, "A fierce dragon face with glowing eyes", mask("""
0.......0
00.....00
000000000
022000220
000000000
.0303030.
..00000..
""", glow="2", y=-3.6), pal("8A1A1A") + _g("FFD23A") + pal("1A1A1A", "F2EEE4")),
    ("face_oracle_veil", "face", "Oracle Veil", 600, "A thin veil with golden coins", mask("""
111111111
000000000
000000000
1.1.1.1.1
""", y=-1.6, depth=0.2), [("clear", "E8D8FF", 150)] * 2 + pal("E8B43A")),
    ("face_rune_tattoo", "face", "Rune Tattoo", 450, "Glowing runes across your face", mask("""
1.1...1.1
.1.....1.
1.1...1.1
.........
...111...
""", glow="1", y=-3.6, depth=0.1, z=-4.62), pal("000000") + _g("3AC8FF")),
    ("face_wizard_beard", "face", "Wizard Beard", 500, "A long white beard for a wise old wizard", _face_wizard_beard, pal("F2F2F2")),
    ("face_phantom_mask", "face", "Phantom Mask", 700, "A half mask of white porcelain", mask("""
....00000
...000000
...010010
...000000
....00000
.....000.
""", y=-3.8), pal("F2EEE4", "1A1A1A")),
]


# ================================================================ NEON FUTURE

def _hat_cyber_helmet():
    m = helm(top=3.4, sw=0, trim_sw=2, nose=False, inflate=0.2)()
    v = m.cube((-4, -1, -0.2), (8, 2, 0.4), pivot=(0, -5.6, -5), sw=4, glow=True, name="visor")
    m.anim("pulse", [0.6, 1.0, 0.3], v)
    for ex in (-1, 1):
        m.box(ex * 4.9 - 0.5, -8, -1, 1, 3, 2, sw=2)
    return m


def _hat_holo_halo():
    m = M("head")
    r = _e(m, "ring", (0, -11, 0))
    for i in range(16):
        a = i / 16 * math.tau
        m.cube((-0.5, -0.5 if i % 2 else -0.2, -0.5), (1, 1 if i % 2 else 0.4, 1), pivot=(math.cos(a) * 5, 0, math.sin(a) * 5), parent=r, sw=0 if i % 2 else 2, glow=True)
    m.anim("spin", [6, 1], r)
    m.anim("pulse", [0.6, 1.0, 0.2], r)
    return m


def _hat_antenna_array():
    m = M("head")
    m.box(-4.7, -8.6, -4.7, 9.4, 0.6, 9.4, sw=0)
    for i, (x, z, h) in enumerate(((-3, -2, 5), (-1, 2, 7), (2, -1, 6), (3.2, 3, 4))):
        m.cube((-0.2, -h, -0.2), (0.4, h, 0.4), pivot=(x, -8.6, z), sw=2)
        t = m.cube((-0.5, -0.5, -0.5), (1, 1, 1), pivot=(x, -8.6 - h, z), sw=4, glow=True, name=f"t{i}")
        m.anim("pulse", [0.2, 1.0, 0.3 + i * 0.13], t)
    return m


def _hat_led_cap():
    def extra(m, r, h):
        for i in range(5):
            led = m.cube((-0.4, -0.4, -0.1), (0.8, 0.8, 0.2), pivot=(-2.4 + i * 1.2, -1.6, -3.95), parent=r, sw=4, glow=True, name=f"led{i}")
            m.anim("pulse", [0.2, 1.0, 0.25 + i * 0.07], led)
    return brim_hat(brim=(9.4, 0.5, 6), crown=(8.6, 3.2, 8.6), band_sw=2, extras=[extra])()


def _hat_hover_drone():
    m = M("head")
    d = _e(m, "drone", (0, -13, 0))
    m.cube((-2, -0.8, -2), (4, 1.6, 4), parent=d, sw=0)
    m.cube((-0.6, -0.4, -2.2), (1.2, 0.8, 0.3), parent=d, sw=4, glow=True)
    for i, (x, z) in enumerate(((-3, -3), (3, -3), (-3, 3), (3, 3))):
        m.cube((-0.2, -0.3, -0.2), (0.4, 0.6, 0.4), pivot=(x * 0.8, -0.6, z * 0.8), parent=d, sw=2)
        p = m.cube((-1.6, -0.1, -0.3), (3.2, 0.2, 0.6), pivot=(x, -1, z), parent=d, sw=2, name=f"prop{i}")
        m.anim("spin", [30, 1], p)
    m.anim("bob", [1, 0.15], d)
    return m


def _hat_neon_mohawk():
    m = M("head")
    for i, z in enumerate((-3.6, -1.8, 0, 1.8, 3.6)):
        h = 4 - abs(z) * 0.3
        s = m.cube((-0.5, -h, -0.6), (1, h, 1.2), pivot=(0, -8, z), rot=(-10 + i * 5, 0, 0), sw=0 if i % 2 == 0 else 2, glow=True, name=f"s{i}")
        m.anim("pulse", [0.6, 1.0, 0.3 + i * 0.05], s)
    return m


def _hat_data_cube():
    m = M("head")
    c = _e(m, "cube", (0, -13, 0), (35, 0, 35))
    m.cube((-1.8, -1.8, -1.8), (3.6, 3.6, 3.6), parent=c, sw=0, glow=True)
    m.cube((-2.1, -2.1, -2.1), (4.2, 0.4, 4.2), parent=c, sw=2)
    m.cube((-2.1, 1.7, -2.1), (4.2, 0.4, 4.2), parent=c, sw=2)
    m.anim("spin", [4, 1], c)
    m.anim("bob", [0.8, 0.09], c)
    return m


def _hat_satellite_dish():
    m = M("head")
    m.box(-0.4, -11, -0.4, 0.8, 3, 0.8, sw=2)
    d = _e(m, "dish", (0, -11, 0), (-30, 0, 0))
    m.cube((-3, -0.4, -3), (6, 0.4, 6), parent=d, sw=0)
    m.cube((-2, -0.8, -2), (4, 0.4, 4), parent=d, sw=0)
    m.cube((-0.2, -3, -0.2), (0.4, 3, 0.4), parent=d, sw=2)
    m.cube((-0.5, -3.6, -0.5), (1, 1, 1), parent=d, sw=4, glow=True)
    m.anim("spin", [1.5, 1], d)
    return m


def _pack_reactor():
    m = M("back")
    m.box(-3.6, 1, 0, 7.2, 10, 3, sw=0)
    for y in (1, 10):
        m.box(-3.8, y, -0.2, 7.6, 1, 3.4, sw=2)
    core = m.cube((-1.6, -2.6, -0.5), (3.2, 5.2, 1), pivot=(0, 6, 3.3), sw=4, glow=True, name="core")
    m.anim("pulse", [0.5, 1.0, 0.25], core)
    for ex in (-1, 1):
        m.box(ex * 4 - 0.5, 2, 1, 1, 8, 1, sw=6, glow=True)
    return m


def _pack_mech_arm():
    m = M("back")
    m.box(-3, 2, 0, 6, 6, 2.5, sw=0)
    a = m.cube((-0.8, -6, -0.8), (1.6, 6, 1.6), pivot=(2.6, 3, 1.5), rot=(0, 0, -40), sw=2, name="arm")
    b = m.cube((-0.7, -5, -0.7), (1.4, 5, 1.4), pivot=(0, -6, 0), rot=(0, 0, 70), parent=a, sw=2, name="fore")
    m.cube((-1.2, -1.6, -1.2), (2.4, 1.6, 2.4), pivot=(0, -5, 0), parent=b, sw=4, glow=True)
    m.anim("sway", [8, 0.08], a)
    m.anim("sway", [12, 0.11], b)
    return m


def _pack_server_rack():
    m = M("back")
    m.box(-3.8, 0.5, 0, 7.6, 11, 3.6, sw=0)
    for i in range(5):
        y = 1.4 + i * 2
        m.box(-3.2, y, 3.6, 6.4, 1.4, 0.2, sw=2)
        for k in range(3):
            led = m.cube((-0.3, -0.3, -0.1), (0.6, 0.6, 0.2), pivot=(1 + k * 0.8, y + 0.7, 3.9), sw=4 if (i + k) % 2 else 6, glow=True, name=f"l{i}{k}")
            m.anim("pulse", [0.1, 1.0, 0.5 + ((i * 3 + k) % 5) * 0.21], led)
    return m


def _pack_hover_board():
    m = M("back")
    b = _e(m, "board", (0, 6, 1), (0, 0, 70))
    m.cube((-2.4, -7, -0.4), (4.8, 14, 0.8), parent=b, sw=0)
    for y in (-4.6, 4.6):
        g = m.cube((-1.6, -1.6, 0.4), (3.2, 3.2, 0.6), pivot=(0, y, 0), parent=b, sw=4, glow=True, name=f"g{int(y)}")
        m.anim("pulse", [0.5, 1.0, 0.4], g)
    m.cube((-2.5, -7, -0.45), (5, 0.6, 0.9), parent=b, sw=2)
    m.cube((-2.5, 6.4, -0.45), (5, 0.6, 0.9), parent=b, sw=2)
    return m


def _pack_energy_sword():
    def build():
        m = M("back")
        r = _e(m, "sword", (0, 6, 1.2), (0, 0, 155))
        m.cube((-0.8, 3, -0.6), (1.6, 4, 1.2), parent=r, sw=0)
        m.cube((-1.6, 2.4, -0.7), (3.2, 0.8, 1.4), parent=r, sw=2)
        bl = m.cube((-0.6, -9.6, -0.3), (1.2, 12, 0.6), parent=r, sw=4, glow=True, name="blade")
        m.anim("pulse", [0.75, 1.0, 0.35], bl)
        return m
    return build()


def _pet_drone():
    m = M("shoulder")
    m.box(-1.8, -0.8, -1.8, 3.6, 1.6, 3.6, sw=0)
    m.box(-0.6, -0.3, -1.95, 1.2, 0.6, 0.2, sw=4, glow=True)
    m.box(-0.8, 0.8, -0.8, 1.6, 0.8, 1.6, sw=2)
    for i, (x, z) in enumerate(((-2.6, -2.6), (2.6, -2.6), (-2.6, 2.6), (2.6, 2.6))):
        p = m.cube((-1.4, -0.1, -0.25), (2.8, 0.2, 0.5), pivot=(x, -1.2, z), sw=2, name=f"prop{i}")
        m.anim("spin", [30, 1], p)
    m.anim("bob", [1, 0.15])
    m.anim("follow", [8])
    return m


def _pet_cube_bot():
    m = M("shoulder")
    m.box(-2.2, -2.2, -2.2, 4.4, 4.4, 4.4, sw=0)
    px_art(m, """
1.1
...
111
""", 0, -0.2, -2.45, px=0.9, depth=0.2, glow="1")
    a = m.cube((-0.15, -2, -0.15), (0.3, 2, 0.3), pivot=(0, -2.2, 0), sw=2, name="ant")
    m.cube((-0.4, -2.6, -0.4), (0.8, 0.8, 0.8), pivot=(0, -2.2, 0), sw=4, glow=True, parent=a)
    m.anim("sway", [15, 0.2], a)
    m.anim("bob", [1.4, 0.16])
    m.anim("follow", [8])
    return m


def _pet_satellite():
    m = M("shoulder")
    s = _e(m, "sat", rot=(0, 0, 20))
    m.cube((-1.2, -1.2, -1.6), (2.4, 2.4, 3.2), parent=s, sw=0)
    for ex in (-1, 1):
        m.cube((0 if ex > 0 else -4.2, -0.1, -1.4), (4.2, 0.2, 2.8), pivot=(ex * 1.2, 0, 0), parent=s, sw=2, glow=True)
    m.cube((-0.5, -0.5, -2.4), (1, 1, 0.8), parent=s, sw=4, glow=True)
    m.anim("spin", [2, 1], s)
    m.anim("bob", [1, 0.08])
    m.anim("follow", [8])
    return m


def _pet_mini_mech():
    m = critter(body=(4.4, 3.4, 4.4), head=(3, 2.4, 3), legs=True)()
    m.cube((-1.2, -0.4, -0.2), (2.4, 0.8, 0.3), pivot=(0, 0, -1.6), parent="head", sw=4, glow=True)
    for ex in (-1, 1):
        m.box(ex * 2.6 - 0.6, -1.8, -0.6, 1.2, 1.2, 1.2, sw=2)
    return m


NEON = [
    # hats
    ("hat_cyber_helmet", "hat", "Cyber Helmet", 1000, "A sleek helmet with a pulsing light visor", _hat_cyber_helmet, pal("2A2A36", "5A5A6A") + _g("3AF0FF")),
    ("hat_holo_halo", "hat", "Holo Halo", 850, "A spinning ring of hologram light", _hat_holo_halo, _g("FF3AC8") + _g("3AF0FF")),
    ("hat_antenna_array", "hat", "Antenna Array", 600, "Four antennae blinking with signals", _hat_antenna_array, pal("3A3A46", "8A8A9A") + _g("FF3A6A")),
    ("hat_led_cap", "hat", "LED Cap", 550, "A cap with a row of blinking lights", _hat_led_cap, pal("1E1E26", "3AF0FF") + _g("3AF0FF")),
    ("hat_visor_crown", "hat", "Visor Crown", 800, "A crown of light bars for the cyber king", crown(points=3, height=3, band=1.2, sw=0, gem_sw=2, tip_sw=2), pal("2A2A36") + _g("FF3AC8")),
    ("hat_hover_drone", "hat", "Hover Drone", 950, "A tiny drone hovering over your head", _hat_hover_drone, pal("D8DCE4", "3A3A46") + _g("3AF0FF")),
    ("hat_neon_mohawk", "hat", "Neon Mohawk", 650, "A mohawk of glowing neon tubes", _hat_neon_mohawk, _g("FF3AC8") + _g("3AF0FF")),
    ("hat_data_cube", "hat", "Data Cube", 700, "A glowing cube of data turning above you", _hat_data_cube, _g("3AF0FF") + pal("2A2A36")),
    ("hat_satellite_dish", "hat", "Satellite Dish", 600, "A dish on your head scanning the sky", _hat_satellite_dish, pal("D8DCE4", "5A5A6A") + _g("FF3A3A")),
    ("hat_glitch_crown", "hat", "Glitch Crown", 900, "A crown of broken pixels floating above you",
     floater("""
1.2.1.2
1121211
2121212
1111111
""", glow="12", px=0.8), pal("000000") + _g("FF3AC8") + _g("3AF0FF")),
    # back
    ("wings_hardlight", "back", "Hardlight Wings", 1150, "Wings made of solid light pixels", wings(wing_pixel, sws=[0, 2, 4]), _g("3AF0FF") + _g("FF3AC8") + _g("FFFFFF")),
    ("wings_plasma", "back", "Plasma Wings", 1100, "Blades of hot plasma spreading out", wings(wing_shards, sws=[0, 2, 4], count=7, length=12), _g("B83AFF") + _g("FF3AC8") + _g("FFFFFF")),
    ("wings_nano", "back", "Nano Wings", 1000, "Folding metal plates with blue lights", wings(wing_mech, plate_sw=0, gear_sw=2, light_sw=4, span=12), pal("C8CCD4", "5A5A6A") + _g("3AC8FF")),
    ("wings_laser", "back", "Laser Wings", 950, "Thin red laser lines that flare out", wings(wing_shards, sws=[0, 2], count=5, length=14, flap=12), _g("FF2A3A") + _g("FF8A8A")),
    ("wings_circuit_moth", "back", "Circuit Moth Wings", 900, "Moth wings printed with circuit lines", wings(wing_insect, upper_sw=0, lower_sw=2, size=(8, 9), lower=(6, 6), glow=True), [("check", "1E3A2A", "3AFF8A")] * 2 + [("check", "1E2A3A", "3AC8FF")] * 2),
    ("pack_reactor", "back", "Arc Reactor", 1000, "A pulsing reactor core on your back", _pack_reactor, pal("3A3A46", "8A8A9A") + _g("3AF0FF") + _g("FF3AC8")),
    ("pack_mech_arm", "back", "Mech Arm", 950, "A robotic arm reaching over your shoulder", _pack_mech_arm, pal("3A3A46", "D8DCE4") + _g("FFB43A")),
    ("pack_server_rack", "back", "Server Rack", 750, "A tiny server with blinking lights", _pack_server_rack, pal("1E1E26", "3A3A46") + _g("6AFF4A") + _g("3AC8FF")),
    ("pack_hover_board", "back", "Hoverboard", 800, "A hoverboard with glowing pads", _pack_hover_board, pal("D8DCE4", "3A3A46") + _g("3AF0FF")),
    ("pack_energy_sword", "back", "Energy Sword", 1050, "A sword with a blade of pure energy", _pack_energy_sword, pal("3A3A46", "8A8A9A") + _g("3AF0FF")),
    # pets
    ("pet_buddy_drone", "pet", "Buddy Drone", 800, "A little quad drone that follows you", _pet_drone, pal("D8DCE4", "3A3A46") + _g("3AF0FF")),
    ("pet_robo_cat", "pet", "Robo Cat", 900, "A metal cat with glowing eyes", critter(body=(4.6, 3.6, 5.6), head=(3.6, 3.2, 3.4), ears="pointy", tail="thin", ear_sw=2, eye_sw=6), pal("C8CCD4", "5A5A6A", "8A8A9A") + _g("3AF0FF")),
    ("pet_robo_dog", "pet", "Robo Pup", 900, "A metal puppy with a wagging tail", critter(body=(5, 4, 6.4), head=(3.8, 3.4, 4), ears="round", tail="thin"), pal("E8ECF2", "3A3A46", "8A8A9A") + _g("FF3AC8")),
    ("pet_holo_fox", "pet", "Hologram Fox", 1000, "A see-through fox made of light", critter(body=(4.6, 3.6, 6), head=(3.6, 3.2, 3.4), ears="pointy", tail="fluffy", glow=True), _g("3AF0FF") * 3 + _g("FFFFFF")),
    ("pet_cube_bot", "pet", "Cube Bot", 650, "A smiling box robot with an antenna", _pet_cube_bot, pal("3A3A46", "3AF0FF", "8A8A9A") + _g("FF3AC8")),
    ("pet_satellite", "pet", "Mini Satellite", 750, "A satellite orbiting by your side", _pet_satellite, pal("D8DCE4") + _g("3A8AFF") + _g("FF3A3A")),
    ("pet_nano_bug", "pet", "Nano Bug", 600, "A tiny robot beetle with buzzing wings", critter(body=(3.6, 2.4, 4.4), head=(2.4, 1.8, 2), legs=False, wings="fast"), pal("3A3A46", "5A5A6A") + [("clear", "BFF6FF", 140)] * 2 + _g("6AFF4A")),
    ("pet_ai_orb", "pet", "AI Orb", 850, "A thinking orb with satellites", orb_pet(r=2, sats=3, glow=True), _g("3A8AFF") + _g("FFFFFF") + _g("3AF0FF") + pal("1A1A2A")),
    ("pet_pixel_ghost", "pet", "Pixel Ghost", 600, "A ghost straight out of an old arcade",
     floater("""
.0000.
000000
010010
000000
000000
0.00.0
""", spin=0, attach="shoulder", px=0.8, depth=1.6), _g("FF6AC8") + pal("1A1A40")),
    ("pet_mini_mech", "pet", "Mini Mech", 950, "A walking mech with a light-bar eye", _pet_mini_mech, pal("8A8A9A", "5A5A6A", "3A3A46") + _g("FFB43A")),
    # auras
    ("aura_binary", "aura", "Binary Rain", 650, "Bits of code spinning around you", *aura("cube", 18, 7, 10, 0.04, ["6AFF4A", "2AC83A"], bob=[6, 0.2], size=0.4)),
    ("aura_neon_rings", "aura", "Neon Rings", 800, "Rings of neon light around you", *aura("coin", 6, 8, 2, 0.03, ["FF3AC8", "3AF0FF"], spin=[5, 1], size=1.4)),
    ("aura_data_stream", "aura", "Data Stream", 850, "A spiral stream of data", *aura("helix", 12, 6, 8, 0.04, ["3AF0FF", "FFFFFF"], size=0.7)),
    ("aura_laser_grid", "aura", "Laser Grid", 700, "Red laser bars sweeping around you", *aura("flat", 8, 9, 4, 0.05, ["FF2A3A"], spin=[10, 1], size=1.2)),
    ("aura_glitch_blocks", "aura", "Glitch Blocks", 750, "Broken pixels jumping around you", *aura("cube", 10, 8, 8, 0.06, ["FF3AC8", "3AF0FF", "FFFFFF"], bob=[10, 0.3], size=0.8)),
    ("aura_holo_hex", "aura", "Holo Hex", 900, "Hexagon panels of hologram light", *aura("plus", 8, 9, 10, 0.02, ["3AF0FF", "B83AFF"], bob=[2, 0.06], size=1.2)),
    ("aura_plasma_orbs", "aura", "Plasma Orbs", 950, "Balls of plasma racing around you", *aura("comet", 4, 8, 12, 0.06, ["B83AFF", "FF3AC8"], bob=[4, 0.12], size=1.1)),
    # boots
    ("boots_mag_lev", "boots", "Mag-Lev Boots", 950, "Boots floating on a magnetic glow", gear_boots(top=8, sw=0, sole_sw=4, extra=lambda m: m.anim("pulse", [0.6, 1.0, 0.4], m.cube((-2.6, -0.2, -2.6), (5.2, 0.4, 5.2), pivot=(0, 12.6, 0), sw=4, glow=True, name="field"))), pal("2A2A36", "3A3A46") + _g("3AF0FF")),
    ("boots_neon_runners", "boots", "Neon Runners", 650, "Running shoes with glowing soles", gear_boots(top=9, sw=0, sole_sw=4, extra=lambda m: m.box(-2.4, 9.8, -2.45, 4.8, 0.4, 0.2, sw=4, glow=True)), pal("1E1E26", "3A3A46") + _g("FF3AC8")),
    ("boots_cyber_greaves", "boots", "Cyber Greaves", 850, "Armoured boots with light strips", gear_boots(top=6, sw=0, sole_sw=2, toe=0.4, extra=lambda m: [m.box(ex * 2.5 - 0.2, 7, -1, 0.4, 4, 0.4, sw=4, glow=True) for ex in (-1, 1)]), pal("D8DCE4", "5A5A6A") + _g("3AC8FF")),
    ("boots_glitch_trail", "boots", "Glitch Trail", 750, "Boots that leave broken pixels behind", gear_boots(top=8, sw=0, sole_sw=2, n=8, trail_sw=4, size=0.8, spread=2), pal("1E1E26", "3A3A46") + [("check", "FF3AC8", "3AF0FF")] * 2),
    ("boots_jet_skates", "boots", "Jet Skates", 1000, "Skates with little jet flames", gear_boots(top=8, sw=0, sole_sw=2, extra=lambda m: [m.box(-2, 12, -2.4, 4, 0.6, 4.8, sw=2), m.anim("pulse", [0.4, 1.0, 0.9], m.cube((-0.8, 0, -0.4), (1.6, 2, 0.8), pivot=(0, 11, 2.8), sw=4, glow=True, name="jet"))]), pal("D8DCE4", "3A3A46") + _g("FF8A2A")),
    ("boots_holo_steps", "boots", "Holo Steps", 800, "See-through boots of hologram light", gear_boots(top=8, sw=0, sole_sw=2, n=5, trail_sw=2, size=0.6), [("clear", "7AF0FF", 160)] * 2 + _g("3AF0FF")),
    # face
    ("face_cyber_visor", "face", "Scan Visor", 800, "A wide visor with a scanning light", mask("""
111111111
122222221
111111111
""", glow="2", y=-4.4, depth=0.6), pal("000000", "2A2A36") + _g("3AF0FF")),
    ("face_hud_glasses", "face", "HUD Glasses", 650, "See-through glasses showing a little display", mask("""
000000000
011100111
012100121
011100111
""", glow="2", y=-4.4, depth=0.3), [("noise", "2A2A36"), ("noise", "2A2A36"), ("clear", "7AF0FF", 120), ("clear", "7AF0FF", 120)] + _g("6AFF4A")),
    ("face_led_mask", "face", "LED Mask", 900, "A face mask with a glowing pixel smile", mask("""
000000000
000000000
010000010
001111100
000000000
""", glow="1", y=-1.2, depth=0.5), pal("1E1E26") + _g("FF3AC8")),
    ("face_scanner", "face", "Scanner", 550, "A red scanning lens over one eye", glasses(lens=(2.6, 1.6), lens_sw=4, frame_sw=0, y=-5.2), pal("3A3A46", "3A3A46") + _g("FF2A3A")),
    ("face_cyber_jaw", "face", "Cyber Jaw", 750, "A metal jaw plate with vents", mask("""
000000000
010101010
000000000
.0000000.
""", y=-0.6, depth=0.6), pal("8A8A9A", "2A2A36")),
    ("face_neon_shades", "face", "Neon Shades", 600, "Sunglasses with neon edges", glasses(lens=(3.4, 2), lens_sw=2, frame_sw=0, y=-5.2), _g("FF3AC8") + pal("1A1A22")),
    ("face_data_monocle", "face", "Data Monocle", 500, "A glowing monocle full of numbers", mask("""
.000.
01110
01110
.000.
""", glow="1", y=-4.6, depth=0.3, px=0.8, extra=lambda m: m.box(4.1, -5, -4.4, 0.4, 0.4, 3, sw=0)), pal("C8CCD4") + _g("6AFF4A")),
]


# ================================================================ WILD NATURE

def _hat_flower_crown():
    m = M("head")
    m.box(-4.7, -8.4, -4.7, 9.4, 0.8, 9.4, sw=0)
    for i in range(10):
        a = i / 10 * math.tau
        x, z = math.cos(a) * 4.7, math.sin(a) * 4.7
        m.cube((-0.8, -0.8, -0.8), (1.6, 1.6, 1.6), pivot=(x, -8.6, z), rot=(0, 45, 0), sw=2 + 2 * (i % 3))
    return m


def _hat_bird_nest():
    m = M("head")
    m.box(-3.6, -9.6, -3.6, 7.2, 1.6, 7.2, sw=0, inflate=0.3)
    b = _e(m, "bird", (0, -9.6, 0))
    m.cube((-1.2, -2.4, -1.4), (2.4, 2.4, 2.8), parent=b, sw=2)
    m.cube((-0.9, -3.8, -1.6), (1.8, 1.6, 1.8), parent=b, sw=2)
    m.cube((-0.3, -3.2, -2.4), (0.6, 0.4, 0.8), parent=b, sw=4)
    for ex in (-1, 1):
        m.cube((-0.2, -3.4, -1.7), (0.4, 0.4, 0.2), pivot=(ex * 0.5, 0, 0), parent=b, sw=6)
    m.anim("sway", [10, 0.2], b)
    return m


def _hat_beehive():
    m = M("head")
    for k, w in enumerate((6, 7, 6, 4.4)):
        m.box(-w / 2, -9.6 - k * 1.6, -w / 2, w, 1.6, w, sw=0 if k % 2 == 0 else 2)
    m.box(-0.8, -11, -3.6, 1.6, 1.6, 0.4, sw=6)
    b = _e(m, "bees", (0, -11, 0))
    for i in range(3):
        a = i / 3 * math.tau
        m.cube((-0.4, -0.4, -0.5), (0.8, 0.8, 1), pivot=(math.cos(a) * 5, i * 0.6, math.sin(a) * 5), parent=b, sw=4)
    m.anim("spin", [10, 1], b)
    m.anim("bob", [1, 0.25], b)
    return m


def _hat_mushroom_ring():
    m = M("head")
    for i in range(6):
        a = i / 6 * math.tau + 0.4
        x, z = math.cos(a) * 3.2, math.sin(a) * 3.2
        h = 1.4 + (i % 3) * 0.6
        m.cube((-0.3, -h, -0.3), (0.6, h, 0.6), pivot=(x, -8, z), sw=2)
        m.cube((-0.9, -0.7, -0.9), (1.8, 0.7, 1.8), pivot=(x, -8 - h, z), sw=0 if i % 2 else 4)
    return m


def _hat_cactus():
    m = M("head")
    m.box(-2.6, -9.6, -2.6, 5.2, 1.6, 5.2, sw=2)
    m.box(-1.2, -15, -1.2, 2.4, 5.4, 2.4, sw=0)
    for ex, y in ((-1, -12.4), (1, -13.4)):
        m.box(ex * 1.2 - (2 if ex < 0 else 0), y, -0.7, 2, 1.2, 1.4, sw=0)
        m.box(ex * 2.6 - 0.7, y - 2, -0.7, 1.4, 2.6, 1.4, sw=0)
    m.box(-0.6, -16, -0.6, 1.2, 1, 1.2, sw=4)
    return m


def _hat_palm_tree():
    m = M("head")
    m.box(-0.7, -14, -0.7, 1.4, 6, 1.4, sw=0)
    t = _e(m, "top", (0, -14, 0))
    for i in range(5):
        a = i / 5 * 360
        l = _e(m, f"l{i}", rot=(0, a, 0), parent=t)
        m.cube((0, -0.2, -0.7), (5, 0.4, 1.4), rot=(0, 0, 20), parent=l, sw=2)
    for x in (-0.8, 0.8):
        m.cube((-0.6, 0, -0.6), (1.2, 1.2, 1.2), pivot=(x, 0, 0.8), parent=t, sw=4)
    m.anim("sway", [6, 0.07], t)
    return m


def _pack_flower_pot():
    m = M("back")
    m.box(-2.6, 6, 0, 5.2, 5, 5.2, sw=0)
    m.box(-2.9, 5.4, -0.3, 5.8, 1.2, 5.8, sw=0)
    s = _e(m, "stem", (0, 5.4, 2.6))
    m.cube((-0.3, -8, -0.3), (0.6, 8, 0.6), parent=s, sw=2)
    for ex, y in ((-1, -3), (1, -5)):
        m.cube((0 if ex > 0 else -2, -0.3, -0.6), (2, 0.6, 1.2), pivot=(0, y, 0), rot=(0, 0, ex * -20), parent=s, sw=2)
    px_art(m, """
.1.
121
.1.
""", 0, -9, -0.3, px=1.2, depth=0.6, parent=s)
    m.anim("sway", [7, 0.09], s)
    return m


def _pack_beehive():
    m = M("back")
    for k, w in enumerate((5, 6.6, 7.2, 6.6, 5)):
        m.box(-w / 2, 1 + k * 2, 2.5 - w / 2 + 0.5, w, 2, w, sw=0 if k % 2 == 0 else 2)
    m.box(-0.8, 6, -0.2, 1.6, 1.6, 0.4, sw=6)
    b = _e(m, "bees", (0, 5, 3))
    for i in range(4):
        a = i / 4 * math.tau
        m.cube((-0.35, -0.35, -0.45), (0.7, 0.7, 0.9), pivot=(math.cos(a) * 6, math.sin(a * 2), math.sin(a) * 6), parent=b, sw=4)
    m.anim("spin", [8, 1], b)
    return m


def _pack_fishing_rod():
    def head(m, r, top):
        line = m.cube((-0.1, 0, -0.1), (0.2, 7, 0.2), pivot=(0, top, 0), rot=(0, 0, -155), parent=r, sw=2, name="line")
        m.cube((-0.6, 6.6, -0.6), (1.2, 1.4, 1.2), parent=line, sw=4)
        m.anim("sway", [8, 0.1], line)
    m = stick_pack(length=18, rot=-30, head=head, sw=0)()
    m.box(-1, 6, -0.6 + 1.2, 2, 2, 1.2, sw=6)
    return m


def _pack_sapling():
    m = M("back")
    m.box(-2, 7, 0, 4, 4, 4, sw=2)
    m.box(-0.5, -1, 1.5, 1, 8, 1, sw=0)
    t = _e(m, "crown", (0, -1, 2))
    for x, y, z, w in ((-2.4, -1, -2, 4), (0, -3, -1.6, 4.4), (1.6, -0.6, -1.4, 3.2)):
        m.cube((x - w / 2, y - w / 2, z), (w, w, w), parent=t, sw=4)
    m.anim("sway", [5, 0.08], t)
    return m


def _pack_shell():
    m = M("back")
    for k in range(4):
        w = 9 - k * 1.8
        m.box(-w / 2, 1 + k * 1.2, k * 1.4, w, 10 - k * 2.2, 1.4, sw=0 if k % 2 == 0 else 2)
    m.box(-1, 4, 5.6, 2, 2, 0.4, sw=4)
    return m


def _pet_snail():
    m = M("shoulder")
    m.box(-1.4, 1, -3.4, 2.8, 1.6, 6.4, sw=0)
    for k, w in enumerate((5, 3.6, 2.2)):
        m.cube((-1.3, -w / 2, -w / 2), (2.6, w, w), pivot=(0, -0.6 - k * 0.6, 1 - k * 0.3), sw=2 if k % 2 == 0 else 4)
    for ex in (-1, 1):
        e = m.cube((-0.15, -2, -0.15), (0.3, 2, 0.3), pivot=(ex * 0.6, 1, -3), rot=(-20, 0, ex * 10), sw=0, name=f"e{ex}")
        m.cube((-0.3, -2.4, -0.3), (0.6, 0.6, 0.6), parent=e, sw=6)
        m.anim("sway", [ex * 10, 0.12], e)
    m.anim("bob", [0.5, 0.06])
    m.anim("follow", [6])
    return m


def _pet_toucan():
    m = critter(body=(3.6, 4.4, 3.6), head=(3, 3, 3), legs=False, wings="bird", tail="thin")()
    m.cube((-0.9, -0.9, -3.2), (1.8, 1.8, 3.2), pivot=(0, 0.2, -1.5), parent="head", sw=4)
    return m


def _pet_chameleon():
    m = critter(body=(3.6, 3.4, 6), head=(3, 2.8, 3), tail="thin", legs=True)()
    for ex in (-1, 1):
        m.cube((-0.6, -0.6, -0.6), (1.2, 1.2, 1.2), pivot=(ex * 1.5, -0.6, -0.6), parent="head", sw=6)
    return m


NATURE = [
    # hats
    ("hat_flower_crown", "hat", "Flower Crown", 500, "A ring of bright spring flowers", _hat_flower_crown, pal("4A8A3A", "FF8AC8", "FFE04A", "8AC8FF")),
    ("hat_bird_nest", "hat", "Bird Nest", 650, "A nest with a little bird looking around", _hat_bird_nest, pal("8A6A3A", "3A8AFF", "FFB43A", "1A1A1A")),
    ("hat_deer_antlers", "hat", "Deer Antlers", 700, "Branching antlers of a forest stag", ears("antler", sw=0, inner_sw=2), pal("A8865A", "C8A878")),
    ("hat_leaf_crown", "hat", "Leaf Crown", 450, "A crown of green leaves", crown(points=5, height=2, band=1.2, sw=0, gem_sw=2, glow_gems=False, tip_sw=0), pal("4A9A3A", "C83A2A")),
    ("hat_beehive", "hat", "Beehive Hat", 750, "A beehive with bees buzzing around you", _hat_beehive, pal("E8B43A", "C8902A", "FFE04A", "3A2A1A")),
    ("hat_mushroom_ring", "hat", "Fairy Ring", 550, "Little mushrooms growing on your head", _hat_mushroom_ring, pal("D8202A", "F4E8D0", "C8902A")),
    ("hat_fox_ears", "hat", "Fox Ears", 450, "Orange fox ears with white tufts", ears("wolf", sw=0, inner_sw=2), pal("E8742A", "F6F2F2")),
    ("hat_owl_perch", "hat", "Owl Perch", 800, "A sleepy owl sitting on your head",
     floater("""
1....1
.1111.
120021
111111
.1331.
..11..
""", spin=0, px=0.9, y=-12.5, depth=2.4), pal("F6F6F6", "8A6A4A", "FFE04A", "E8B43A")),
    ("hat_cactus", "hat", "Cactus", 500, "A potted cactus with a little flower", _hat_cactus, pal("4EA84A", "C8702A", "FF8AC8")),
    ("hat_palm_tree", "hat", "Palm Tree", 650, "A tiny palm tree with coconuts", _hat_palm_tree, pal("8A6A3A", "4EA84A", "6A4A2A")),
    # back
    ("wings_hummingbird", "back", "Hummingbird Wings", 700, "Tiny green wings that beat very fast", wings(wing_insect, upper_sw=0, lower_sw=2, size=(4, 7), lower=(3, 4), speed=(0.6, 0.8), flap=40), pal("2EB86A", "1A8A9A")),
    ("wings_eagle", "back", "Eagle Wings", 1000, "Wide brown wings of a mountain eagle", wings(wing_feather, base_sw=0, tip_sw=2, span=15, rows=5, flap=20), pal("5A3E26", "F2EEE4")),
    ("wings_leafy", "back", "Leafy Wings", 750, "Wings grown from big green leaves", wings(wing_leaf, leaf_sw=0, vein_sw=2, count=5), pal("4EA84A", "2E7A2E")),
    ("wings_dragonfly", "back", "Dragonfly Wings", 750, "Long see-through dragonfly wings", wings(wing_insect, upper_sw=0, lower_sw=2, size=(3, 10), lower=(3, 8), speed=(0.4, 0.6), flap=30), [("clear", "BFF6FF", 130)] * 2 + [("clear", "BFFFD8", 130)] * 2),
    ("wings_parrot", "back", "Parrot Wings", 850, "Bright red, blue and yellow feathers", wings(wing_feather, base_sw=0, tip_sw=2, span=12, rows=4, flap=26), [("stripes", "E8302A", "FFD24A")] * 2 + pal("3A8AFF")),
    ("wings_luna_moth", "back", "Luna Moth Wings", 900, "Pale green moth wings with eye spots", wings(wing_insect, upper_sw=0, lower_sw=2, size=(8, 8), lower=(6, 8)), [("dots", "BFF0B0", "8A6A3A")] * 2 + pal("A8E8A0")),
    ("pack_beehive", "back", "Beehive Pack", 700, "A beehive on your back with busy bees", _pack_beehive, pal("E8B43A", "C8902A", "FFE04A", "3A2A1A")),
    ("pack_flower_pot", "back", "Flower Pot", 550, "A potted flower peeking over your shoulder", _pack_flower_pot, pal("C8702A", "4EA84A", "FF8AC8")),
    ("pack_fishing_rod", "back", "Fishing Rod", 500, "A fishing rod with a bobber on the line", _pack_fishing_rod, pal("8A6A3A", "F2F2F2", "E8302A", "3A8AFF")),
    ("pack_sapling", "back", "Little Tree", 600, "A small tree growing out of a pot on your back", _pack_sapling, pal("8A6A3A", "C8702A", "4EA84A")),
    # pets
    ("pet_otter", "pet", "Otter", 750, "A playful otter holding a shell", critter(body=(4.4, 3.4, 6.4), head=(3.4, 3, 3.2), ears="round", tail="thin"), pal("8A5A3A", "D8B890", "6A4A2A", "1A1A1A")),
    ("pet_sloth", "pet", "Sloth", 700, "A very slow, very happy sloth", critter(body=(4.6, 4.6, 4.6), head=(3.6, 3.2, 3), bob=(0.4, 0.05)), pal("9A8A6A", "E8DCC0", "6A5A3A", "1A1A1A")),
    ("pet_toucan", "pet", "Toucan", 800, "A black toucan with a big orange beak", _pet_toucan, pal("1A1A1A", "F2F2F2", "FF8A1A", "3A8AFF")),
    ("pet_deer_fawn", "pet", "Fawn", 750, "A spotted baby deer", critter(body=(4.4, 4, 6), head=(3.2, 3.2, 3.6), ears="long", tail="puff"), [("dots", "B8763A", "F2EEE4")] * 2 + pal("D8A86A", "B8763A", "1A1A1A")),
    ("pet_squirrel", "pet", "Squirrel", 600, "A squirrel with a huge fluffy tail", critter(body=(3.6, 3.6, 4.4), head=(3, 3, 3), ears="tufts", tail="fluffy", bob=(1.2, 0.2)), pal("C86A2A", "F2E2C8", "C86A2A", "1A1A1A")),
    ("pet_snail", "pet", "Snail", 500, "A snail with a spiral shell", _pet_snail, pal("D8C8A0", "C87A3A", "8A4A2A", "1A1A1A")),
    ("pet_capybara", "pet", "Capybara", 850, "A calm capybara, friend to everyone", critter(body=(5.6, 4.4, 7), head=(3.8, 3.6, 4.4), ears="round", bob=(0.6, 0.06)), pal("A87A4A", "8A5A3A", "6A4A2A", "1A1A1A")),
    ("pet_chameleon", "pet", "Chameleon", 800, "A green lizard with rolling eyes", _pet_chameleon, pal("4EC84A", "2E8A3A", "4EC84A", "1A1A1A")),
    ("pet_polar_cub", "pet", "Polar Cub", 900, "A fluffy white polar bear cub", critter(body=(5, 4.4, 6), head=(3.8, 3.4, 3.8), ears="round"), pal("F6F6F6", "E0E4EA", "DADDE2", "1A1A1A")),
    ("pet_fennec", "pet", "Fennec Fox", 850, "A desert fox with giant ears", critter(body=(4, 3.4, 5), head=(3, 2.8, 3), ears="long", tail="fluffy"), pal("E8C890", "F6E8D0", "D8A060", "1A1A1A")),
    # auras
    ("aura_pollen", "aura", "Pollen", 450, "Yellow pollen drifting around you", *aura("cube", 16, 7, 8, 0.01, ["FFE04A", "FFF2A0"], bob=[8, 0.05], size=0.4, glow=False)),
    ("aura_rain_drops", "aura", "Rain Drops", 550, "A ring of falling rain drops", *aura("flat", 14, 8, 10, 0.01, ["7AC8FF"], bob=[10, 0.3], size=0.6)),
    ("aura_dandelion", "aura", "Dandelion Seeds", 600, "Fluffy seeds floating on the wind", *aura("plus", 10, 9, 8, 0.012, ["FFFFFF", "F2F2E0"], bob=[9, 0.04], spin=[2, 1], size=0.7, glow=False)),
    ("aura_snow_ring", "aura", "Snow Ring", 650, "Snowflakes circling slowly around you", *aura("plus", 12, 8, 8, 0.015, ["FFFFFF", "DFF4FF"], bob=[6, 0.05], size=0.8)),
    ("aura_sand_swirl", "aura", "Sand Swirl", 600, "A swirl of desert sand", *aura("helix", 16, 7, 6, 0.04, ["E8C890", "C8A060"], size=0.5, glow=False)),
    ("aura_lily_pads", "aura", "Lily Pads", 550, "Lily pads floating at your feet", *aura("coin", 6, 8, 1, 0.01, ["4EA84A", "FF8AC8"], size=1.5, glow=False)),
    ("aura_bird_flock", "aura", "Bird Flock", 750, "A small flock of birds flying around you", *aura("petal", 6, 10, 18, 0.03, ["6A6A7A"], bob=[2, 0.1], size=1, glow=False)),
    # boots
    ("boots_moss", "boots", "Mossy Boots", 450, "Old boots covered in soft moss", gear_boots(top=8, sw=0, sole_sw=2, inflate=0.5), [("noise", "4E8A3A")] * 2 + pal("6A4A2A")),
    ("boots_vine", "boots", "Vine Boots", 550, "Boots wrapped in green vines", gear_boots(top=6, sw=0, sole_sw=2, extra=lambda m: [m.cube((-2.7, -0.3, -2.7), (5.4, 0.6, 5.4), pivot=(0, y, 0), rot=(0, 20 * k, 6), sw=4) for k, y in enumerate((7, 9, 11))]), pal("6A4A2A", "3A2A1A", "4EA84A")),
    ("boots_paw_prints", "boots", "Pawprint Boots", 600, "Boots that leave paw prints behind", gear_boots(top=8, sw=0, sole_sw=2, n=6, trail_sw=4, glow=False, size=0.9, rise=0.5), pal("8A5A3A", "6A4A2A", "4A3020")),
    ("boots_sand_dunes", "boots", "Dune Walkers", 600, "Desert boots that kick up sand", gear_boots(top=7, sw=0, sole_sw=2, n=7, trail_sw=4, glow=False, size=0.5, spread=2.2), pal("D8B07A", "8A6A3A", "E8C890")),
    ("boots_wide_snowshoes", "boots", "Trail Snowshoes", 550, "Wide snowshoes for deep snow", gear_boots(top=7, sw=0, sole_sw=2, extra=lambda m: m.box(-3.4, 12, -4, 6.8, 0.4, 8, sw=4)), pal("3A6ABA", "F2F2F2", "8A6A3A")),
    ("boots_lily", "boots", "Lily Boots", 500, "Green boots with lily flowers", gear_boots(top=8, sw=0, sole_sw=2, extra=lambda m: [m.cube((-0.8, -0.8, -0.8), (1.6, 1.6, 1.6), pivot=(ex * 2.2, 8, -1.6), rot=(0, 45, 0), sw=4) for ex in (-1, 1)]), pal("4EA84A", "2E7A2E", "FF8AC8")),
    # face
    ("face_leaf_mask", "face", "Leaf Mask", 550, "A mask woven from green leaves", mask("""
..00000..
.0000000.
001000100
.0000000.
""", y=-4.4), pal("4EA84A", "1A1A1A")),
    ("face_tribal_paint", "face", "War Paint", 400, "Bold stripes of face paint", mask("""
1.......1
1.......1
.........
1.......1
""", y=-3, depth=0.1, z=-4.62), pal("000000", "E8302A")),
    ("face_flower_tuck", "face", "Ear Flower", 350, "A big flower tucked behind your ear", mask("""
.1.
121
.1.
""", y=-5, px=1.1, z=-4.4, depth=1, extra=lambda m: None), pal("000000", "FF8AC8", "FFE04A")),
    ("face_safari_shades", "face", "Safari Shades", 450, "Round sunglasses for the savanna", glasses(lens=(3, 2.4), lens_sw=2, frame_sw=0, y=-5.2), pal("8A6A3A") + [("grad", "3A2A1A", "8A6A3A")] * 2),
    ("face_beak", "face", "Bird Beak", 400, "A bright orange bird beak", mask("""
11111
.111.
..1..
""", y=-2.6, depth=1.6, z=-6.2), pal("000000", "FF9A1A")),
    ("face_snout", "face", "Bear Snout", 400, "A round bear nose and snout", mask("""
.000.
01110
00000
""", y=-2.4, depth=1, z=-5.4), pal("C89A6A", "1A1A1A")),
    ("face_butterfly_mask", "face", "Butterfly Mask", 650, "A mask shaped like butterfly wings", mask("""
00.....00
0110.0110
0121.1210
.000.000.
""", y=-4.4), pal("3A8AFF", "1A1A40", "FFE04A")),
]


# ================================================================ SWEET PARTY

def _hat_cake():
    m = M("head")
    m.box(-4.6, -10, -4.6, 9.2, 2, 9.2, sw=0)
    m.box(-4.7, -10.4, -4.7, 9.4, 0.6, 9.4, sw=2)
    m.box(-3.2, -12, -3.2, 6.4, 1.6, 6.4, sw=0)
    m.box(-3.3, -12.3, -3.3, 6.6, 0.5, 6.6, sw=2)
    for i, (x, z) in enumerate(((-1.6, -1.6), (1.6, -1.6), (0, 1.6))):
        m.box(x - 0.3, -14, z - 0.3, 0.6, 1.8, 0.6, sw=4)
        f = m.cube((-0.3, -0.8, -0.3), (0.6, 0.8, 0.6), pivot=(x, -14, z), sw=6, glow=True, name=f"f{i}")
        m.anim("pulse", [0.6, 1.0, 0.5 + i * 0.13], f)
    return m


def _hat_ice_cream():
    m = M("head")
    for k, w in enumerate((5, 4, 3, 2)):
        m.box(-w / 2, -9.2 - k * 1.4, -w / 2, w, 1.4, w, sw=0)
    m.box(-3.6, -14.6, -3.6, 7.2, 3, 7.2, sw=2, inflate=0.2)
    m.box(-2.6, -16.4, -2.6, 5.2, 1.8, 5.2, sw=4)
    m.box(-0.7, -17.6, -0.7, 1.4, 1.4, 1.4, sw=6)
    return m


def _hat_disco_ball():
    m = M("head")
    m.box(-0.2, -11, -0.2, 0.4, 3, 0.4, sw=2)
    b = _e(m, "ball", (0, -13.6, 0))
    m.cube((-2.6, -2.6, -2.6), (5.2, 5.2, 5.2), parent=b, sw=0, glow=True)
    m.anim("spin", [3, 1], b)
    return m


def _hat_candy_horns():
    return horns(base=(1.4, 2), segs=3, curl=22, spread=2.8, z=-1, sw=0, tip_sw=2)()


def _hat_party_crown():
    return crown(points=3, height=3, band=2, sw=0, gem_sw=2, tip_sw=0)()


def _pack_boombox():
    m = M("back")
    m.box(-4.4, 2, 0, 8.8, 6, 3, sw=0)
    m.box(-3, 0.4, 1, 6, 0.6, 1, sw=2)
    for ex in (-1, 1):
        s = m.cube((-1.6, -1.6, -0.2), (3.2, 3.2, 0.4), pivot=(ex * 2.2, 5, 3.1), sw=4, glow=True, name=f"s{ex}")
        m.anim("pulse", [0.7, 1.0, 0.5], s)
    return m


def _pack_pinata():
    m = M("back")
    p = _e(m, "pinata", (0, 0, 2.5))
    m.cube((-2.5, 3, -2), (5, 3.4, 4), parent=p, sw=0)
    m.cube((-1.6, 0, -2.4), (2.4, 3.6, 2), parent=p, sw=2)
    for ex in (-1, 1):
        for z in (-1, 1):
            m.cube((-0.5, 6.4, -0.5), (1, 2.6, 1), pivot=(ex * 1.6, 0, z * 1.2), parent=p, sw=4)
    m.cube((-0.4, -1.4, -2.2), (0.8, 1.6, 0.8), parent=p, sw=6)
    m.anim("sway", [8, 0.12], p)
    return m


def _pack_gift_tower():
    m = M("back")
    for k, (w, sw) in enumerate(((7, 0), (5.4, 2), (3.8, 4))):
        y = 11 - (k + 1) * 3.4 + 0.4
        m.box(-w / 2, y, 2 - w / 2 + 1, w, 3.2, w * 0.8, sw=sw)
        m.box(-0.4, y - 0.05, 2 - w / 2 + 0.95, 0.8, 3.3, w * 0.8 + 0.1, sw=6)
    return m


def _pack_soda_tank():
    m = M("back")
    for x in (-3.4, 0.4):
        m.box(x, 1, 0, 3, 10, 3, sw=0)
        m.box(x + 0.2, 1.5, 3, 2.6, 8, 0.2, sw=2)
        b = m.cube((-0.4, -0.4, -0.2), (0.8, 0.8, 0.4), pivot=(x + 1.5, 9, 3.3), sw=4, glow=True, name=f"b{int(x)}")
        m.anim("bob", [6, 0.2], b)
    m.box(-0.5, 0, 1, 1, 1.4, 1, sw=6)
    return m


def _pack_cotton_candy():
    m = M("back")
    m.box(-0.4, 4, 1.2, 0.8, 9, 0.8, sw=2)
    c = _e(m, "fluff", (0, 3, 1.6))
    for x, y, w in ((-1.8, -1, 4.4), (1.6, -1.4, 4), (0, -3.8, 4.8), (0, 0.6, 3.4)):
        m.cube((x - w / 2, y - w / 2, -w / 2), (w, w, w), parent=c, sw=0)
    m.anim("sway", [5, 0.1], c)
    return m


def _pet_ice_cream():
    m = M("shoulder")
    for k, w in enumerate((2.6, 2, 1.4)):
        m.box(-w / 2, 0.6 + k * 1.2, -w / 2, w, 1.2, w, sw=2)
    m.box(-2, -2.6, -2, 4, 3.4, 4, sw=0, inflate=0.1)
    m.box(-0.5, -3.6, -0.5, 1, 1, 1, sw=4)
    for ex in (-1, 1):
        m.box(ex * 0.8 - 0.3, -1.4, -2.15, 0.6, 0.6, 0.2, sw=6)
    m.anim("bob", [1.4, 0.2])
    m.anim("follow", [8])
    return m


def _pet_boba():
    m = M("shoulder")
    m.box(-2, -2.4, -2, 4, 5.4, 4, sw=0)
    m.box(-2.2, -2.8, -2.2, 4.4, 0.6, 4.4, sw=2)
    m.box(-0.3, -5.4, -0.3, 0.6, 3, 0.6, sw=4)
    for x, z in ((-1, -2.05), (0.8, -2.05), (0, -2.05)):
        m.box(x - 0.4, 1.6 - abs(x) * 0.6, z, 0.8, 0.8, 0.2, sw=6)
    for ex in (-1, 1):
        m.box(ex * 0.8 - 0.3, -1, -2.15, 0.6, 0.6, 0.2, sw=6)
    m.anim("bob", [1.4, 0.18])
    m.anim("follow", [8])
    return m


def _pet_balloon_dog():
    m = M("shoulder")
    for x, y, z, w, l in ((0, 0, 0, 1.8, 4.4), (0, -2, -2.6, 2, 2.6)):
        m.cube((-w / 2, -w / 2, -l / 2), (w, w, l), pivot=(x, y, z), sw=0, inflate=0.2)
    for ex in (-1, 1):
        m.cube((-0.6, 0, -0.6), (1.2, 2.6, 1.2), pivot=(ex * 0.9, 0.6, -1.6), sw=0, inflate=0.2)
        m.cube((-0.6, 0, -0.6), (1.2, 2.6, 1.2), pivot=(ex * 0.9, 0.6, 1.6), sw=0, inflate=0.2)
        m.cube((-0.5, -2, -0.5), (1, 2, 1), pivot=(ex * 0.8, -2.8, -2.4), sw=0, inflate=0.2)
    t = m.cube((-0.5, -2.6, -0.5), (1, 2.6, 1), pivot=(0, -0.4, 2.2), rot=(-30, 0, 0), sw=0, inflate=0.2, name="tail")
    m.anim("sway", [15, 0.3], t)
    m.anim("bob", [1, 0.12])
    m.anim("follow", [8])
    return m


SWEET = [
    # hats
    ("hat_cake", "hat", "Birthday Cake", 800, "A two-layer cake with flickering candles", _hat_cake, pal("F2E2C8", "FF8AC8", "8AC8FF") + _g("FFD24A")),
    ("hat_ice_cream", "hat", "Ice Cream Hat", 650, "An upside-down cone with three scoops", _hat_ice_cream, pal("D8A060", "FFB0D0", "8A5A3A", "FF3A4A")),
    ("hat_donut", "hat", "Floating Donut", 550, "A frosted donut floating above you",
     floater("""
.0000.
013310
02..20
013210
.0000.
""", px=0.9, glow=""), pal("D8A060", "FF8AC8", "8AC8FF", "FFE04A")),
    ("hat_party_crown", "hat", "Paper Crown", 400, "A paper crown from a party cracker", _hat_party_crown, pal("FFD24A", "FF3A4A")),
    ("hat_disco_ball", "hat", "Disco Ball", 900, "A mirror ball spinning over your head", _hat_disco_ball, [("check", "D8E2EC", "FFFFFF")] * 2 + pal("8A8A9A")),
    ("hat_candy_horns", "hat", "Candy Cane Horns", 600, "Striped candy canes sticking out of your head", _hat_candy_horns, [("stripes", "FF3A4A", "FFFFFF")] * 2 + pal("FF3A4A")),
    ("hat_lollipop", "hat", "Giant Lollipop", 500, "A swirly lollipop floating above you",
     floater("""
.0110.
011221
122100
012210
.0110.
..3...
..3...
""", px=0.8), pal("FF3A8A", "FFFFFF", "FFB0D0", "F2F2F2")),
    ("hat_cupcake_hat", "hat", "Cupcake Hat", 550, "A cupcake with a cherry on top", cone_hat(levels=3, base=7, height=4, sw=2, tip_sw=4, brim=None, bobble=True), pal("C88A5A", "FFB0D0", "FF3A4A")),
    ("hat_jelly_crown", "hat", "Jelly Crown", 700, "A wobbly crown made of jelly", crown(points=4, height=2.6, sw=0, gem_sw=2, tip_sw=0), [("clear", "FF6AB0", 190)] * 2 + _g("FFE04A")),
    ("hat_balloon_hat", "hat", "Balloon Hat", 650, "A balloon animal hat with a swirly top",
     floater("""
..00..
.0000.
..00..
.1..1.
11..11
""", spin=0, px=1, y=-12, depth=1.4), pal("FF3A4A", "3A8AFF")),
    # back
    ("wings_hard_candy", "back", "Sugar Glass Wings", 800, "Wings of see-through hard candy", wings(wing_insect, upper_sw=0, lower_sw=2, size=(7, 8), lower=(5, 6)), [("clear", "FF8AC8", 180)] * 2 + [("clear", "8AC8FF", 180)] * 2),
    ("wings_confetti", "back", "Confetti Wings", 850, "Wings made of party confetti", wings(wing_shards, sws=[0, 2, 4], count=7, length=10, glow=False), pal("FF3A8A", "FFD24A", "3AC8FF")),
    ("wings_gummy", "back", "Gummy Wings", 750, "Squishy wings made of gummy candy", wings(wing_membrane, bone_sw=0, skin_sw=2, span=12, claws=False), [("clear", "FF4A4A", 210)] * 2 + [("clear", "FFB43A", 190)] * 2),
    ("wings_ribbon", "back", "Ribbon Wings", 700, "Wings of long party ribbons", wings(wing_feather, base_sw=0, tip_sw=2, span=12, rows=3, flap=30), [("stripes", "FF8AC8", "FFFFFF")] * 2 + pal("FFD24A")),
    ("wings_bubble", "back", "Bubble Wings", 650, "Shimmering soap-bubble wings", wings(wing_cloud, cloud_sw=0, bolt_sw=2), [("clear", "DFF8FF", 120)] * 2 + [("clear", "FFC8F0", 140)] * 2),
    ("pack_boombox", "back", "Boombox", 850, "A boombox with speakers pumping to the beat", _pack_boombox, pal("2A2A36", "8A8A9A") + _g("FF3AC8")),
    ("pack_pinata", "back", "Pinata", 700, "A colourful donkey pinata", _pack_pinata, pal("FF3A8A", "FFD24A", "3AC8FF", "6AFF4A")),
    ("pack_gift_tower", "back", "Gift Tower", 650, "Three presents stacked on your back", _pack_gift_tower, pal("3A8AFF", "FF3A4A", "6AC84A", "FFD24A")),
    ("pack_soda_tank", "back", "Soda Tanks", 750, "Two fizzy soda tanks with rising bubbles", _pack_soda_tank, pal("FF3A4A", "F2F2F2") + _g("FFFFFF") + pal("8A8A9A")),
    ("pack_cotton_candy", "back", "Cotton Candy", 550, "A big cloud of pink cotton candy", _pack_cotton_candy, pal("FFB0D8", "F2E8D0")),
    # pets
    ("pet_gummy_bear", "pet", "Gummy Bear", 600, "A wobbly see-through gummy bear", critter(body=(4.4, 4.4, 3.6), head=(3.6, 3.2, 3), ears="round", bob=(1.4, 0.2)), [("clear", "FF4A4A", 200)] * 6 + pal("8A1A1A")),
    ("pet_donut_buddy", "pet", "Donut Buddy", 550, "A frosted donut with a happy face",
     floater("""
.0000.
013310
03..30
031130
.0000.
""", spin=0, attach="shoulder", px=0.8, depth=1.6), pal("D8A060", "FF8AC8", "8AC8FF", "FFFFFF")),
    ("pet_ice_cream", "pet", "Scoop", 600, "A strawberry ice cream with a cherry", _pet_ice_cream, pal("FFB0D0", "D8A060", "FF3A4A", "1A1A1A")),
    ("pet_marshmallow", "pet", "Marshmallow", 450, "A soft marshmallow that bounces", critter(body=(4, 4, 4), head=(0.01, 0.01, 0.01), legs=False, bob=(1.6, 0.25)), pal("FFF6F0", "FFF6F0", "FFF6F0", "1A1A1A")),
    ("pet_disco_ball", "pet", "Disco Buddy", 800, "A mini disco ball that spins and shines", orb_pet(r=1.8, eye=False, glow=True, sats=2), [("check", "D8E2EC", "FFFFFF")] * 2 + _g("FF3AC8")),
    ("pet_cookie", "pet", "Cookie", 450, "A chocolate chip cookie with a smile",
     floater("""
.0000.
010020
000000
020010
.0000.
""", spin=0, attach="shoulder", px=0.8, depth=1), pal("D8A060", "5A3A1A", "5A3A1A")),
    ("pet_balloon_dog", "pet", "Balloon Dog", 650, "A twisty balloon dog wagging its tail", _pet_balloon_dog, pal("FF3A8A")),
    ("pet_boba", "pet", "Boba Tea", 600, "A cup of bubble tea with a straw", _pet_boba, pal("E8C8A0", "FFB0D0", "FF3A8A", "2A1A1A")),
    ("pet_party_frog", "pet", "Party Frog", 650, "A frog in a tiny party hat", critter(body=(4.4, 3, 4.4), head=(3.6, 2.6, 3), legs=True, bob=(1.6, 0.25)), pal("4EC84A", "FFD24A", "4EC84A", "1A1A1A")),
    ("pet_jelly_slime", "pet", "Jelly Slime", 550, "A wobbly slime made of grape jelly", orb_pet(r=2, eye=True), [("clear", "B04AD8", 190)] * 2 + _g("FFFFFF") + pal("1A1A1A", "FFFFFF")),
    # auras
    ("aura_sprinkles", "aura", "Sprinkles", 450, "Rainbow sprinkles swirling around you", *aura("cube", 18, 7, 8, 0.03, ["FF3A8A", "FFD24A", "3AC8FF", "6AFF4A"], bob=[5, 0.1], size=0.4, glow=False)),
    ("aura_balloon_ring", "aura", "Balloon Ring", 650, "Party balloons floating around you", *aura("cube", 6, 9, 16, 0.012, ["FF3A4A", "3A8AFF", "FFD24A"], bob=[3, 0.06], size=1.6, glow=False)),
    ("aura_disco_lights", "aura", "Disco Lights", 850, "Coloured lights dancing around you", *aura("flat", 10, 8, 6, 0.05, ["FF3AC8", "3AF0FF", "FFD24A"], bob=[4, 0.2], size=1)),
    ("aura_party_poppers", "aura", "Party Poppers", 750, "Bursts of confetti shooting around you", *aura("comet", 6, 9, 12, 0.05, ["FFD24A", "FF3A8A"], bob=[5, 0.15], size=0.9)),
    ("aura_candy_orbit", "aura", "Candy Orbit", 600, "Wrapped sweets circling you", *aura("coin", 8, 8, 10, 0.02, ["FF3A4A", "6AFF4A", "FFD24A"], spin=[4, 1], size=1, glow=False)),
    ("aura_bubble_tea", "aura", "Tapioca Pearls", 500, "Bubble tea pearls bouncing around you", *aura("cube", 12, 7, 6, 0.02, ["6A4A3A", "9A6A4A"], bob=[4, 0.2], size=0.7, glow=False)),
    ("aura_streamers", "aura", "Streamers", 700, "Party streamers twirling around you", *aura("helix", 10, 8, 8, 0.03, ["FF8AC8", "8AC8FF"], size=0.8)),
    # boots
    ("boots_platform", "boots", "Platform Boots", 650, "Tall platform boots with glitter soles", gear_boots(top=7, sw=0, sole_sw=2, extra=lambda m: m.box(-2.4, 12, -2.4, 4.8, 2, 4.8, sw=4)), pal("FF3A8A", "FFFFFF") + [("sparkle", "B83AFF", "FFFFFF")] * 2),
    ("boots_glitter", "boots", "Glitter Boots", 600, "Boots that leave a trail of glitter", gear_boots(top=8, sw=0, sole_sw=2, n=7, trail_sw=4, size=0.4), [("sparkle", "FFB0D8", "FFFFFF")] * 2 + pal("FF8AC8") + _g("FFFFFF")),
    ("boots_candy_stripe", "boots", "Candy Stripes", 500, "Boots striped like a candy cane", gear_boots(top=8, sw=0, sole_sw=2), [("stripes", "FF3A4A", "FFFFFF")] * 2 + pal("FF3A4A")),
    ("boots_dance_floor", "boots", "Dance Floor", 900, "Every step lights up like a dance floor", gear_boots(top=8, sw=0, sole_sw=2, extra=lambda m: m.anim("pulse", [0.2, 1.0, 0.6], m.cube((-3, -0.2, -3), (6, 0.4, 6), pivot=(0, 12.4, 0), sw=4, glow=True, name="floor"))), pal("2A2A36", "8A8A9A") + [("check", "FF3AC8", "3AF0FF")] * 2),
    ("boots_jelly", "boots", "Jelly Boots", 550, "See-through jelly boots", gear_boots(top=8, sw=0, sole_sw=2, inflate=0.5), [("clear", "6AE8B0", 190)] * 2 + pal("FFFFFF")),
    ("boots_confetti_trail", "boots", "Confetti Trail", 700, "Boots that leave confetti behind", gear_boots(top=8, sw=0, sole_sw=2, n=8, trail_sw=4, glow=False, size=0.6, spread=2), pal("F2F2F2", "FF3A8A") + [("check", "FFD24A", "3AC8FF")] * 2),
    # face
    ("face_party_glasses", "face", "Party Glasses", 450, "Big star-shaped party glasses", glasses(lens=(3, 3), lens_sw=2, frame_sw=0, y=-5.2, shape="star"), pal("FFD24A") + [("clear", "FF8AC8", 120)] * 2),
    ("face_lolly", "face", "Lollipop", 400, "A lollipop stick in your mouth", mask("""
.11.
1221
1221
.11.
..0.
..0.
""", y=-1.6, z=-5.6, px=0.7, depth=0.5), pal("F2F2F2", "FF3A8A", "FFFFFF")),
    ("face_icing_stache", "face", "Frosting Moustache", 350, "A moustache of pink frosting", mask("""
.111.111.
11111111.
""", y=-2.4, depth=0.6), pal("000000", "FFB0D0")),
    ("face_kazoo", "face", "Party Blower", 500, "A party horn that unrolls and rolls up",
     lambda: _kazoo(), pal("FF3A8A", "FFD24A")),
    ("face_glitter_cheeks", "face", "Glitter Cheeks", 400, "Sparkly glitter on your cheeks", mask("""
11.....11
11.....11
""", glow="1", y=-2.6, depth=0.1, z=-4.62), pal("000000") + _g("FFD2F0")),
    ("face_disco_visor", "face", "Disco Visor", 750, "A shimmering visor in rainbow colours", mask("""
111111111
122222221
111111111
""", glow="2", y=-4.6, depth=0.5), pal("000000") + [("sparkle", "B83AFF", "FFFFFF")] * 2 + [("check", "FF3AC8", "3AF0FF")] * 2),
    ("face_sprinkle_dots", "face", "Sprinkle Freckles", 350, "Rainbow sprinkles for freckles", mask("""
1.2...3.1
.3.....2.
""", y=-2.6, depth=0.1, z=-4.62), pal("000000", "FF3A8A", "3AC8FF", "FFD24A")),
]


def _kazoo():
    m = M("head")
    m.box(-0.4, -2.6, -6.2, 0.8, 0.8, 1.8, sw=0)
    h = m.cube((-0.6, -0.6, -4), (1.2, 1.2, 4), pivot=(0, -2.2, -6.2), sw=2, name="horn")
    m.anim("pulse", [0.3, 1.0, 0.4], h)
    return m


COLLECTIONS = {
    "mythic": ("Mythic Realms", ("runic", "elven", "draconic"), MYTHIC),
    "neon": ("Neon Future", ("neon", "chrome", "glitch"), NEON),
    "nature": ("Wild Nature", ("jungle", "desert", "arctic"), NATURE),
    "sweet": ("Sweet Party", ("bubblegum", "lemon", "mint"), SWEET),
}

for _key, (_title, _themes, _items) in COLLECTIONS.items():
    for _id, _slot, _name, _price, _desc, _b, _t in _items:
        item(_id, _b, _t)
