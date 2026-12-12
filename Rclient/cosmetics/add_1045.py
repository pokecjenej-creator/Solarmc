"""Adds the 1.0.45 collection to catalog.json (run once; running it again changes nothing):
editions of existing shapes in 12 colour themes, the Winter Wonder set, 30 capes, 20 solo and 20 duo emotes.
    python add_1045.py
Models are built by mod/tools/gen_cosmetics.py (editions: "<base>_<theme>"), capes by make-anim-capes.py,
emotes by mod/tools/gen_emotes.py.
"""
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent
CATALOG = HERE / "catalog.json"

THEMES = {
    "frost": ("Frost", "icy blue and white"), "inferno": ("Inferno", "burning red and orange"),
    "toxic": ("Toxic", "glowing acid green"), "royal": ("Royal", "royal purple"),
    "midnight": ("Midnight", "deep midnight blue"), "candy": ("Candy", "sweet pastel pink"),
    "golden": ("Golden", "polished gold"), "aurora": ("Aurora", "northern-lights teal"),
    "shadow": ("Shadow", "smoky black and grey"), "festive": ("Festive", "Christmas red and green"),
    "ocean": ("Ocean", "sea blue"), "sakura": ("Sakura", "cherry blossom pink"),
}
# how many editions per slot, and which shapes they are made from (in this order)
EDITIONS = {
    "back": (26, ["wings_phoenix", "wings_dragon", "wings_crystal", "wings_feather", "wings_fairy", "wings_monarch",
                  "wings_bat", "wings_solar", "wings_void", "wings_neon", "wings_clockwork", "wings_prism", "wings_petal",
                  "wings_storm", "wings_pixel", "wings_moth", "wings_jet", "wings_ember", "pack_jetpack", "pack_rocket",
                  "pack_lantern", "pack_chest", "pack_guitar", "pack_radio", "pack_sword", "pack_explorer"]),
    "hat": (22, ["hat_pirate", "hat_cowboy", "hat_witch", "hat_party", "hat_space", "hat_tiara", "hat_knight",
                 "hat_unicorn", "hat_ice_crown", "hat_beanie", "hat_jester", "hat_shark", "hat_frog", "hat_mushroom",
                 "hat_wolf_ears", "hat_big_bow", "hat_detective", "hat_fez", "hat_beret", "hat_solar_cap", "hat_storm",
                 "hat_visor"]),
    "pet": (16, ["pet_fox", "pet_cat", "pet_dragon", "pet_owl", "pet_bunny", "pet_axolotl", "pet_slime", "pet_ghost",
                 "pet_jelly", "pet_robot", "pet_ufo", "pet_wisp", "pet_bat", "pet_penguin", "pet_frog", "pet_turtle"]),
    "aura": (18, ["aura_embers", "aura_starfall", "aura_confetti", "aura_rings", "aura_blue_flames", "aura_lotus",
                  "aura_hex", "aura_sparkle", "aura_helix", "aura_comets", "aura_void_orbs", "aura_pixels", "aura_leaves",
                  "aura_static", "aura_coins", "aura_gold_runes", "aura_smoke", "aura_sunbeams"]),
    "boots": (14, ["boots_neon", "boots_ghost", "boots_sparkler", "boots_ice", "boots_mech", "boots_star", "boots_spring",
                   "boots_roller", "boots_frog", "boots_leaf", "boots_cotton", "boots_rainbow", "boots_gold", "boots_spurs"]),
    "face": (14, ["face_shades", "face_visor", "face_goggles", "face_fox_mask", "face_heart_glasses", "face_star_glasses",
                  "face_ninja_mask", "face_gas_mask", "face_vr", "face_skull_mask", "face_pixel_shades", "face_bandana",
                  "face_monocle", "face_scarf"]),
}
ORDER = ["frost", "inferno", "toxic", "royal", "midnight", "candy", "golden", "aurora", "shadow", "festive", "ocean", "sakura"]

WONDER = [
    ("hat_santa", "hat", "Santa Hat", 700, "A red Santa hat with a white fur band and a bobble that flops to the side."),
    ("hat_elf", "hat", "Elf Hat", 650, "A green elf hat with a red band and a golden bell on the curled tip."),
    ("hat_star_topper", "hat", "Tree Topper Star", 1000, "A glowing Christmas-tree star floating above your head, turning slowly."),
    ("hat_candle_crown", "hat", "Candle Crown", 1100, "A golden crown of five candles with flickering flames."),
    ("hat_ornament", "hat", "Giant Bauble", 750, "A big shiny Christmas bauble with a golden cap, sitting on your head."),
    ("hat_snowflake_halo", "hat", "Snowflake Halo", 1000, "A snowflake of ice floating over your head, turning slowly."),
    ("hat_present", "hat", "Present Hat", 700, "A wrapped present worn as a hat: red box, gold ribbon, big bow."),
    ("hat_reindeer", "hat", "Reindeer Cap", 750, "A knitted brown cap with reindeer antlers and wiggling ears."),
    ("pack_gift_sack", "back", "Gift Sack", 900, "Santa's sack over your shoulder, presents peeking out of the top."),
    ("pack_xmas_tree", "back", "Christmas Tree Pack", 1100, "A little Christmas tree on your back with blinking lights and a star."),
    ("pack_candy_canes", "back", "Candy Cane Cross", 700, "Two big candy canes crossed on your back."),
    ("pack_snowglobe", "back", "Snow Globe Pack", 1000, "A snow globe on your back: a tiny tree inside and snow drifting around it."),
    ("wings_snowflake", "back", "Snowflake Wings", 1100, "Wings of glowing ice shards that sparkle like fresh snow."),
    ("wings_tinsel", "back", "Tinsel Wings", 1000, "Feathered wings of red and gold tinsel that glitter as they flap."),
    ("pet_reindeer", "pet", "Little Reindeer", 1100, "A tiny reindeer with antlers and a glowing red nose."),
    ("pet_gingerbread", "pet", "Gingerbread Buddy", 900, "A gingerbread man with icing buttons, hopping along and waving."),
    ("pet_present", "pet", "Bouncy Present", 850, "A little present with eyes that bounces after you; its lid hops."),
    ("pet_ornament", "pet", "Floating Bauble", 800, "A glowing blue bauble that floats beside you and turns."),
    ("pet_polar_bear", "pet", "Polar Bear Cub", 900, "A fluffy white polar bear cub that floats at your side."),
    ("pet_robin", "pet", "Winter Robin", 750, "A little robin with a red chest, flapping beside you."),
    ("aura_snowfall", "aura", "Snowfall", 900, "Snowflakes drifting slowly down all around you."),
    ("aura_xmas_lights", "aura", "Fairy Lights", 1000, "A ring of coloured Christmas lights circling you."),
    ("aura_gifts", "aura", "Orbiting Gifts", 1000, "Five little presents circling you and turning."),
    ("aura_candy_canes", "aura", "Candy Cane Ring", 850, "Striped candy canes spinning around you."),
    ("aura_northern_lights", "aura", "Northern Lights", 1200, "Soft green and violet lights swaying around you like an aurora."),
    ("boots_ice_skates", "boots", "Ice Skates", 750, "White skates with shining steel blades."),
    ("boots_elf", "boots", "Elf Boots", 700, "Green boots with curled toes and jingling golden bells."),
    ("boots_snowshoes", "boots", "Snowshoes", 600, "Wooden snowshoes for deep snow days."),
    ("face_red_nose", "face", "Glowing Red Nose", 500, "A round red nose that glows. Lead the sleigh tonight."),
    ("face_santa_beard", "face", "Santa Beard", 650, "A big fluffy white beard and moustache."),
]

CAPES = [
    ("anim_xmas_lights", "Fairy Light Cape", 1200, "Strings of coloured Christmas lights that blink in turn.", True),
    ("anim_snow_night", "Snowy Night Cape", 1100, "Snow falling under the moon on a quiet winter night.", True),
    ("anim_fireplace", "Fireplace Cape", 1200, "A crackling fire in a brick fireplace.", True),
    ("anim_tree_lights", "Twinkling Tree Cape", 1200, "A Christmas tree whose lights twinkle.", True),
    ("anim_shooting_star", "Shooting Star Cape", 1100, "A shooting star streaking across a dark sky.", True),
    ("anim_matrix", "Code Rain Cape", 1100, "Green code pouring down the screen.", True),
    ("anim_bubbles", "Bubbles Cape", 1000, "Bubbles rising through blue water.", True),
    ("anim_disco", "Disco Floor Cape", 1100, "A flashing disco floor.", True),
    ("anim_candle", "Candlelight Cape", 1000, "A single candle flickering in the dark.", True),
    ("anim_lighthouse", "Lighthouse Cape", 1100, "A lighthouse sweeping its beam over the sea.", True),
    ("cape_xmas_tree", "Christmas Tree Cape", 700, "A decorated Christmas tree under falling snow.", False),
    ("cape_gingerbread", "Gingerbread Cape", 650, "A gingerbread man with white icing.", False),
    ("cape_candy_cane", "Candy Cane Cape", 600, "Red and white candy cane stripes.", False),
    ("cape_present", "Present Cape", 650, "Wrapped like a present: red paper, gold ribbon.", False),
    ("cape_reindeer", "Reindeer Cape", 700, "A reindeer with a shiny red nose.", False),
    ("cape_snowflake", "Snowflake Cape", 650, "One big white snowflake on winter blue.", False),
    ("cape_ornaments", "Baubles Cape", 650, "Christmas baubles hanging on silver threads.", False),
    ("cape_north_pole", "North Pole Cape", 600, "The striped North Pole in the snow.", False),
    ("cape_sweater", "Christmas Sweater Cape", 700, "Knitted like your favourite Christmas sweater.", False),
    ("cape_holly", "Holly Cape", 600, "Holly leaves and red berries.", False),
    ("cape_palms", "Sunset Palms Cape", 650, "A palm tree against a tropical sunset.", False),
    ("cape_cherry_tree", "Cherry Tree Cape", 650, "A cherry tree in full pink bloom.", False),
    ("cape_volcano", "Volcano Cape", 700, "A volcano spitting lava into the night.", False),
    ("cape_deep_sea", "Deep Sea Cape", 700, "An anglerfish and its glowing lure in the deep.", False),
    ("cape_neon_grid", "Retro Grid Cape", 700, "A neon sun over a glowing retro grid.", False),
    ("cape_tiger", "Tiger Cape", 650, "Bold orange and black tiger stripes.", False),
    ("cape_skyline", "City Skyline Cape", 700, "A city skyline with lit windows at sunset.", False),
    ("cape_ice_cream", "Ice Cream Cape", 600, "A strawberry ice cream cone with a cherry on top.", False),
    ("cape_lemon", "Lemon Cape", 550, "Fresh lemon slices on sunny yellow.", False),
    ("cape_chess", "Chessboard Cape", 550, "A black and white chessboard.", False),
]

SOLO = [
    ("emote_dab", "Dab", 250, "Strike the classic dab."),
    ("emote_floss", "Floss", 400, "Swing your arms back and forth in the floss dance."),
    ("emote_chicken", "Chicken Dance", 350, "Flap your wings and bob your head."),
    ("emote_karate", "Karate", 350, "Chop, punch, kick and bow."),
    ("emote_snowball_throw", "Snowball Throw", 300, "Scoop up snow and throw a snowball."),
    ("emote_shiver", "Shiver", 250, "Hug yourself and shiver in the cold."),
    ("emote_present_open", "Open a Present", 400, "Tear open a present and jump with joy."),
    ("emote_jingle", "Jingle Bells", 350, "Ring bells over your head."),
    ("emote_conductor", "Conductor", 350, "Lead the orchestra with big arm waves."),
    ("emote_air_drums", "Air Drums", 350, "Play the drums in the air."),
    ("emote_zombie", "Zombie", 300, "Arms out, head tilted, braaains."),
    ("emote_swim", "Dry Swim", 300, "Swim on dry land."),
    ("emote_kneel", "Kneel", 300, "Go down on one knee."),
    ("emote_peace", "Peace Sign", 250, "Throw up a peace sign."),
    ("emote_stretch", "Stretch", 250, "A big morning stretch."),
    ("emote_sneeze", "Sneeze", 250, "Ah... ah... achoo!"),
    ("emote_magic", "Cast a Spell", 400, "Gather magic and cast it high."),
    ("emote_boxing", "Shadow Boxing", 350, "Jab and dodge at nobody."),
    ("emote_hula", "Hula", 350, "Sway your hips like a hula dancer."),
    ("emote_lookout", "Lookout", 250, "Shade your eyes and look around."),
]

DUO = [
    ("duo_gift", "Gift Swap", 600, "Hold out a present. When a friend next to you does the same, you swap gifts and celebrate."),
    ("duo_highfive", "High Five", 450, "Raise your hand. A friend next to you who does the same gets a high five."),
    ("duo_hug", "Hug", 500, "Open your arms. With a friend doing the same next to you, you hug."),
    ("duo_handshake", "Handshake", 450, "Hold out your hand: shake on it with a friend who does the same."),
    ("duo_fistbump", "Fist Bump", 450, "Hold out a fist; with a friend it ends in a fist bump and an explosion of fingers."),
    ("duo_dance", "Partner Dance", 600, "Start dancing; a friend who joins in dances the routine with you."),
    ("duo_snowball", "Snowball Fight", 550, "Get ready to throw; with a friend it turns into a snowball fight."),
    ("duo_toast", "Cheers", 450, "Raise your mug and clink it with a friend's."),
    ("duo_duel", "Duel Salute", 500, "Raise your sword; with a friend you salute and bow to each other."),
    ("duo_rps", "Rock Paper Scissors", 500, "Shake your fist; play a round with a friend who does the same."),
    ("duo_secret", "Secret Handshake", 600, "Start your secret handshake; a friend who knows it finishes it with you."),
    ("duo_selfie", "Selfie", 500, "Hold up your phone; lean in for a selfie with a friend."),
    ("duo_teamcheer", "Team Cheer", 500, "Fist in the air; jump and cheer together with a friend."),
    ("duo_armwrestle", "Arm Wrestle", 550, "Lean in with your arm out; wrestle a friend who does the same."),
    ("duo_pattycake", "Pat-a-cake", 450, "Hands up; clap a pat-a-cake rhyme with a friend."),
    ("duo_carol", "Carol Singing", 550, "Open your songbook; sing a carol with a friend, swaying together."),
    ("duo_waltz", "Waltz", 600, "Offer your hand; waltz and dip with a friend."),
    ("duo_heart", "Heart Shape", 500, "Make half a heart with your arms; a friend makes the other half."),
    ("duo_backtoback", "Back to Back", 450, "Cross your arms; stand back to back with a friend, looking cool."),
    ("duo_celebrate", "Celebrate", 500, "Fists up; spin-jump and celebrate with a friend."),
]


def main():
    items = json.loads(CATALOG.read_text(encoding="utf-8"))
    by_id = {i["id"]: i for i in items}
    new = []
    for slot, (count, bases) in EDITIONS.items():
        made = 0
        for n, base in enumerate(bases):
            b = by_id[base]
            # two themes per base until the slot has its count, skipping themes the base's name already has
            for k in range(2):
                if made >= count:
                    break
                theme = ORDER[(n * 5 + k * 7) % len(ORDER)]
                word, phrase = THEMES[theme]
                if word.lower() in b["name"].lower() or theme in base:
                    theme = ORDER[(n * 5 + k * 7 + 3) % len(ORDER)]
                    word, phrase = THEMES[theme]
                desc = b["description"].rstrip(".") + f". {word} edition: {phrase}."
                new.append({"id": f"{base}_{theme}", "slot": slot, "name": f"{word} {b['name']}",
                            "price": min(1300, round((b["price"] + 100) / 50) * 50), "description": desc})
                made += 1
        assert made == count, (slot, made)
    for cid, slot, name, price, desc in WONDER:
        new.append({"id": cid, "slot": slot, "name": name, "price": price, "description": desc})
    for cid, name, price, desc, anim in CAPES:
        e = {"id": cid, "slot": "cape", "name": name, "price": price, "description": desc}
        if anim:
            e["animated"] = True
        new.append(e)
    for cid, name, price, desc in SOLO + DUO:
        new.append({"id": cid, "slot": "emote", "name": name, "price": price, "description": desc})
    added = [e for e in new if e["id"] not in by_id]
    CATALOG.write_text("[\n" + ",\n".join("  " + json.dumps(i, ensure_ascii=False) for i in items + added) + "\n]\n",
                       encoding="utf-8", newline="\n")
    print(f"added {len(added)} items, catalog has {len(items) + len(added)}")


if __name__ == "__main__":
    main()
