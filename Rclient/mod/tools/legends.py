"""1.0.46: the Legends collection, 100 new shapes. Loaded by gen_cosmetics.py (exec'd into its namespace so the
builders land in the same BUILD/TEX tables): python gen_cosmetics.py"""
# names used below come from gen_cosmetics: M, math, item, pal, wings, wing_*, critter, brim_hat, cone_hat,
# glasses, orbit_aura, boot_shell, trail


def _root(m, y=-8, name="hat", rot=(0, 0, 0)):
    return m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, y, 0), rot=rot, sw=0, name=name)


# ---------------------------------------------------------------- hats

def _hat_viking():
    m = M("head")
    m.box(-4.6, -9, -4.6, 9.2, 3, 9.2, sw=0, inflate=0.1)
    m.box(-3.6, -10.4, -3.6, 7.2, 1.4, 7.2, sw=0)
    m.box(-4.7, -6.6, -4.7, 9.4, 1, 9.4, sw=2)
    m.box(-0.6, -10.6, -4.9, 1.2, 4.8, 0.6, sw=2)
    for ex in (-1, 1):
        h = m.cube((-1.2, -1, -0.9), (2.4, 2, 1.8), pivot=(ex * 4.6, -8, 0), rot=(0, 0, ex * -20), sw=4)
        m.cube((-0.7, -3.2, -0.7), (1.4, 3.2, 1.4), pivot=(ex * 1.2, -0.6, 0), rot=(0, 0, ex * 25), parent=h, sw=4)
    return m


def _hat_pharaoh():
    m = M("head")
    m.box(-4.6, -9, -4.6, 9.2, 2.4, 9.2, sw=0, inflate=0.1)
    for ex in (-1, 1):
        m.box(ex * 4.3 - 0.5, -7, -3, 1, 8, 5, sw=0)
        for y in range(-6, 1, 2):
            m.box(ex * 4.35 - 0.55, y, -3.05, 1.1, 0.8, 5.1, sw=2)
    m.box(-0.8, -11, -4.9, 1.6, 2.4, 1, sw=4, glow=True)
    m.box(-4.7, -7, -4.7, 9.4, 0.8, 9.4, sw=2)
    return m


def _hat_samurai():
    m = M("head")
    m.box(-4.8, -9.2, -4.8, 9.6, 3, 9.6, sw=0, inflate=0.1)
    m.box(-5.6, -6.6, -2, 11.2, 0.8, 6.8, sw=0)
    for ex in (-1, 1):
        m.cube((-0.4, -4.5, -0.3), (0.8, 4.5, 0.6), pivot=(ex * 1.2, -9, -4.9), rot=(0, 0, ex * 32), sw=2, glow=True)
    m.box(-1, -10.2, -5.1, 2, 2, 0.6, sw=4)
    return m


def _hat_graduation():
    m = M("head")
    m.box(-4.5, -9.6, -4.5, 9, 2.6, 9, sw=0, inflate=0.1)
    root = _root(m, -9.6, rot=(0, 45, 0))
    m.cube((-6, -0.6, -6), (12, 0.6, 12), parent=root, sw=0)
    m.cube((-0.6, -1.2, -0.6), (1.2, 0.6, 1.2), parent=root, sw=2)
    t = m.cube((-0.2, 0, -0.2), (0.4, 4, 0.4), pivot=(5.8, -0.3, 0), parent=root, sw=2, name="tassel")
    m.cube((-0.5, 3.6, -0.5), (1, 1.6, 1), parent=t, sw=2)
    m.anim("sway", [14, 0.12], t)
    return m


def _hat_propeller():
    m = M("head")
    for k, w in enumerate((9.2, 8.2, 6.6)):
        m.box(-w / 2, -9 - k * 1.2, -w / 2, w, 1.4, w, sw=0 if k % 2 == 0 else 2)
    m.box(-0.4, -12.6, -0.4, 0.8, 1.6, 0.8, sw=4)
    p = m.cube((-4.5, -0.3, -0.7), (9, 0.4, 1.4), pivot=(0, -12.8, 0), sw=6, name="prop")
    m.cube((-0.7, -0.3, -4.5), (1.4, 0.4, 9), parent=p, sw=4)
    m.anim("spin", [20, 1], p)
    return m


def _hat_halo():
    m = M("head")
    root = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -11, 0), sw=0, name="halo")
    for i in range(12):
        a = i / 12 * math.tau
        m.cube((-0.9, -0.4, -0.5), (1.8, 0.8, 1), pivot=(math.cos(a) * 4, 0, math.sin(a) * 4),
               rot=(0, -math.degrees(a) + 90, 0), parent=root, sw=0, glow=True)
    m.anim("bob", [0.6, 0.08], "halo")
    m.anim("spin", [1.5, 1], "halo")
    return m


def _hat_devil_horns():
    m = M("head")
    for ex in (-1, 1):
        h = m.cube((-0.9, -1.8, -0.9), (1.8, 1.8, 1.8), pivot=(ex * 2.6, -8, -1.5), rot=(0, 0, ex * 18), sw=0)
        h2 = m.cube((-0.65, -1.6, -0.65), (1.3, 1.6, 1.3), pivot=(0, -1.6, 0), rot=(0, 0, ex * 18), parent=h, sw=0)
        m.cube((-0.35, -1.2, -0.35), (0.7, 1.2, 0.7), pivot=(0, -1.5, 0), rot=(0, 0, ex * 20), parent=h2, sw=2, glow=True)
    return m


def _hat_top_hat():
    gem = lambda m, r, h: m.cube((2.6, -2.6, -3.9), (1.6, 1.6, 0.4), parent=r, sw=4, glow=True)
    return brim_hat(brim=(11, 0.6, 11), crown=(7.6, 7, 7.6), band_sw=2, extras=[gem])()


def _hat_sombrero():
    def extras(m, r, h):
        m.cube((-9, -0.4, -9), (18, 0.4, 18), pivot=(0, 0.2, 0), parent=r, sw=0)
        for i in range(8):
            a = i / 8 * math.tau
            m.cube((-0.4, -0.5, -0.4), (0.8, 0.5, 0.8), pivot=(math.cos(a) * 8.4, -0.4, math.sin(a) * 8.4), parent=r, sw=4)
    return brim_hat(brim=(13, 0.6, 13), crown=(6, 5, 6), band_sw=2, extras=[extras])()


def _hat_bunny_ears():
    m = M("head")
    m.box(-4.6, -8.4, -1.4, 9.2, 0.8, 2, sw=2)
    for ex in (-1, 1):
        e = m.cube((-1, -6, -0.6), (2, 6, 1.2), pivot=(ex * 1.8, -8.4, -0.4), rot=(-8, 0, ex * 12), sw=0, name=f"e{ex}")
        m.cube((-0.5, -5, -0.1), (1, 5, 0.3), pivot=(0, -0.4, -0.65), parent=e, sw=4)
        m.anim("sway", [ex * 8, 0.09 + (0.02 if ex > 0 else 0)], e)
    return m


def _hat_cat_ears():
    m = M("head")
    m.box(-4.6, -8.4, -1.4, 9.2, 0.8, 2, sw=2)
    for ex in (-1, 1):
        e = m.cube((-1.5, -2.6, -0.6), (3, 2.6, 1.2), pivot=(ex * 2.6, -8.4, -0.4), rot=(0, 0, ex * 14), sw=0, name=f"e{ex}")
        m.cube((-0.8, -1.8, -0.1), (1.6, 1.6, 0.3), pivot=(0, -0.2, -0.65), parent=e, sw=4)
        m.anim("sway", [ex * 5, 0.11], e)
    return m


def _hat_headphones():
    m = M("head")
    m.box(-4.4, -9.4, -1, 8.8, 1, 2, sw=0)
    for ex in (-1, 1):
        m.box(ex * 4.4 - 0.5, -8.8, -1, 1, 4.8, 2, sw=0)
        m.box(ex * 4.6 - 1.1, -5, -2, 2.2, 3.6, 4, sw=2)
        led = m.cube((-0.3, -0.6, -0.6), (0.6, 1.2, 1.2), pivot=(ex * 5.75, -3.2, 0), sw=4, glow=True)
        m.anim("pulse", [0.6, 1.0, 0.25], led)
    return m


def _hat_miner():
    m = M("head")
    m.box(-4.7, -9.2, -4.7, 9.4, 3, 9.4, sw=0, inflate=0.15)
    m.box(-5.2, -6.6, -5.6, 10.4, 0.6, 2.4, sw=0)
    m.box(-1.4, -8.8, -5.4, 2.8, 2.4, 1, sw=2)
    lamp = m.cube((-1, -0.9, -0.3), (2, 1.8, 0.6), pivot=(0, -7.6, -5.8), sw=4, glow=True)
    m.anim("pulse", [0.85, 1.0, 0.1], lamp)
    return m


def _hat_straw():
    flower = lambda m, r, h: m.cube((-1.4, -1.4, -0.3), (2.8, 2.8, 0.6), pivot=(3.2, -1.6, -3.4), rot=(0, 0, 20), parent=r, sw=4)
    return brim_hat(brim=(12, 0.6, 12), crown=(7.4, 3.2, 7.4), band_sw=2, extras=[flower])()


def _hat_wizard():
    m = cone_hat(levels=7, base=9, height=14, sw=0, tip_sw=0, brim=13, droop=-14)()
    for i, (x, y, z) in enumerate(((2, -9.5, -3), (-2.4, -11, -2.6), (0.6, -13, -2))):
        s = m.cube((-0.5, -0.5, -0.1), (1, 1, 0.2), pivot=(x, y, z), sw=4, glow=True, name=f"star{i}")
        m.anim("pulse", [0.5, 1.0, 0.2 + i * 0.07], s)
    return m


def _hat_cloud():
    m = M("head")
    c = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -12, 0), sw=0, name="cloud")
    for x, y, w, h in ((-4, 0, 8, 2.4), (-2.6, -1.6, 5.2, 2), (-5, 0.6, 3, 1.6), (2.2, 0.4, 3, 1.8)):
        m.cube((x, y, -2.4), (w, h, 4.8), parent=c, sw=0)
    for i, x in enumerate((-2.5, 0, 2.5)):
        d = m.cube((-0.2, 0, -0.2), (0.4, 0.9, 0.4), pivot=(x, 3, 0), parent=c, sw=2, glow=True, name=f"drop{i}")
        m.anim("bob", [1.4, 0.3 + i * 0.07], d)
    m.anim("bob", [0.7, 0.06], c)
    return m


def _hat_antennae():
    m = M("head")
    m.box(-4.6, -8.4, -1.4, 9.2, 0.8, 2, sw=0)
    for ex in (-1, 1):
        a = m.cube((-0.25, -5, -0.25), (0.5, 5, 0.5), pivot=(ex * 1.8, -8.4, -0.4), rot=(0, 0, ex * 20), sw=0, name=f"a{ex}")
        m.cube((-0.8, -1.6, -0.8), (1.6, 1.6, 1.6), pivot=(0, -5, 0), parent=a, sw=2, glow=True)
        m.anim("sway", [ex * 10, 0.14], a)
    return m


def _hat_mohawk():
    m = M("head")
    for i, z in enumerate((-3.6, -1.8, 0, 1.8, 3.6)):
        h = 3.6 - abs(z) * 0.3
        m.cube((-0.7, -h, -0.8), (1.4, h, 1.6), pivot=(0, -8, z), rot=(-10 + i * 5, 0, 0), sw=0 if i % 2 == 0 else 2)
    return m


def _hat_lightbulb():
    m = M("head")
    b = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, -12.5, 0), sw=0, name="bulb")
    m.cube((-1.8, -3.6, -1.8), (3.6, 3.6, 3.6), parent=b, sw=0, glow=True, name="glass")
    m.cube((-1.1, 0, -1.1), (2.2, 1.6, 2.2), parent=b, sw=2)
    m.anim("bob", [0.8, 0.08], b)
    m.anim("pulse", [0.75, 1.0, 0.16], "glass")
    return m


def _hat_dino_spikes():
    m = M("head")
    for i, z in enumerate((-3.4, -1.4, 0.6, 2.6, 4.4)):
        s = 2.4 - abs(z - 0.6) * 0.25
        m.cube((-0.2, -s, -s / 2), (0.4, s, s), pivot=(0, -8, z), rot=(45, 0, 0), sw=0 if i % 2 == 0 else 2, inflate=0.6)
    return m


# ---------------------------------------------------------------- back

def _pack_skateboard():
    m = M("back")
    deck = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 6, 0.8), rot=(0, 0, 18), sw=0, name="deck")
    m.cube((-2.2, -6.5, -0.3), (4.4, 13, 0.6), parent=deck, sw=0)
    for y in (-4.4, 4.4):
        m.cube((-2.6, -0.6, 0.3), (5.2, 1.2, 0.8), pivot=(0, y, 0), parent=deck, sw=2)
        for x in (-2.4, 2.4):
            m.cube((-0.6, -0.6, 1.1), (1.2, 1.2, 1), pivot=(x, y, 0), parent=deck, sw=4)
    return m


def _pack_surfboard():
    m = M("back")
    b = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 5, 0.8), rot=(0, 0, -15), sw=0, name="board")
    m.cube((-2.6, -8, -0.4), (5.2, 16, 0.8), parent=b, sw=0)
    m.cube((-2.2, -9, -0.4), (4.4, 1, 0.8), parent=b, sw=0)
    m.cube((-0.6, -8, -0.45), (1.2, 16, 0.9), parent=b, sw=2)
    m.cube((-0.3, 5, 0.4), (0.6, 2, 1.6), parent=b, sw=4)
    return m


def _pack_shield():
    m = M("back")
    m.box(-4.5, 0.5, 0.2, 9, 9, 1, sw=0)
    m.box(-3.5, 9.5, 0.2, 7, 1.5, 1, sw=0)
    m.box(-2, 11, 0.2, 4, 1, 1, sw=0)
    m.box(-0.6, 0.5, 1.2, 1.2, 11.5, 0.3, sw=2)
    m.box(-4.5, 4.4, 1.2, 9, 1.2, 0.3, sw=2)
    m.box(-1.2, 3.8, 1.4, 2.4, 2.4, 0.4, sw=4, glow=True)
    return m


def _pack_teddy():
    m = M("back")
    m.box(-2.6, 4, 0, 5.2, 5.6, 3.6, sw=0)
    m.box(-2.2, 0, 0, 4.4, 4, 3.6, sw=0)
    m.box(-1, 1.6, -0.3, 2, 1.4, 0.4, sw=2)
    for ex in (-1, 1):
        m.box(ex * 2.2 - 0.8, -0.8, 1, 1.6, 1.6, 1.2, sw=0)
        a = m.cube((-0.8, 0, -0.8), (1.6, 3.4, 1.6), pivot=(ex * 2.8, 5, 1.2), rot=(0, 0, ex * -35), sw=0, name=f"arm{ex}")
        m.anim("sway", [ex * 8, 0.12], a)
        m.box(ex * 1.6 - 0.8, 9.4, 0.6, 1.6, 2.2, 2, sw=0)
        m.box(ex * 1 - 0.3, 1, -0.2, 0.6, 0.6, 0.3, sw=6)
    m.box(-2.7, 6.8, -0.1, 5.4, 0.8, 3.8, sw=4)
    return m


def _pack_drum():
    m = M("back")
    m.box(-4, 2, 0, 8, 7, 7, sw=0)
    m.box(-4.2, 1.6, -0.2, 8.4, 0.8, 7.4, sw=2)
    m.box(-4.2, 8.6, -0.2, 8.4, 0.8, 7.4, sw=2)
    for ex in (-1, 1):
        s = m.cube((-0.3, -5, -0.3), (0.6, 5, 0.6), pivot=(ex * 2, 2, 5), rot=(0, 0, ex * 30), sw=4, name=f"stick{ex}")
        m.anim("sway", [ex * 10, 0.3], s)
    return m


def _pack_battery():
    m = M("back")
    m.box(-3.6, 1, 0, 7.2, 10, 3.6, sw=0)
    m.box(-1.2, -0.2, 0.9, 2.4, 1.2, 1.8, sw=2)
    for i in range(4):
        cell = m.cube((-2.8, -1, -0.2), (5.6, 1.6, 0.4), pivot=(0, 9.6 - i * 2.2, 3.7), sw=4, glow=True, name=f"cell{i}")
        m.anim("pulse", [0.3, 1.0, 0.2 + i * 0.05], cell)
    return m


def _pack_balloons():
    m = M("back")
    m.box(-0.5, 2, 0, 1, 1, 1, sw=6)
    for i, (x, h, sw) in enumerate(((-3, 12, 0), (0, 15, 2), (3, 13, 4))):
        s = m.cube((-0.1, -h, -0.1), (0.2, h, 0.2), pivot=(0, 2.4, 0.6), rot=(0, 0, x * 4), sw=6, name=f"s{i}")
        m.cube((-1.8, -4.2, -1.8), (3.6, 4.2, 3.6), pivot=(0, -h, 0), parent=s, sw=sw, inflate=0.2)
        m.anim("sway", [5 + i, 0.07 + i * 0.02], s)
    return m


def _pack_katanas():
    m = M("back")
    for ex in (-1, 1):
        k = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 6, 0.6 + (0.6 if ex > 0 else 0)), rot=(0, 0, ex * 35), sw=0, name=f"k{ex}")
        m.cube((-0.5, -8, -0.25), (1, 13, 0.5), parent=k, sw=0)
        m.cube((-0.4, 5, -0.3), (0.8, 4, 0.6), parent=k, sw=2)
        m.cube((-1.1, 4.6, -0.35), (2.2, 0.5, 0.7), parent=k, sw=4)
    return m


def _pack_trophy():
    m = M("back")
    m.box(-2.4, 9, 0.5, 4.8, 1.6, 3, sw=2)
    m.box(-0.8, 6, 1.2, 1.6, 3, 1.6, sw=0)
    m.box(-3, 0, 0, 6, 6, 4, sw=0)
    for ex in (-1, 1):
        m.box(ex * 3.6 - 0.6, 1, 1.4, 1.2, 3.4, 1.2, sw=0)
    star = m.cube((-1, -1, -0.2), (2, 2, 0.4), pivot=(0, 3, 4.2), sw=4, glow=True)
    m.anim("pulse", [0.6, 1.0, 0.2], star)
    return m


def _pack_hourglass():
    m = M("back")
    g = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 6, 2), sw=0, name="glass")
    for y in (-6, 5):
        m.cube((-3, y, -2), (6, 1, 4), parent=g, sw=2)
    for w, y in ((4.4, -5), (3, -3), (1.2, -1), (3, 1), (4.4, 3)):
        m.cube((-w / 2, y, -w / 2), (w, 2, w), parent=g, sw=0)
    m.cube((-1.6, 3, -1.6), (3.2, 1.8, 3.2), parent=g, sw=4, glow=True)
    m.cube((-0.8, -4.6, -0.8), (1.6, 1, 1.6), parent=g, sw=4, glow=True)
    m.anim("sway", [6, 0.05], g)
    return m


# ---------------------------------------------------------------- pets

def _pet_lion():
    m = critter(body=(5, 4, 6), head=(4, 4, 4), ears="round", tail="thin", ear_sw=2, tail_sw=2)()
    m.cube((-3, -3, -0.5), (6, 6, 1.2), pivot=(0, 0, 0.8), parent="head", sw=2)
    return m


def _pet_dino():
    m = critter(body=(5, 5, 7), head=(4, 4, 5), tail="fluffy", tail_sw=0)()
    for z in (-2.4, 0, 2.4):
        m.cube((-0.2, -1.5, -0.7), (0.4, 1.5, 1.4), pivot=(0, -2.5, z), rot=(45, 0, 0), sw=2)
    return m


def _pet_octopus():
    m = M("shoulder")
    m.box(-2.4, -2.6, -2.4, 4.8, 4.2, 4.8, sw=0)
    for ex in (-1, 1):
        m.box(ex * 1.2 - 0.5, -1.2, -2.55, 1, 1, 0.2, sw=6)
    for i in range(6):
        a = i / 6 * math.tau
        t = m.cube((-0.4, 0, -0.4), (0.8, 3.2, 0.8), pivot=(math.cos(a) * 1.7, 1.6, math.sin(a) * 1.7), sw=0, name=f"t{i}")
        m.anim("sway", [18, 0.15 + i * 0.02], t)
    m.anim("bob", [1.4, 0.1])
    m.anim("follow", [8])
    return m


def _pet_seal():
    m = critter(body=(5, 4, 7), head=(4, 3.6, 3.6), legs=False, tail="puff", tail_sw=0)()
    for ex in (-1, 1):
        f = m.cube((-0.2 if ex > 0 else -2.2, -0.3, -0.8), (2.4, 0.6, 1.6), pivot=(ex * 2.5, 1, -1.5), sw=0, name=f"fl{ex}")
        m.anim("flap", [0, ex * -25, 0.2, 0.3], f)
    m.cube((-0.6, -0.4, -0.4), (1.2, 0.8, 0.6), pivot=(0, 0.6, -2), parent="head", sw=6)
    return m


def _pet_fish():
    m = M("shoulder")
    m.box(-1.4, -2.2, -3, 2.8, 4.4, 5.4, sw=0)
    t = m.cube((-0.2, -2, 0), (0.4, 4, 2.4), pivot=(0, 0, 2.4), sw=2, name="tail")
    m.anim("sway", [25, 0.3], t)
    m.box(-0.2, -3.6, -1, 0.4, 1.4, 2.4, sw=2)
    for ex in (-1, 1):
        m.box(ex * 1.45 - 0.2, -1, -2.2, 0.4, 1, 1, sw=6)
    m.anim("bob", [1, 0.13])
    m.anim("follow", [8])
    return m


def _pet_crescent():
    m = M("shoulder")
    c = m.cube((0, 0, 0), (0.01, 0.01, 0.01), sw=0, name="moon")
    for k in range(7):
        a = math.radians(-120 + k * 40)
        r = 1.6 - abs(k - 3) * 0.3
        m.cube((-r / 2, -r / 2, -0.8), (r, r, 1.6), pivot=(-math.cos(a) * 2.6, math.sin(a) * 2.6, 0), parent=c, sw=0, glow=True)
    for ex in (-1, 1):
        m.cube((-0.3, -0.3, -0.1), (0.6, 0.6, 0.2), pivot=(-1.8, ex * 0.6, -0.85), parent=c, sw=6)
    m.anim("sway", [12, 0.06], c)
    m.anim("bob", [1.2, 0.08])
    m.anim("follow", [8])
    return m


def _pet_mushroom():
    m = M("shoulder")
    m.box(-1.6, -1, -1.6, 3.2, 3.6, 3.2, sw=2)
    cap = m.cube((-3.2, -2.4, -3.2), (6.4, 2.4, 6.4), pivot=(0, -1, 0), sw=0, name="cap", inflate=0.1)
    for x, z in ((-1.6, -1.4), (1.4, 0.6), (-0.6, 1.8)):
        m.cube((-0.5, -0.2, -0.5), (1, 0.3, 1), pivot=(x, -2.45, z), parent=cap, sw=4)
    for ex in (-1, 1):
        m.box(ex * 0.7 - 0.3, 0.2, -1.7, 0.6, 0.8, 0.2, sw=6)
        m.box(ex * 0.8 - 0.5, 2.6, -0.5, 1, 1, 1, sw=2)
    m.anim("sway", [6, 0.18], cap)
    m.anim("bob", [1.4, 0.22])
    m.anim("follow", [8])
    return m


def _pet_cupcake():
    m = M("shoulder")
    m.box(-2, -0.5, -2, 4, 3, 4, sw=0)
    m.box(-2.4, -2.4, -2.4, 4.8, 2, 4.8, sw=2, inflate=0.1)
    m.box(-1.6, -3.6, -1.6, 3.2, 1.3, 3.2, sw=2)
    m.box(-0.6, -4.8, -0.6, 1.2, 1.2, 1.2, sw=4, glow=True)
    for ex in (-1, 1):
        m.box(ex * 0.9 - 0.3, 0.4, -2.1, 0.6, 0.6, 0.2, sw=6)
    m.anim("bob", [1.6, 0.2])
    m.anim("follow", [8])
    return m


def _pet_heart():
    m = M("shoulder")
    h = m.cube((0, 0, 0), (0.01, 0.01, 0.01), sw=0, name="heart")
    for x, y, w, hh in ((-2.6, -2, 2.4, 2.4), (0.2, -2, 2.4, 2.4), (-2.2, 0, 4.4, 1.6), (-1.4, 1.4, 2.8, 1.2), (-0.6, 2.4, 1.2, 0.8)):
        m.cube((x, y, -0.8), (w, hh, 1.6), parent=h, sw=0, glow=True)
    m.anim("pulse", [0.85, 1.0, 0.25], h)
    m.anim("spin", [2, 1], h)
    m.anim("bob", [1, 0.1])
    m.anim("follow", [8])
    return m


# ---------------------------------------------------------------- boots

def _boots_trail(top, sw, sole, trail_sw, n=6, **kw):
    def build():
        m = M("legs")
        boot_shell(m, top=top, sw=sw, sole_sw=sole)
        if n:
            trail(m, n, trail_sw, **kw)
        return m
    return build


def _boots_sneakers():
    m = M("legs")
    boot_shell(m, top=9, sw=0, sole_sw=2)
    m.box(-2.4, 9.6, -2.4, 4.8, 0.6, 4.8, sw=4)
    m.box(-0.6, 10, -2.45, 1.2, 1.4, 0.3, sw=4)
    return m


def _boots_nimbus():
    m = M("legs")
    for i, (x, z, w) in enumerate(((-2.4, -2, 3), (0, -2.6, 3), (-1, 0.6, 3.4), (1.2, 1.2, 2.4), (2, -0.6, 2.6))):
        c = m.cube((-w / 2, -0.8, -w / 2), (w, 1.6, w), pivot=(x * 0.7, 11.6, z * 0.7), sw=0, inflate=0.2, name=f"c{i}")
        m.anim("bob", [0.4, 0.12 + i * 0.02], c)
    return m


def _boots_thrusters():
    m = M("legs")
    boot_shell(m, top=7, sw=0, sole_sw=2)
    m.box(-1.4, 9, 2, 2.8, 2.4, 1.2, sw=2)
    f = m.cube((-0.9, 0, -0.5), (1.8, 2.6, 1), pivot=(0, 11.4, 2.6), sw=4, glow=True)
    m.anim("pulse", [0.5, 1.0, 0.9], f)
    return m


def _boots_slippers():
    m = M("legs")
    boot_shell(m, top=10, sw=0, sole_sw=2, toe=0.6, inflate=0.5)
    for ex in (-1, 1):
        e = m.cube((-0.4, -2.6, -0.3), (0.8, 2.6, 0.6), pivot=(ex * 0.9, 10, -2), rot=(-20, 0, ex * 15), sw=0, name=f"e{ex}")
        m.anim("sway", [ex * 8, 0.15], e)
    m.box(-0.4, 10.6, -2.9, 0.8, 0.6, 0.3, sw=4)
    return m


def _boots_hermes():
    m = M("legs")
    boot_shell(m, top=8, sw=0, sole_sw=2)
    for ex in (-1, 1):
        w = m.cube((0 if ex > 0 else -2.6, -1.4, -0.2), (2.6, 1.6, 0.4), pivot=(ex * 2.2, 9, 1), rot=(0, ex * 30, ex * -20), sw=4, glow=True, name=f"w{ex}")
        m.anim("flap", [0, ex * -25, 0.3, 0.5], w)
    return m


def _boots_amethyst():
    m = M("legs")
    boot_shell(m, top=8, sw=0, sole_sw=2)
    for x, z, h in ((-2.2, -1, 2.4), (2.2, 0.6, 2), (0, 2.3, 1.8), (-1.4, -2.3, 1.4)):
        m.cube((-0.5, -h, -0.5), (1, h, 1), pivot=(x, 9.4, z), rot=(0, 45, x * 6), sw=4, glow=True)
    return m


def _boots_hover():
    m = M("legs")
    boot_shell(m, top=8, sw=0, sole_sw=2)
    r = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(0, 13, 0), sw=4, name="ring")
    for i in range(8):
        a = i / 8 * math.tau
        m.cube((-0.6, -0.15, -0.6), (1.2, 0.3, 1.2), pivot=(math.cos(a) * 2.6, 0, math.sin(a) * 2.6), parent=r, sw=4, glow=True)
    m.anim("spin", [6, 1], r)
    m.anim("pulse", [0.5, 1.0, 0.3], r)
    return m


def _boots_flower():
    m = M("legs")
    boot_shell(m, top=8, sw=0, sole_sw=2)
    for i in range(5):
        a = i / 5 * math.tau
        f = m.cube((-0.6, -0.6, -0.6), (1.2, 1.2, 1.2), pivot=(math.cos(a) * 2.3, 8.2, math.sin(a) * 2.3), sw=4 if i % 2 else 6, name=f"f{i}")
        m.anim("bob", [0.3, 0.12 + i * 0.02], f)
    return m


def _boots_dino():
    m = M("legs")
    boot_shell(m, top=7, sw=0, sole_sw=0, toe=0.8, inflate=0.5)
    for x in (-1.4, 0, 1.4):
        m.cube((-0.35, -0.35, -1.2), (0.7, 0.7, 1.2), pivot=(x, 11.4, -2.6), rot=(20, 0, 0), sw=2)
    return m


# ---------------------------------------------------------------- face

def _face_aviators():
    m = glasses(lens=(3.4, 2.4), lens_sw=2, frame_sw=0, y=-5.2)()
    m.box(-4.1, -5.6, -4.7, 8.2, 0.4, 0.4, sw=0)
    return m


def _face_round_glasses():
    m = M("head")
    for ex in (-1, 1):
        cx = ex * 2
        for x, y, w, h in ((-1.2, -1.6, 2.4, 0.4), (-1.2, 0.8, 2.4, 0.4), (-1.6, -1.2, 0.4, 2), (1.2, -1.2, 0.4, 2)):
            m.box(cx + x, -4.2 + y, -4.65, w, h, 0.4, sw=0)
        m.box(cx - 1.2, -5.4, -4.55, 2.4, 2.4, 0.2, sw=2)
        m.box(ex * 4.1 - 0.2, -5, -4.4, 0.4, 0.4, 4, sw=0)
    m.box(-0.8, -5, -4.65, 1.6, 0.4, 0.4, sw=0)
    return m


def _face_whiskers():
    m = M("head")
    m.box(-0.6, -3.2, -4.6, 1.2, 0.9, 0.4, sw=2)
    for ex in (-1, 1):
        for k, r in enumerate((-10, 0, 10)):
            m.cube((0 if ex > 0 else -3, -0.1, -0.1), (3, 0.2, 0.2), pivot=(ex * 1.4, -2.4 + k * 0.6, -4.65), rot=(0, 0, ex * r), sw=0)
    return m


def _face_curly_moustache():
    m = M("head")
    m.box(-2.4, -2.6, -4.75, 4.8, 1, 0.6, sw=0)
    for ex in (-1, 1):
        c = m.cube((0 if ex > 0 else -1.6, -0.5, -0.3), (1.6, 1, 0.6), pivot=(ex * 2.2, -2.2, -4.45), rot=(0, 0, ex * -35), sw=0)
        m.cube((0 if ex > 0 else -0.8, -1.4, -0.3), (0.8, 1.2, 0.6), pivot=(ex * 1.4, -0.2, 0), parent=c, sw=0)
    return m


def _face_bubble_gum():
    m = M("head")
    b = m.cube((-1.4, -1.4, -2.4), (2.8, 2.8, 2.4), pivot=(0, -1.8, -4.5), sw=0, name="bubble")
    m.anim("pulse", [0.4, 1.0, 0.12], b)
    return m


def _face_eye_patch():
    m = M("head")
    m.box(-3.4, -5.4, -4.7, 2.8, 2.6, 0.5, sw=0)
    m.cube((-4.6, -0.2, -0.2), (9.2, 0.4, 0.4), pivot=(0, -5.4, -4.4), rot=(0, 0, -18), sw=0)
    m.box(4.0, -7, -4.4, 0.4, 0.4, 8.8, sw=0)
    m.box(-4.4, -4, -4.4, 0.4, 0.4, 8.8, sw=0)
    m.box(-2.4, -4.4, -4.8, 0.8, 0.8, 0.2, sw=2)
    return m


def _face_cyber_eye():
    m = M("head")
    m.box(0.4, -5.8, -4.75, 3.6, 3, 0.7, sw=0)
    eye = m.cube((-0.8, -0.8, -0.2), (1.6, 1.6, 0.3), pivot=(2.2, -4.3, -4.9), sw=2, glow=True)
    m.anim("pulse", [0.5, 1.0, 0.2], eye)
    m.box(3.9, -5.2, -4.4, 0.5, 0.6, 3.6, sw=0)
    return m


def _face_masquerade():
    m = M("head")
    m.box(-4.2, -5.8, -4.7, 8.4, 2.4, 0.5, sw=0)
    for ex in (-1, 1):
        m.box(ex * 2 - 1, -5.2, -4.8, 2, 1.2, 0.2, sw=6)
        m.cube((-0.3, -3, -0.2), (0.6, 3, 0.4), pivot=(ex * 3.6, -5.8, -4.8), rot=(0, 0, ex * 30), sw=2)
    m.box(-0.4, -6.4, -4.8, 0.8, 0.8, 0.3, sw=4, glow=True)
    return m


def _face_diving_mask():
    m = M("head")
    m.box(-3.8, -6.2, -4.9, 7.6, 3.4, 0.8, sw=0)
    m.box(-3.2, -5.8, -5, 6.4, 2.6, 0.2, sw=2)
    m.box(3.6, -9, -3, 1, 6, 1, sw=4)
    m.box(3.6, -3, -4.4, 1, 1, 2, sw=4)
    return m


def _face_hockey_mask():
    m = M("head")
    m.box(-4, -7, -4.8, 8, 7.4, 0.6, sw=0)
    for x, y in ((-2.2, -4.6), (1.2, -4.6)):
        m.box(x, y, -4.85, 1, 1, 0.1, sw=6)
    for x in (-2, -0.6, 0.8):
        for y in (-2.4, -1.2):
            m.box(x, y, -4.85, 0.6, 0.6, 0.1, sw=6)
    for x, y in ((-3.4, -6.6), (2.4, -6.6)):
        m.box(x, y, -4.9, 1, 0.4, 0.2, sw=2)
    return m


def _face_bandaid():
    m = M("head")
    m.cube((-1.6, -0.5, -0.2), (3.2, 1, 0.3), pivot=(2, -2.6, -4.55), rot=(0, 0, -25), sw=0)
    m.cube((-0.5, -0.45, -0.25), (1, 0.9, 0.3), pivot=(2, -2.6, -4.6), rot=(0, 0, -25), sw=2)
    return m


def _face_cheek_hearts():
    m = M("head")
    for ex in (-1, 1):
        h = m.cube((0, 0, 0), (0.01, 0.01, 0.01), pivot=(ex * 2.8, -2.6, -4.6), sw=0, name=f"h{ex}")
        for x, y, w, hh in ((-0.9, -0.6, 0.8, 0.8), (0.1, -0.6, 0.8, 0.8), (-0.7, 0.1, 1.4, 0.6), (-0.3, 0.6, 0.6, 0.4)):
            m.cube((x, y, -0.1), (w, hh, 0.2), parent=h, sw=0, glow=True)
        m.anim("pulse", [0.7, 1.0, 0.22], h)
    return m


def _face_laser_visor():
    m = M("head")
    m.box(-4.3, -5.8, -4.8, 8.6, 1.8, 0.6, sw=0)
    beam = m.cube((-3.8, -0.4, -0.1), (7.6, 0.8, 0.2), pivot=(0, -4.9, -5.1), sw=2, glow=True, name="beam")
    m.anim("pulse", [0.5, 1.0, 0.4], beam)
    for ex in (-1, 1):
        m.box(ex * 4.2 - 0.25, -5.6, -4.4, 0.5, 1.4, 3.6, sw=0)
    return m


def _g(c):
    return [("glow", c), ("glow", c)]


LEGENDS = {
    # hats
    "hat_viking": (_hat_viking, pal("8C949E", "6A4A2A", "F2EAD8")),
    "hat_pharaoh": (_hat_pharaoh, pal("E8B43A", "2A4AB8", "3AD8FF")),
    "hat_samurai": (_hat_samurai, pal("2A2A32", "E8B43A", "C8202A")),
    "hat_graduation": (_hat_graduation, pal("1E1E26", "FFD24A")),
    "hat_propeller": (_hat_propeller, pal("D8302A", "3A7AFF", "FFD24A", "2EB84A")),
    "hat_halo": (_hat_halo, _g("FFE98A")),
    "hat_devil_horns": (_hat_devil_horns, pal("B8141E", "FF6A2A")),
    "hat_top_hat": (_hat_top_hat, pal("1A1A22", "9A1A2A", "FFD24A")),
    "hat_sombrero": (_hat_sombrero, pal("E8C878", "D8302A", "2E9A4A")),
    "hat_bunny_ears": (_hat_bunny_ears, pal("F6F2F2", "D8D2D8", "FFB0C8")),
    "hat_cat_ears": (_hat_cat_ears, pal("3A3440", "2A2430", "FF9ABE")),
    "hat_headphones": (_hat_headphones, pal("2A2A32", "4A4A58", "3AF0FF")),
    "hat_miner": (_hat_miner, pal("E8B42A", "3A3A40", "FFF2A0")),
    "hat_straw": (_hat_straw, pal("E8D08A", "D8302A", "F6F6F6")),
    "hat_wizard": (_hat_wizard, pal("3A2A8A", "3A2A8A") + _g("FFE04A")),
    "hat_cloud": (_hat_cloud, pal("F4F6FA") + _g("7AC8FF")),
    "hat_antennae": (_hat_antennae, pal("2A2A32") + _g("7AFF7A")),
    "hat_mohawk": (_hat_mohawk, pal("FF3AA8", "8A3AFF")),
    "hat_lightbulb": (_hat_lightbulb, _g("FFF2A0") + pal("9AA4AE")),
    "hat_dino_spikes": (_hat_dino_spikes, pal("4EC84A", "2E8A3A")),
    # back: wings
    "wings_angel": (wings(wing_feather, base_sw=0, tip_sw=2, span=14, rows=5, flap=22), pal("FFFFFF") + _g("FFF4D0")),
    "wings_galaxy": (wings(wing_membrane, bone_sw=0, skin_sw=2, span=13, claws=False), pal("1A1438") + [("sparkle", "2A1A6A", "FFFFFF")] * 2),
    "wings_morpho": (wings(wing_insect, upper_sw=0, lower_sw=2, size=(9, 8), lower=(7, 6)), [("grad", "3AB8FF", "1A3AB8")] * 2 + [("dots", "1A2A8A", "FFFFFF")] * 2),
    "wings_hornet": (wings(wing_insect, upper_sw=0, lower_sw=2, size=(4, 8), lower=(3, 5), speed=(0.5, 0.7), flap=45), [("clear", "FFF4C0", 140)] * 2 + [("clear", "FFD24A", 150)] * 2),
    "wings_lava": (wings(wing_shards, sws=[0, 2, 4], count=6, length=12), pal("2A1A1A") + _g("FF5A1A") + _g("FFB43A")),
    "wings_sky": (wings(wing_cloud, cloud_sw=0, bolt_sw=2), pal("F4F8FF") + _g("8AD8FF")),
    "wings_holo": (wings(wing_pixel, sws=[0, 2, 4]), [("clear", "7AF0FF", 170)] * 2 + [("clear", "C87AFF", 170)] * 2 + _g("FFFFFF")),
    "wings_owl": (wings(wing_feather, base_sw=0, tip_sw=2, span=11, rows=4, flap=26), [("dots", "8A6A4A", "C8A878")] * 2 + pal("5A3E26")),
    "wings_ghost": (wings(wing_membrane, bone_sw=0, skin_sw=2, span=12, claws=False, flap=20), [("clear", "E8F2FF", 160)] * 2 + [("clear", "BFD8FF", 110)] * 2),
    "wings_circuit": (wings(wing_mech, plate_sw=0, gear_sw=2, light_sw=4, span=11), pal("1E3A2A", "2E5A3A", "3AFF8A")),
    # back: packs
    "pack_skateboard": (_pack_skateboard, pal("D8302A", "3A3A40", "F2F2F2")),
    "pack_surfboard": (_pack_surfboard, pal("3AC8E8", "FFFFFF", "1A6A8A")),
    "pack_shield": (_pack_shield, pal("2A4AB8", "E8B43A", "F2F2F2")),
    "pack_teddy": (_pack_teddy, pal("A8723A", "E8C89A", "D8302A", "1A1A1A")),
    "pack_drum": (_pack_drum, pal("D8302A", "E8B43A", "E8D8B0")),
    "pack_battery": (_pack_battery, pal("2A2A32", "9AA4AE") + _g("6AFF4A")),
    "pack_balloons": (_pack_balloons, pal("FF3A4A", "3A8AFF", "FFD24A", "F2F2F2")),
    "pack_katanas": (_pack_katanas, pal("D8E2EC", "2A1A1A", "E8B43A")),
    "pack_trophy": (_pack_trophy, [("sparkle", "E8B43A", "FFF4C2")] * 2 + pal("3A2A1A") + _g("FFFFFF")),
    "pack_hourglass": (_pack_hourglass, [("clear", "DFF4FF", 110)] * 2 + pal("8A5A2A") + _g("FFD27A")),
    # pets
    "pet_panda": (critter(body=(5, 4.6, 6), head=(4.4, 4, 4), ears="round"), pal("F4F4F4", "1A1A1A", "1A1A1A", "1A1A1A")),
    "pet_koala": (critter(body=(4.6, 4.4, 5), head=(4.4, 4, 3.6), ears="round"), pal("9AA0A8", "DADDE2", "6A6E76", "1A1A1A")),
    "pet_pig": (critter(body=(5, 4, 6), head=(4, 3.6, 3.6), ears="pointy", tail="puff"), pal("FFA8C0", "FF8AA8", "FFC0D2", "1A1A1A")),
    "pet_lion": (_pet_lion, pal("E8B43A", "A8641E", "E8B43A", "1A1A1A")),
    "pet_hamster": (critter(body=(4.4, 3.6, 4.4), head=(3.6, 3.2, 3), ears="round", bob=(1.2, 0.2)), pal("E8A85A", "F4E2C8", "D88A3A", "1A1A1A")),
    "pet_raccoon": (critter(body=(5, 4, 6), head=(4, 3.6, 3.6), ears="pointy", tail="fluffy"), pal("8A8E96") + [("stripes", "3A3A40", "B8BCC4")] * 2 + pal("8A8E96", "1A1A1A")),
    "pet_wolf_pup": (critter(body=(5, 4, 6.4), head=(4, 3.6, 4), ears="pointy", tail="fluffy"), pal("9AA0AA", "5A6068", "DADDE2", "3AB8FF")),
    "pet_red_panda": (critter(body=(5, 4, 6), head=(4, 3.6, 3.6), ears="pointy", tail="fluffy"), pal("C8541E") + [("stripes", "8A2E12", "E8A060")] * 2 + pal("C8541E", "1A1A1A")),
    "pet_duckling": (critter(body=(4, 3.6, 4), head=(3, 3, 3), legs=False, wings="bird", tail="puff"), pal("FFE04A", "FFB43A", "FFD23A", "1A1A1A")),
    "pet_parrot": (critter(body=(3.6, 4.4, 3.6), head=(3, 3, 3), legs=False, wings="bird", tail="thin"), pal("E8302A", "3A8AFF", "FFD24A", "1A1A1A")),
    "pet_ladybug": (critter(body=(4.6, 2.6, 5), head=(2.6, 2, 2), legs=False, wings="fast"), [("dots", "D8202A", "1A1A1A")] * 2 + pal("1A1A1A") + [("clear", "F2F2FF", 140)] * 2 + pal("FFFFFF")),
    "pet_hedgehog": (critter(body=(5, 3.6, 5.6), head=(3, 2.8, 3), ears="round", bob=(0.8, 0.2)), [("dots", "6A4A30", "3A2818")] * 2 + pal("D8B890", "6A4A30", "1A1A1A")),
    "pet_dino": (_pet_dino, pal("4EB84A", "F4A83A", "2E7A2E", "1A1A1A")),
    "pet_octopus": (_pet_octopus, pal("B04AD8", "D88AF0", "B04AD8", "1A1A1A")),
    "pet_seal": (_pet_seal, pal("B8C0CA", "8A929C", "B8C0CA", "1A1A1A")),
    "pet_fish": (_pet_fish, [("stripes", "FF8A2A", "FFFFFF")] * 2 + pal("FF6A1A", "FF8A2A", "1A1A1A")),
    "pet_crescent": (_pet_crescent, _g("FFF0A8") * 3 + pal("6A5A2A")),
    "pet_mushroom": (_pet_mushroom, pal("D8202A", "F4E8D0", "FFFFFF", "1A1A1A")),
    "pet_cupcake": (_pet_cupcake, pal("C88A5A", "FFB0D0", "FF3A4A", "1A1A1A")),
    "pet_heart": (_pet_heart, _g("FF4A7A")),
    # auras
    "aura_bubble_ring": (orbit_aura("cube", 10, 8, 8, 0.02, bob=[4, 0.07], size=1.4), [("clear", "BFEFFF", 130)] * 2),
    "aura_music_notes": (orbit_aura("flat", 6, 8, 12, 0.03, bob=[2, 0.1], spin=[4, 1], size=0.9), [("glow", "FFFFFF"), ("glow", "FFD24A")]),
    "aura_love_orbit": (orbit_aura("plus", 7, 8, 10, 0.03, bob=[1.5, 0.09], size=0.9), _g("FF4A7A")),
    "aura_lightning": (orbit_aura("flat", 5, 9, 6, 0.06, bob=[6, 0.15], spin=[8, 2], size=1.6), _g("FFF36A")),
    "aura_arcane": (orbit_aura("coin", 6, 8, 2, 0.02, spin=[3, 1], size=1.3), [("check", "8A3AFF", "D8B8FF")] * 2),
    "aura_feathers": (orbit_aura("leaf", 8, 9, 6, 0.015, bob=[6, 0.04], spin=[2, 0], size=1.4, glow=False), pal("FFFFFF")),
    "aura_paper_planes": (orbit_aura("petal", 5, 9, 12, 0.035, bob=[2, 0.08], size=1.6, glow=False), pal("F4F4F8")),
    "aura_diamonds": (orbit_aura("cube", 6, 8, 14, 0.025, spin=[5, 1], size=1.3), _g("7AF0FF")),
    "aura_glowbugs": (orbit_aura("cube", 14, 7, 8, 0.012, bob=[8, 0.06], size=0.5), _g("E8FF6A")),
    "aura_planets": (orbit_aura("helix", 4, 9, 8, 0.015, spin=[3, 1], size=1.6), [("glow", "FFB43A"), ("glow", "6AB4FF")]),
    "aura_maple": (orbit_aura("leaf", 9, 9, 8, 0.02, bob=[9, 0.05], spin=[4, 2], size=1.3, glow=False), pal("E8641E")),
    "aura_dna": (orbit_aura("helix", 8, 6, 8, 0.03, size=1), [("glow", "3AF0FF"), ("glow", "FF3AC8")]),
    "aura_prism_gems": (orbit_aura("cube", 8, 9, 10, 0.02, bob=[2, 0.08], spin=[3, 1], size=1.1), [("check", "FF6B6B", "6BB4FF"), ("check", "FFE16B", "6BFFB0")]),
    "aura_shooting_stars": (orbit_aura("comet", 5, 9, 16, 0.05, bob=[3, 0.1], size=1), [("glow", "FFFFFF"), ("glow", "8AC8FF")]),
    "aura_ash": (orbit_aura("cube", 12, 8, 6, 0.01, bob=[10, 0.04], size=0.6, glow=False), [("noise", "9A9AA2"), ("noise", "C0C0C8")]),
    # boots
    "boots_lava_walk": (_boots_trail(8, 0, 2, 4, n=7, size=0.8), pal("2A1A1A", "1A1010") + _g("FF6A1A")),
    "boots_nimbus": (_boots_nimbus, pal("F4F8FF", "DCE6F6")),
    "boots_sneakers": (_boots_sneakers, pal("F4F4F4", "3A7AFF", "3A7AFF")),
    "boots_thrusters": (_boots_thrusters, pal("9AA4AE", "5A6573") + _g("3AC8FF")),
    "boots_slippers": (_boots_slippers, pal("FFC8DA", "F4F4F4", "FF8AB0")),
    "boots_hermes": (_boots_hermes, pal("C8A060", "8A6A3A") + _g("FFFFFF")),
    "boots_amethyst": (_boots_amethyst, pal("3A2A4A", "2A1A3A") + _g("B87AFF")),
    "boots_hover": (_boots_hover, pal("E8ECF2", "5A6573") + _g("3AF0FF")),
    "boots_flower": (_boots_flower, pal("6A8A3A", "4A6A2A", "FF8AC8", "FFE04A")),
    "boots_pixel_trail": (_boots_trail(8, 0, 2, 4, n=8, size=0.9, spread=1.8), pal("2A2A3A", "1A1A2A") + [("check", "FF3AC8", "3AF0FF")] * 2),
    "boots_dino": (_boots_dino, pal("4EB84A", "F4F0E0")),
    "boots_music": (_boots_trail(8, 0, 2, 4, n=5, size=0.8, rise=3.5), pal("1A1A22", "F4F4F4") + _g("FFD24A")),
    # face
    "face_round_glasses": (_face_round_glasses, pal("8A5A2A") + [("clear", "E8F4FF", 90)] * 2),
    "face_aviators": (_face_aviators, pal("E8B43A") + [("grad", "3A2A1A", "8A5A2A")] * 2),
    "face_whiskers": (_face_whiskers, pal("2A2A2A", "FF8AA8")),
    "face_curly_moustache": (_face_curly_moustache, pal("3A2414")),
    "face_bubble_gum": (_face_bubble_gum, [("clear", "FF8AC8", 210)] * 2),
    "face_eye_patch": (_face_eye_patch, pal("1A1A1A", "D8D8D8")),
    "face_cyber_eye": (_face_cyber_eye, pal("5A6573") + _g("FF2A2A")),
    "face_masquerade": (_face_masquerade, [("sparkle", "6A1A8A", "E8B43A")] * 2 + pal("F4F4F4") + _g("E8B43A") + pal("1A1A1A")),
    "face_diving_mask": (_face_diving_mask, pal("FFD24A") + [("clear", "BFEFFF", 110)] * 2 + pal("3A8AFF")),
    "face_hockey_mask": (_face_hockey_mask, pal("F2EEE4", "D8202A", "F2EEE4", "1A1A1A")),
    "face_bandaid": (_face_bandaid, pal("E8B890", "F4E2CE")),
    "face_cheek_hearts": (_face_cheek_hearts, _g("FF7AA8")),
    "face_laser_visor": (_face_laser_visor, pal("2A2A32") + _g("FF2A4A")),
}
for _id, (_b, _t) in LEGENDS.items():
    item(_id, _b, _t)
