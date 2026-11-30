"""Generates the 25 emote animations (assets/rclient/emotes/<id>.json, read by EmoteParser.java).
Run: python tools/gen_emotes.py

Times are ticks (20 per second). rot is degrees added to the bone (x = forward/back swing, y = turn, z = sideways),
offset is model px (y down). Bones: head, body, rightArm, leftArm, rightLeg, leftLeg. Arms raised up front:
x about -170; rightArm z > 0 swings it out to the side, leftArm z < 0.
"""
import json
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "rclient", "emotes")


def k(t, rot=(0, 0, 0), off=(0, 0, 0)):
    return {"t": t, "rot": list(rot), "offset": list(off)}


def rest(t):
    return k(t)


def emote(length, loop=False, **tracks):
    return {"length": length, "loop": loop, "tracks": tracks}


def repeat(frames, times, period, start=0, end_rest=None):
    """frames: [(dt, rot, off), ...] within one period, repeated `times` times starting at `start`."""
    out = [rest(start)] if start > 0 else []
    for n in range(times):
        for dt, rot, off in frames:
            out.append(k(start + n * period + dt, rot, off))
    if end_rest is not None:
        out.append(rest(end_rest))
    # keys must be strictly increasing
    clean, last = [], -1
    for key in out:
        if key["t"] > last:
            clean.append(key)
            last = key["t"]
    return clean


E = {
    "emote_wave": emote(40,
        rightArm=[rest(0), k(6, (-150, 0, 25)), k(12, (-150, 0, -5)), k(18, (-150, 0, 25)), k(24, (-150, 0, -5)), k(30, (-150, 0, 25)), rest(40)],
        head=[rest(0), k(8, (0, 0, -8)), k(32, (0, 0, -8)), rest(40)]),
    "emote_robot": emote(40, loop=True,
        rightArm=[k(0, (-90, 0, 0)), k(10, (-90, 0, 0)), k(20, (0, 0, 0)), k(30, (0, 0, 0)), k(40, (-90, 0, 0))],
        leftArm=[k(0, (0, 0, 0)), k(10, (0, 0, 0)), k(20, (-90, 0, 0)), k(30, (-90, 0, 0)), k(40, (0, 0, 0))],
        head=[k(0, (0, 30, 0)), k(10, (0, 30, 0)), k(20, (0, -30, 0)), k(30, (0, -30, 0)), k(40, (0, 30, 0))],
        body=[k(0, (0, 10, 0)), k(20, (0, -10, 0)), k(40, (0, 10, 0))]),
    "emote_disco": emote(24, loop=True,
        rightArm=[k(0, (-170, 0, 30)), k(12, (20, 0, -30)), k(24, (-170, 0, 30))],
        leftArm=[k(0, (0, 0, -10)), k(12, (0, 0, -10)), k(24, (0, 0, -10))],
        body=[k(0, (0, 0, 5)), k(12, (0, 0, -5)), k(24, (0, 0, 5))],
        head=[k(0, (0, 0, 8)), k(12, (0, 0, -8)), k(24, (0, 0, 8))]),
    "emote_spin": emote(24,
        body=[rest(0), k(12, (0, 180, 0)), k(23, (0, 355, 0)), rest(24)],
        head=[rest(0), k(12, (0, 180, 0)), k(23, (0, 355, 0)), rest(24)],
        rightArm=[rest(0), k(6, (0, 0, 70)), k(18, (0, 0, 70)), rest(24)],
        leftArm=[rest(0), k(6, (0, 0, -70)), k(18, (0, 0, -70)), rest(24)]),
    "emote_clap": emote(40,
        rightArm=repeat([(0, (-70, -35, 0), (0, 0, 0)), (4, (-70, -10, 0), (0, 0, 0))], 4, 8, 4, end_rest=40),
        leftArm=repeat([(0, (-70, 35, 0), (0, 0, 0)), (4, (-70, 10, 0), (0, 0, 0))], 4, 8, 4, end_rest=40)),
    "emote_bow": emote(40,
        body=[rest(0), k(10, (35, 0, 0), (0, 1, -2)), k(28, (35, 0, 0), (0, 1, -2)), rest(40)],
        head=[rest(0), k(10, (40, 0, 0), (0, 2, -5)), k(28, (40, 0, 0), (0, 2, -5)), rest(40)],
        rightArm=[rest(0), k(10, (20, 0, 0), (0, 1, -4)), k(28, (20, 0, 0), (0, 1, -4)), rest(40)],
        leftArm=[rest(0), k(10, (20, 0, 0), (0, 1, -4)), k(28, (20, 0, 0), (0, 1, -4)), rest(40)]),
    "emote_salute": emote(40,
        rightArm=[rest(0), k(6, (-130, -40, 0)), k(30, (-130, -40, 0)), rest(40)],
        head=[rest(0), k(6, (-5, 0, 0)), k(30, (-5, 0, 0)), rest(40)]),
    "emote_facepalm": emote(50,
        rightArm=[rest(0), k(10, (-120, -35, 0)), k(40, (-120, -35, 0)), rest(50)],
        head=[rest(0), k(10, (25, 0, 0)), k(20, (25, 10, 0)), k(30, (25, -10, 0)), k(40, (25, 0, 0)), rest(50)]),
    "emote_cheer": emote(40,
        rightArm=repeat([(0, (-170, 0, 25), (0, 0, 0)), (5, (-150, 0, 10), (0, 0, 0))], 3, 10, 2, end_rest=40),
        leftArm=repeat([(0, (-170, 0, -25), (0, 0, 0)), (5, (-150, 0, -10), (0, 0, 0))], 3, 10, 2, end_rest=40),
        head=[rest(0), k(4, (-15, 0, 0)), k(34, (-15, 0, 0)), rest(40)]),
    "emote_sit": emote(40, loop=True,
        body=[k(0, (0, 0, 0), (0, 10, 0)), k(40, (0, 0, 0), (0, 10, 0))],
        head=[k(0, (0, 0, 0), (0, 10, 0)), k(40, (0, 0, 0), (0, 10, 0))],
        rightArm=[k(0, (-20, 0, 5), (0, 10, 0)), k(40, (-20, 0, 5), (0, 10, 0))],
        leftArm=[k(0, (-20, 0, -5), (0, 10, 0)), k(40, (-20, 0, -5), (0, 10, 0))],
        rightLeg=[k(0, (-90, 10, 0), (0, 10, 0)), k(40, (-90, 10, 0), (0, 10, 0))],
        leftLeg=[k(0, (-90, -10, 0), (0, 10, 0)), k(40, (-90, -10, 0), (0, 10, 0))]),
    "emote_shrug": emote(30,
        rightArm=[rest(0), k(8, (-40, 0, 40)), k(22, (-40, 0, 40)), rest(30)],
        leftArm=[rest(0), k(8, (-40, 0, -40)), k(22, (-40, 0, -40)), rest(30)],
        head=[rest(0), k(8, (0, 0, 12)), k(22, (0, 0, 12)), rest(30)],
        body=[rest(0), k(8, (0, 0, 0), (0, -0.5, 0)), k(22, (0, 0, 0), (0, -0.5, 0)), rest(30)]),
    "emote_point": emote(40,
        rightArm=[rest(0), k(6, (-90, 0, 0)), k(32, (-90, 0, 0)), rest(40)],
        head=[rest(0), k(6, (5, 0, 0)), k(32, (5, 0, 0)), rest(40)]),
    "emote_laugh": emote(40,
        body=repeat([(0, (-10, 0, 0), (0, 0, 0)), (3, (5, 0, 0), (0, 0, 0))], 6, 6, 2, end_rest=40),
        head=repeat([(0, (-25, 0, 0), (0, 0, 0)), (3, (-10, 0, 0), (0, 0, 0))], 6, 6, 2, end_rest=40),
        rightArm=[rest(0), k(4, (-30, 0, 20)), k(36, (-30, 0, 20)), rest(40)],
        leftArm=[rest(0), k(4, (-30, 0, -20)), k(36, (-30, 0, -20)), rest(40)]),
    "emote_cry": emote(50,
        rightArm=[rest(0), k(8, (-130, -30, 0)), k(42, (-130, -30, 0)), rest(50)],
        leftArm=[rest(0), k(8, (-130, 30, 0)), k(42, (-130, 30, 0)), rest(50)],
        head=repeat([(0, (25, 0, 4), (0, 0, 0)), (4, (25, 0, -4), (0, 0, 0))], 4, 8, 8, end_rest=50)),
    "emote_think": emote(50,
        rightArm=[rest(0), k(8, (-115, -40, 0)), k(42, (-115, -40, 0)), rest(50)],
        leftArm=[rest(0), k(8, (-50, 40, 0)), k(42, (-50, 40, 0)), rest(50)],
        head=[rest(0), k(8, (-10, 0, 10)), k(25, (-10, 20, 10)), k(42, (-10, 0, 10)), rest(50)]),
    "emote_thumbs": emote(30,
        rightArm=[rest(0), k(6, (-80, 0, -10)), k(24, (-80, 0, -10)), rest(30)],
        head=[rest(0), k(6, (0, 0, 8)), k(24, (0, 0, 8)), rest(30)]),
    "emote_jacks": emote(16, loop=True,
        rightArm=[k(0, (0, 0, 10)), k(8, (0, 0, 170)), k(16, (0, 0, 10))],
        leftArm=[k(0, (0, 0, -10)), k(8, (0, 0, -170)), k(16, (0, 0, -10))],
        rightLeg=[k(0, (0, 0, 0)), k(8, (0, 0, 20)), k(16, (0, 0, 0))],
        leftLeg=[k(0, (0, 0, 0)), k(8, (0, 0, -20)), k(16, (0, 0, 0))],
        body=[k(0, (0, 0, 0)), k(8, (0, 0, 0), (0, -2, 0)), k(16, (0, 0, 0))],
        head=[k(0, (0, 0, 0)), k(8, (0, 0, 0), (0, -2, 0)), k(16, (0, 0, 0))]),
    "emote_pushups": emote(20, loop=True,
        body=[k(0, (90, 0, 0), (0, 14, 2)), k(10, (90, 0, 0), (0, 17, 2)), k(20, (90, 0, 0), (0, 14, 2))],
        head=[k(0, (0, 0, 0), (0, 14, -10)), k(10, (0, 0, 0), (0, 17, -10)), k(20, (0, 0, 0), (0, 14, -10))],
        rightArm=[k(0, (0, 0, 0), (0, 14, -10)), k(10, (0, 0, 0), (0, 15, -10)), k(20, (0, 0, 0), (0, 14, -10))],
        leftArm=[k(0, (0, 0, 0), (0, 14, -10)), k(10, (0, 0, 0), (0, 15, -10)), k(20, (0, 0, 0), (0, 14, -10))],
        rightLeg=[k(0, (90, 0, 0), (0, 2, 12)), k(10, (90, 0, 0), (0, 3, 12)), k(20, (90, 0, 0), (0, 2, 12))],
        leftLeg=[k(0, (90, 0, 0), (0, 2, 12)), k(10, (90, 0, 0), (0, 3, 12)), k(20, (90, 0, 0), (0, 2, 12))]),
    "emote_meditate": emote(60, loop=True,
        body=[k(0, (0, 0, 0), (0, 8, 0)), k(30, (0, 0, 0), (0, 7, 0)), k(60, (0, 0, 0), (0, 8, 0))],
        head=[k(0, (5, 0, 0), (0, 8, 0)), k(30, (5, 0, 0), (0, 7, 0)), k(60, (5, 0, 0), (0, 8, 0))],
        rightArm=[k(0, (-40, 0, 20), (0, 8, 0)), k(30, (-40, 0, 20), (0, 7, 0)), k(60, (-40, 0, 20), (0, 8, 0))],
        leftArm=[k(0, (-40, 0, -20), (0, 8, 0)), k(30, (-40, 0, -20), (0, 7, 0)), k(60, (-40, 0, -20), (0, 8, 0))],
        rightLeg=[k(0, (-90, 40, 0), (0, 8, 0)), k(60, (-90, 40, 0), (0, 8, 0))],
        leftLeg=[k(0, (-90, -40, 0), (0, 8, 0)), k(60, (-90, -40, 0), (0, 8, 0))]),
    "emote_heart": emote(40,
        rightArm=[rest(0), k(8, (-150, -30, 0)), k(32, (-150, -30, 0)), rest(40)],
        leftArm=[rest(0), k(8, (-150, 30, 0)), k(32, (-150, 30, 0)), rest(40)],
        head=[rest(0), k(8, (0, 0, 6)), k(20, (0, 0, -6)), k(32, (0, 0, 6)), rest(40)]),
    "emote_yawn": emote(50,
        rightArm=[rest(0), k(10, (-170, 0, 20)), k(35, (-170, 0, 20)), rest(50)],
        leftArm=[rest(0), k(10, (-170, 0, -20)), k(35, (-170, 0, -20)), rest(50)],
        head=[rest(0), k(10, (-30, 0, 0)), k(35, (-30, 0, 0)), rest(50)],
        body=[rest(0), k(10, (-8, 0, 0)), k(35, (-8, 0, 0)), rest(50)]),
    "emote_guitar": emote(16, loop=True,
        rightArm=[k(0, (-50, -20, 0)), k(4, (-30, -20, 0)), k(8, (-50, -20, 0)), k(12, (-30, -20, 0)), k(16, (-50, -20, 0))],
        leftArm=[k(0, (-80, 40, 0)), k(8, (-75, 40, 0)), k(16, (-80, 40, 0))],
        head=[k(0, (10, 0, 0)), k(4, (-10, 0, 0)), k(8, (10, 0, 0)), k(12, (-10, 0, 0)), k(16, (10, 0, 0))],
        body=[k(0, (-5, 0, 0)), k(8, (-10, 0, 0)), k(16, (-5, 0, 0))]),
    "emote_flex": emote(40,
        rightArm=[rest(0), k(8, (-90, 0, 90)), k(12, (-150, 0, 90)), k(32, (-150, 0, 90)), rest(40)],
        leftArm=[rest(0), k(8, (-90, 0, -90)), k(12, (-150, 0, -90)), k(32, (-150, 0, -90)), rest(40)],
        head=[rest(0), k(10, (0, 15, 0)), k(32, (0, -15, 0)), rest(40)]),
    "emote_nap": emote(80, loop=True,
        body=[k(0, (-90, 0, 0), (0, 20, 6)), k(80, (-90, 0, 0), (0, 20, 6))],
        head=[k(0, (-90, 0, 0), (0, 20, 6)), k(40, (-90, 0, 0), (0, 19.5, 6)), k(80, (-90, 0, 0), (0, 20, 6))],
        rightArm=[k(0, (-90, 0, 0), (0, 20, 6)), k(80, (-90, 0, 0), (0, 20, 6))],
        leftArm=[k(0, (-90, 0, 0), (0, 20, 6)), k(80, (-90, 0, 0), (0, 20, 6))],
        rightLeg=[k(0, (-90, 0, 0), (0, 10, 18)), k(80, (-90, 0, 0), (0, 10, 18))],
        leftLeg=[k(0, (-90, 0, 0), (0, 10, 18)), k(80, (-90, 0, 0), (0, 10, 18))]),
    "emote_victory": emote(30,
        body=[rest(0), k(6, (0, 0, 0), (0, -6, 0)), k(12, (0, 0, 0)), k(18, (0, 0, 0), (0, -6, 0)), rest(24), rest(30)],
        head=[rest(0), k(6, (-20, 0, 0), (0, -6, 0)), k(12, (-20, 0, 0)), k(18, (-20, 0, 0), (0, -6, 0)), rest(30)],
        rightArm=[rest(0), k(6, (-170, 0, 30), (0, -6, 0)), k(12, (-170, 0, 30)), k(18, (-170, 0, 30), (0, -6, 0)), rest(30)],
        leftArm=[rest(0), k(6, (-170, 0, -30), (0, -6, 0)), k(12, (-170, 0, -30)), k(18, (-170, 0, -30), (0, -6, 0)), rest(30)],
        rightLeg=[rest(0), k(6, (0, 0, 0), (0, -6, 0)), k(12, (0, 0, 0)), k(18, (0, 0, 0), (0, -6, 0)), rest(30)],
        leftLeg=[rest(0), k(6, (0, 0, 0), (0, -6, 0)), k(12, (0, 0, 0)), k(18, (0, 0, 0), (0, -6, 0)), rest(30)]),
}


def main():
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "cosmetics", "catalog.json"), encoding="utf-8") as f:
        ids = [i["id"] for i in json.load(f) if i["slot"] == "emote"]
    missing = [i for i in ids if i not in E]
    if missing:
        raise SystemExit(f"no animation for: {missing}")
    os.makedirs(OUT, exist_ok=True)
    for cid in ids:
        e = dict(E[cid])
        e = {"id": cid, **e}
        for bone, keys in e["tracks"].items():
            ts = [key["t"] for key in keys]
            assert ts == sorted(set(ts)) and ts[-1] <= e["length"], (cid, bone, ts)
        with open(os.path.join(OUT, cid + ".json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(e, f, separators=(",", ":"))
    print(f"made {len(ids)} emotes")


if __name__ == "__main__":
    main()
