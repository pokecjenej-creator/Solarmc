"""Adds the 1.0.46 Legends collection to catalog.json (run once; running it again changes nothing):
100 new shapes and 100 colour editions of them (4 themes for each of 25 shapes).
    python add_1046.py
Models are built by mod/tools/gen_cosmetics.py (shapes in mod/tools/legends.py, editions "<base>_<theme>").
"""
import json
from pathlib import Path

from add_1045 import THEMES

HERE = Path(__file__).resolve().parent
CATALOG = HERE / "catalog.json"

LEGENDS = [
    # hats
    ("hat_viking", "hat", "Viking Helm", 650, "An iron helm with a nose guard and two curved horns"),
    ("hat_pharaoh", "hat", "Pharaoh Crown", 750, "A striped golden headdress with a glowing jewel on the brow"),
    ("hat_samurai", "hat", "Samurai Kabuto", 750, "A lacquered helmet with wide side guards and glowing golden crests"),
    ("hat_graduation", "hat", "Graduation Cap", 450, "A square mortarboard with a tassel that swings as you move"),
    ("hat_propeller", "hat", "Propeller Beanie", 450, "A striped cap with a propeller that never stops spinning"),
    ("hat_halo", "hat", "Halo", 600, "A ring of soft light floating above your head"),
    ("hat_devil_horns", "hat", "Devil Horns", 500, "Two curved red horns with glowing tips"),
    ("hat_top_hat", "hat", "Top Hat", 550, "A tall black hat with a band and a little shining gem"),
    ("hat_sombrero", "hat", "Sombrero", 550, "A very wide straw hat trimmed with red and green bobbles"),
    ("hat_bunny_ears", "hat", "Bunny Ears", 400, "Two long fluffy ears that bounce as you walk"),
    ("hat_cat_ears", "hat", "Cat Ears", 400, "Pointy cat ears on a headband that twitch now and then"),
    ("hat_headphones", "hat", "Headphones", 500, "Big headphones with lights that pulse to the beat"),
    ("hat_miner", "hat", "Miner Helmet", 450, "A hard hat with a bright lamp on the front"),
    ("hat_straw", "hat", "Straw Hat", 400, "A summer straw hat with a red band and a flower"),
    ("hat_wizard", "hat", "Wizard Hat", 650, "A tall drooping hat with twinkling stars"),
    ("hat_cloud", "hat", "Drizzle Cloud", 600, "A little cloud that floats over you and drips glowing rain"),
    ("hat_antennae", "hat", "Antennae", 400, "Two wobbly antennae with glowing tips"),
    ("hat_mohawk", "hat", "Mohawk", 450, "A tall spiky mohawk in two bright colours"),
    ("hat_lightbulb", "hat", "Bright Idea", 500, "A glowing light bulb bobbing over your head"),
    ("hat_dino_spikes", "hat", "Dino Spikes", 450, "A row of spikes from your forehead to the back of your neck"),
    # back
    ("wings_angel", "back", "Angel Wings", 950, "Big white feathered wings with a soft glow"),
    ("wings_galaxy", "back", "Galaxy Wings", 1000, "Wings cut from the night sky, full of stars"),
    ("wings_morpho", "back", "Morpho Wings", 900, "Bright blue butterfly wings with white spots"),
    ("wings_hornet", "back", "Hornet Wings", 700, "Four see-through wings that buzz very fast"),
    ("wings_lava", "back", "Lava Wings", 1000, "Dark rock shards cracked open with glowing lava"),
    ("wings_sky", "back", "Sky Wings", 850, "Wings made of fluffy clouds with blue sparks"),
    ("wings_holo", "back", "Hologram Wings", 950, "See-through pixel wings that shimmer cyan and violet"),
    ("wings_owl", "back", "Owl Wings", 800, "Brown speckled owl wings that flap softly"),
    ("wings_ghost", "back", "Ghost Wings", 850, "Pale see-through wings that drift like mist"),
    ("wings_circuit", "back", "Circuit Wings", 950, "Metal wing plates with green circuit lights"),
    ("pack_skateboard", "back", "Skateboard", 550, "A skateboard strapped to your back, wheels and all"),
    ("pack_surfboard", "back", "Surfboard", 550, "A long striped surfboard with a fin"),
    ("pack_shield", "back", "Knight Shield", 650, "A blue and gold shield with a glowing gem"),
    ("pack_teddy", "back", "Teddy Bear", 600, "A teddy bear hugging your back and waving its arms"),
    ("pack_drum", "back", "Marching Drum", 600, "A red drum with sticks that keep tapping"),
    ("pack_battery", "back", "Battery Pack", 650, "A big battery whose green cells charge up and down"),
    ("pack_balloons", "back", "Balloons", 500, "Three balloons tied to your back, swaying on their strings"),
    ("pack_katanas", "back", "Twin Katanas", 750, "Two swords crossed on your back"),
    ("pack_trophy", "back", "Champion Trophy", 800, "A sparkling golden cup for the winner"),
    ("pack_hourglass", "back", "Hourglass", 700, "A glass hourglass with glowing sand, rocking gently"),
    # pets
    ("pet_panda", "pet", "Panda", 700, "A round black and white panda that floats by your shoulder"),
    ("pet_koala", "pet", "Koala", 650, "A sleepy grey koala with fluffy round ears"),
    ("pet_pig", "pet", "Piglet", 550, "A little pink pig with a curly puff of a tail"),
    ("pet_lion", "pet", "Lion Cub", 750, "A golden lion cub with a big fluffy mane"),
    ("pet_hamster", "pet", "Hamster", 550, "A chubby hamster that bounces happily"),
    ("pet_raccoon", "pet", "Raccoon", 650, "A raccoon with a striped fluffy tail"),
    ("pet_wolf_pup", "pet", "Wolf Pup", 700, "A grey wolf pup with bright blue eyes"),
    ("pet_red_panda", "pet", "Red Panda", 700, "A rusty red panda with a ringed tail"),
    ("pet_duckling", "pet", "Duckling", 500, "A yellow duckling flapping its tiny wings"),
    ("pet_parrot", "pet", "Parrot", 650, "A red, blue and yellow parrot that flutters along"),
    ("pet_ladybug", "pet", "Ladybug", 500, "A spotted ladybug with buzzing see-through wings"),
    ("pet_hedgehog", "pet", "Hedgehog", 600, "A spiky little hedgehog with a pale face"),
    ("pet_dino", "pet", "Baby Dino", 750, "A green baby dinosaur with orange back spikes"),
    ("pet_octopus", "pet", "Octopus", 700, "A purple octopus waving six wiggly arms"),
    ("pet_seal", "pet", "Seal Pup", 650, "A grey seal pup clapping its flippers"),
    ("pet_fish", "pet", "Clownfish", 550, "An orange striped fish swimming through the air"),
    ("pet_crescent", "pet", "Sleepy Moon", 800, "A glowing crescent moon with a sleepy face"),
    ("pet_mushroom", "pet", "Mushroom Buddy", 600, "A red-capped mushroom with little feet"),
    ("pet_cupcake", "pet", "Cupcake", 550, "A pink-frosted cupcake with a glowing cherry"),
    ("pet_heart", "pet", "Beating Heart", 650, "A glowing heart that spins and beats"),
    # auras
    ("aura_bubble_ring", "aura", "Bubble Ring", 600, "Soap bubbles floating in a ring around you"),
    ("aura_music_notes", "aura", "Music Notes", 650, "Notes dancing around you as they circle"),
    ("aura_love_orbit", "aura", "Love Orbit", 600, "Little pink hearts circling you"),
    ("aura_lightning", "aura", "Lightning Ring", 800, "Yellow sparks of lightning crackling around you"),
    ("aura_arcane", "aura", "Arcane Seals", 750, "Spinning violet magic seals at your feet"),
    ("aura_feathers", "aura", "Falling Feathers", 600, "White feathers drifting slowly around you"),
    ("aura_paper_planes", "aura", "Paper Planes", 550, "Paper planes gliding in circles around you"),
    ("aura_diamonds", "aura", "Diamond Orbit", 850, "Shining diamonds spinning around you"),
    ("aura_glowbugs", "aura", "Glowbugs", 650, "Tiny yellow-green lights drifting around you"),
    ("aura_planets", "aura", "Planets", 900, "Small orange and blue planets orbiting you"),
    ("aura_maple", "aura", "Maple Leaves", 550, "Red and orange autumn leaves swirling around you"),
    ("aura_dna", "aura", "DNA Helix", 750, "A glowing cyan and pink double helix"),
    ("aura_prism_gems", "aura", "Prism Gems", 800, "Colourful checkered gems turning around you"),
    ("aura_shooting_stars", "aura", "Shooting Stars", 850, "Stars with glowing tails racing around you"),
    ("aura_ash", "aura", "Ash Cloud", 500, "Grey flakes of ash drifting slowly around you"),
    # boots
    ("boots_lava_walk", "boots", "Lava Walkers", 700, "Dark boots that leave glowing embers behind"),
    ("boots_nimbus", "boots", "Nimbus", 700, "Walk on little fluffy clouds"),
    ("boots_sneakers", "boots", "Sneakers", 450, "Clean white sneakers with blue soles"),
    ("boots_thrusters", "boots", "Thrusters", 750, "Metal boots with blue jet flames at the heel"),
    ("boots_slippers", "boots", "Bunny Slippers", 450, "Fuzzy pink slippers with floppy ears"),
    ("boots_hermes", "boots", "Winged Sandals", 750, "Golden sandals with small glowing wings"),
    ("boots_amethyst", "boots", "Amethyst Boots", 700, "Dark boots with purple crystals growing on them"),
    ("boots_hover", "boots", "Hover Rings", 800, "Boots with a glowing ring spinning under them"),
    ("boots_flower", "boots", "Flower Steps", 550, "Green boots ringed with bobbing flowers"),
    ("boots_pixel_trail", "boots", "Pixel Trail", 650, "Boots that leave a trail of pink and cyan pixels"),
    ("boots_dino", "boots", "Dino Feet", 500, "Big green dinosaur feet with claws"),
    ("boots_music", "boots", "Music Steps", 600, "Black boots that leave golden notes behind"),
    # face
    ("face_round_glasses", "face", "Round Glasses", 350, "Round brown glasses for a smart look"),
    ("face_aviators", "face", "Aviators", 450, "Gold aviator sunglasses with brown lenses"),
    ("face_whiskers", "face", "Whiskers", 300, "A pink cat nose and whiskers"),
    ("face_curly_moustache", "face", "Curly Moustache", 350, "A fancy moustache with curled ends"),
    ("face_bubble_gum", "face", "Bubble Gum", 350, "A pink bubble that keeps growing and shrinking"),
    ("face_eye_patch", "face", "Pirate Patch", 350, "A pirate's black eye patch"),
    ("face_cyber_eye", "face", "Cyber Eye", 550, "A metal eyepiece with a glowing red lens"),
    ("face_masquerade", "face", "Masquerade Mask", 600, "A sparkly purple mask with golden trim"),
    ("face_diving_mask", "face", "Diving Mask", 450, "A yellow diving mask with a snorkel"),
    ("face_hockey_mask", "face", "Hockey Mask", 500, "A white hockey mask with red marks"),
    ("face_bandaid", "face", "Plaster", 250, "A plaster on your cheek"),
    ("face_cheek_hearts", "face", "Cheek Hearts", 350, "Two glowing hearts on your cheeks"),
    ("face_laser_visor", "face", "Laser Visor", 600, "A dark visor with a glowing red laser line"),
]

# 25 shapes get 4 themed editions each
EDITION_BASES = {
    "hat": ["hat_viking", "hat_halo", "hat_top_hat", "hat_wizard", "hat_headphones", "hat_cat_ears"],
    "back": ["wings_angel", "wings_galaxy", "wings_morpho", "wings_lava", "wings_circuit", "pack_balloons"],
    "pet": ["pet_panda", "pet_lion", "pet_wolf_pup", "pet_dino", "pet_octopus"],
    "aura": ["aura_diamonds", "aura_lightning", "aura_planets"],
    "boots": ["boots_hover", "boots_thrusters", "boots_nimbus"],
    "face": ["face_aviators", "face_laser_visor"],
}
ORDER = list(THEMES)


def editions():
    by_id = {e[0]: e for e in LEGENDS}
    out = []
    n = 0
    for slot, bases in EDITION_BASES.items():
        for base in bases:
            _, s, name, price, desc = by_id[base]
            assert s == slot, base
            for k in range(4):
                theme = ORDER[(n * 5 + k * 3) % len(ORDER)]
                word, phrase = THEMES[theme]
                out.append({"id": f"{base}_{theme}", "slot": slot, "name": f"{word} {name}",
                            "price": min(1300, round((price + 100) / 50) * 50),
                            "description": desc.rstrip(".") + f". {word} edition: {phrase}."})
            n += 1
    return out


def main():
    items = json.loads(CATALOG.read_text(encoding="utf-8"))
    by_id = {i["id"]: i for i in items}
    new = [{"id": c, "slot": s, "name": n, "price": p, "description": d + "."} for c, s, n, p, d in LEGENDS]
    new += editions()
    assert len({e["id"] for e in new}) == 200, len({e["id"] for e in new})
    added = [e for e in new if e["id"] not in by_id]
    CATALOG.write_text("[\n" + ",\n".join("  " + json.dumps(i, ensure_ascii=False) for i in items + added) + "\n]\n",
                       encoding="utf-8", newline="\n")
    print(f"added {len(added)} items, catalog has {len(items) + len(added)}")


if __name__ == "__main__":
    main()
