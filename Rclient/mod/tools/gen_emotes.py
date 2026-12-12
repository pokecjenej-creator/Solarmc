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



# ---------------------------------------------------------------- duo emotes (DuoEmotes.java)
# "duo_x" is the invitation (loops until someone close plays the same one); "duo_x_go" is what both players then do
# together. Frames are whole-body poses: {bone: rot} or {bone: (rot, offset)}; bones left out are at rest.

BONES = ("head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg")


def seq(length, frames, loop=False):
    """frames: [(t, {bone: rot | (rot, off)}), ...] with t increasing. Every bone gets a key at every frame."""
    tracks = {b: [] for b in BONES}
    for t, pose in frames:
        for b in BONES:
            v = pose.get(b, (0, 0, 0))
            rot, off = (v if isinstance(v[0], (tuple, list)) else (v, (0, 0, 0)))
            tracks[b].append(k(t, rot, off))
    used = {b: keys for b, keys in tracks.items() if any(any(key["rot"]) or any(key["offset"]) for key in keys)}
    return {"length": length, "loop": loop, "tracks": used}


def up(dy):
    """The same lift for every bone (a hop)."""
    return {b: ((0, 0, 0), (0, -dy, 0)) for b in BONES}


def lift(pose, dy):
    out = dict(pose)
    for b in BONES:
        v = out.get(b, (0, 0, 0))
        rot, off = (v if isinstance(v[0], (tuple, list)) else (v, (0, 0, 0)))
        out[b] = (rot, (off[0], off[1] - dy, off[2]))
    return out


def invite(*poses, length=40):
    """A looping invitation swinging between poses (first pose again at the end)."""
    n = len(poses)
    frames = [(round(i * length / n), p) for i, p in enumerate(poses)] + [(length, poses[0])]
    return seq(length, frames, loop=True)


HOLD = {"rightArm": (-60, 0, 0), "leftArm": (-60, 0, 0)}
D = {
    # Gift Swap: hold out a present, swap, lift it up and hop
    "duo_gift": invite(HOLD, lift({**HOLD, "head": (8, 0, 0)}, 1)),
    "duo_gift_go": seq(60, [(0, HOLD), (10, {"rightArm": (-95, 0, 0), "leftArm": (-95, 0, 0), "body": (12, 0, 0)}),
                            (18, {"rightArm": (-100, 0, -10), "leftArm": (-100, 0, 10), "body": (14, 0, 0)}),
                            (26, {"rightArm": (-45, 0, 0), "leftArm": (-45, 0, 0), "head": (20, 0, 0)}),
                            (32, lift({"rightArm": (-170, 0, 20), "leftArm": (-170, 0, -20), "head": (-20, 0, 0)}, 5)),
                            (40, {"rightArm": (-170, 0, 20), "leftArm": (-170, 0, -20)}),
                            (48, lift({"rightArm": (-160, 0, 30), "leftArm": (-160, 0, -30)}, 3)), (60, {})]),
    # High Five
    "duo_highfive": invite({"rightArm": (-150, 0, 10)}, {"rightArm": (-160, 0, 20), "head": (-8, 0, 0)}),
    "duo_highfive_go": seq(36, [(0, {"rightArm": (-150, 0, 10)}), (6, {"rightArm": (-120, 0, 30), "body": (0, -10, 0)}),
                                (10, {"rightArm": (-165, 0, -5), "body": (6, 10, 0)}),
                                (16, lift({"rightArm": (-170, 0, 30), "leftArm": (-30, 0, -20)}, 4)),
                                (24, {"rightArm": (-40, 0, 10)}), (36, {})]),
    # Hug: open arms, wrap, sway
    "duo_hug": invite({"rightArm": (-80, 0, 50), "leftArm": (-80, 0, -50)}, {"rightArm": (-85, 0, 60), "leftArm": (-85, 0, -60), "head": (-6, 0, 0)}),
    "duo_hug_go": seq(48, [(0, {"rightArm": (-80, 0, 50), "leftArm": (-80, 0, -50)}),
                           (8, {"rightArm": (-90, 0, -20), "leftArm": (-90, 0, 20), "body": (10, 0, 0), "head": (10, 0, 0)}),
                           (18, {"rightArm": (-90, 0, -25), "leftArm": (-90, 0, 25), "body": (10, 0, 6), "head": (10, 0, 8)}),
                           (28, {"rightArm": (-90, 0, -25), "leftArm": (-90, 0, 25), "body": (10, 0, -6), "head": (10, 0, -8)}),
                           (38, {"rightArm": (-90, 0, -20), "leftArm": (-90, 0, 20), "body": (8, 0, 0)}), (48, {})]),
    # Handshake: shake three times, then a nod
    "duo_handshake": invite({"rightArm": (-70, 0, -5)}, {"rightArm": (-75, 0, -8), "head": (6, 0, 0)}),
    "duo_handshake_go": seq(40, [(0, {"rightArm": (-70, 0, -5)}), (5, {"rightArm": (-85, 0, -5)}), (10, {"rightArm": (-60, 0, -5)}),
                                 (15, {"rightArm": (-85, 0, -5)}), (20, {"rightArm": (-60, 0, -5)}),
                                 (26, {"rightArm": (-75, 0, -5), "head": (18, 0, 0), "body": (8, 0, 0)}), (40, {})]),
    # Fist Bump: bump, then the fingers "explode" open
    "duo_fistbump": invite({"rightArm": (-80, 0, 0)}, {"rightArm": (-85, 0, 0), "body": (0, -6, 0)}),
    "duo_fistbump_go": seq(34, [(0, {"rightArm": (-80, 0, 0)}), (6, {"rightArm": (-60, 0, 0), "body": (0, -12, 0)}),
                                (10, {"rightArm": (-95, 0, 0), "body": (6, 8, 0)}),
                                (16, {"rightArm": (-130, 0, 60), "head": (-10, 0, 0)}), (22, {"rightArm": (-110, 0, 80)}), (34, {})]),
    # Partner Dance: side steps and arm waves in step
    "duo_dance": invite({"rightArm": (-20, 0, 40), "leftArm": (-20, 0, -40)}, lift({"rightArm": (-30, 0, 50), "leftArm": (-30, 0, -50)}, 1)),
    "duo_dance_go": seq(64, [(0, {}), (8, lift({"rightArm": (-150, 0, 30), "leftArm": (-20, 0, -20), "rightLeg": (0, 0, 15), "body": (0, 0, 6)}, 1)),
                             (16, {"rightArm": (-20, 0, 20), "leftArm": (-150, 0, -30), "leftLeg": (0, 0, -15), "body": (0, 0, -6)}),
                             (24, lift({"rightArm": (-150, 0, 30), "leftArm": (-20, 0, -20), "rightLeg": (0, 0, 15), "body": (0, 0, 6)}, 1)),
                             (32, {"rightArm": (-20, 0, 20), "leftArm": (-150, 0, -30), "leftLeg": (0, 0, -15), "body": (0, 0, -6)}),
                             (40, {"rightArm": (-90, 30, 0), "leftArm": (-90, -30, 0), "body": (0, 25, 0)}),
                             (48, {"rightArm": (-90, 30, 0), "leftArm": (-90, -30, 0), "body": (0, -25, 0)}),
                             (56, lift({"rightArm": (-170, 0, 25), "leftArm": (-170, 0, -25)}, 3)), (64, {})]),
    # Snowball Fight: scoop, throw, duck, throw again
    "duo_snowball": invite({"rightArm": (-20, 0, 10), "leftArm": (-40, 0, -10)}, {"rightArm": (-30, 0, 10), "leftArm": (-50, 0, -10), "head": (8, 0, 0)}),
    "duo_snowball_go": seq(50, [(0, {}), (6, {"rightArm": (-30, 0, 0), "body": (30, 0, 0), "head": (20, 0, 0)}),
                                (10, {"rightArm": (-170, 0, 10), "body": (-10, 0, 0)}), (14, {"rightArm": (-60, 0, -10), "body": (12, 0, 0)}),
                                (22, lift({"body": (20, 0, 0), "head": (25, 0, 0), "rightArm": (-120, 0, 30), "leftArm": (-120, 0, -30)}, -2)),
                                (30, {"rightArm": (-170, 0, 10), "body": (-10, 0, 0)}), (34, {"rightArm": (-60, 0, -10), "body": (12, 0, 0)}),
                                (42, lift({"rightArm": (-160, 0, 30), "leftArm": (-160, 0, -30), "head": (-15, 0, 0)}, 3)), (50, {})]),
    # Cheers: raise a mug, clink, drink
    "duo_toast": invite({"rightArm": (-110, 0, 0)}, {"rightArm": (-115, 0, 4)}),
    "duo_toast_go": seq(44, [(0, {"rightArm": (-110, 0, 0)}), (8, {"rightArm": (-130, 0, 0), "body": (0, -8, 0)}),
                             (14, {"rightArm": (-125, 0, -15), "body": (6, 6, 0)}), (22, {"rightArm": (-150, 0, -20), "head": (-30, 0, 0)}),
                             (32, {"rightArm": (-150, 0, -20), "head": (-30, 0, 0)}), (44, {})]),
    # Duel Salute: sword up, salute, bow
    "duo_duel": invite({"rightArm": (-170, 0, 0)}, {"rightArm": (-165, 0, 5), "body": (0, 5, 0)}),
    "duo_duel_go": seq(46, [(0, {"rightArm": (-170, 0, 0)}), (10, {"rightArm": (-100, 0, -30)}),
                            (20, {"rightArm": (-60, 0, -40), "body": (30, 0, 0), "head": (20, 0, 0), "leftArm": (0, 0, -20)}),
                            (32, {"rightArm": (-60, 0, -40), "body": (30, 0, 0), "head": (20, 0, 0), "leftArm": (0, 0, -20)}), (46, {})]),
    # Rock Paper Scissors: shake three times, then show
    "duo_rps": invite({"rightArm": (-60, 0, 0)}, {"rightArm": (-90, 0, 0)}, length=20),
    "duo_rps_go": seq(52, [(0, {"rightArm": (-60, 0, 0)}), (5, {"rightArm": (-110, 0, 0)}), (10, {"rightArm": (-60, 0, 0)}),
                           (15, {"rightArm": (-110, 0, 0)}), (20, {"rightArm": (-60, 0, 0)}), (25, {"rightArm": (-110, 0, 0)}),
                           (30, {"rightArm": (-80, 0, 0), "head": (15, 0, 0)}), (40, {"rightArm": (-80, 0, 0), "head": (15, 0, 0)}),
                           (46, lift({"rightArm": (-170, 0, 20), "leftArm": (-170, 0, -20)}, 2)), (52, {})]),
    # Secret Handshake: a whole routine
    "duo_secret": invite({"rightArm": (-70, 0, 0), "head": (0, 15, 0)}, {"rightArm": (-70, 0, 0), "head": (0, -15, 0)}),
    "duo_secret_go": seq(60, [(0, {"rightArm": (-70, 0, 0)}), (8, {"rightArm": (-140, 0, 10)}), (14, {"rightArm": (-60, 0, 20)}),
                              (18, {"rightArm": (-70, 0, -30), "leftArm": (-70, 0, 30)}), (26, {"rightArm": (-20, 0, 60), "leftArm": (-20, 0, -60)}),
                              (30, {"rightArm": (-90, 0, 0), "body": (0, 30, 0)}), (38, {"rightArm": (-90, 0, 0), "body": (0, -30, 0)}),
                              (44, lift({"rightArm": (-170, 0, 30), "leftArm": (-170, 0, -30), "head": (-20, 0, 0)}, 5)),
                              (52, {"rightArm": (-110, 0, 70), "leftArm": (-110, 0, -70)}), (60, {})]),
    # Selfie: one holds the phone up, both lean in with a peace sign
    "duo_selfie": invite({"rightArm": (-140, -20, 0)}, {"rightArm": (-145, -25, 0), "head": (-10, 0, 0)}),
    "duo_selfie_go": seq(44, [(0, {"rightArm": (-140, -20, 0)}),
                              (10, {"rightArm": (-150, -30, 0), "leftArm": (-130, 0, -20), "head": (-15, 0, 12), "body": (0, 0, 8)}),
                              (30, {"rightArm": (-150, -30, 0), "leftArm": (-130, 0, -20), "head": (-15, 0, 12), "body": (0, 0, 8)}),
                              (36, {"rightArm": (-60, 0, 0), "head": (10, 0, 0)}), (44, {})]),
    # Team Cheer: crouch, double jump with arms up
    "duo_teamcheer": invite({"rightArm": (-150, 0, 20)}, {"rightArm": (-170, 0, 30)}, length=20),
    "duo_teamcheer_go": seq(40, [(0, {}), (6, lift({"body": (20, 0, 0), "rightArm": (-20, 0, 0), "leftArm": (-20, 0, 0)}, -2)),
                                 (12, lift({"rightArm": (-170, 0, 25), "leftArm": (-170, 0, -25), "head": (-20, 0, 0)}, 7)),
                                 (18, {"rightArm": (-120, 0, 20), "leftArm": (-120, 0, -20)}),
                                 (22, lift({"body": (20, 0, 0)}, -2)),
                                 (28, lift({"rightArm": (-170, 0, 25), "leftArm": (-170, 0, -25), "head": (-20, 0, 0)}, 7)), (40, {})]),
    # Arm Wrestle: lean in, push back and forth, one wins
    "duo_armwrestle": invite({"rightArm": (-90, 0, -10), "body": (20, 0, 0)}, {"rightArm": (-95, 0, -10), "body": (22, 0, 0)}),
    "duo_armwrestle_go": seq(56, [(0, {"rightArm": (-90, 0, -10), "body": (20, 0, 0)}), (10, {"rightArm": (-90, 0, -25), "body": (22, 0, -4)}),
                                  (18, {"rightArm": (-90, 0, 10), "body": (22, 0, 4)}), (26, {"rightArm": (-90, 0, -25), "body": (22, 0, -4)}),
                                  (34, {"rightArm": (-90, 0, 10), "body": (22, 0, 4)}), (40, {"rightArm": (-90, 0, -40), "body": (24, 0, -6)}),
                                  (46, lift({"rightArm": (-170, 0, 20), "head": (-15, 0, 0)}, 2)), (56, {})]),
    # Pat-a-cake: alternate clapping
    "duo_pattycake": invite({"rightArm": (-90, 0, 0), "leftArm": (-90, 0, 0)}, {"rightArm": (-95, 0, 5), "leftArm": (-95, 0, -5)}, length=20),
    "duo_pattycake_go": seq(40, [(0, {"rightArm": (-90, 0, 0), "leftArm": (-90, 0, 0)}),
                                 (4, {"rightArm": (-60, 0, -15), "leftArm": (-60, 0, 15)}), (6, {"rightArm": (-100, 0, 0), "leftArm": (-100, 0, 0)}),
                                 (10, {"rightArm": (-120, 0, -20), "leftArm": (-60, 0, 15)}), (14, {"rightArm": (-100, 0, 0), "leftArm": (-100, 0, 0)}),
                                 (18, {"rightArm": (-60, 0, -15), "leftArm": (-120, 0, 20)}), (22, {"rightArm": (-100, 0, 0), "leftArm": (-100, 0, 0)}),
                                 (26, {"rightArm": (-60, 0, -15), "leftArm": (-60, 0, 15)}), (30, {"rightArm": (-100, 0, 0), "leftArm": (-100, 0, 0)}),
                                 (34, lift({"rightArm": (-160, 0, 20), "leftArm": (-160, 0, -20)}, 2)), (40, {})]),
    # Carol Singing: hold a songbook and sway side to side together
    "duo_carol": invite({"rightArm": (-55, 0, -15), "leftArm": (-55, 0, 15)}, {"rightArm": (-60, 0, -15), "leftArm": (-60, 0, 15), "head": (-6, 0, 0)}),
    "duo_carol_go": seq(60, [(0, {"rightArm": (-55, 0, -15), "leftArm": (-55, 0, 15)}),
                             (10, {"rightArm": (-55, 0, -15), "leftArm": (-55, 0, 15), "body": (0, 0, 8), "head": (-12, 0, 10)}),
                             (20, {"rightArm": (-55, 0, -15), "leftArm": (-55, 0, 15), "body": (0, 0, -8), "head": (-12, 0, -10)}),
                             (30, {"rightArm": (-55, 0, -15), "leftArm": (-55, 0, 15), "body": (0, 0, 8), "head": (-12, 0, 10)}),
                             (40, {"rightArm": (-55, 0, -15), "leftArm": (-55, 0, 15), "body": (0, 0, -8), "head": (-12, 0, -10)}),
                             (50, {"rightArm": (-170, 0, 20), "leftArm": (-170, 0, -20), "head": (-20, 0, 0)}), (60, {})]),
    # Waltz: hand in hand, turn and dip
    "duo_waltz": invite({"rightArm": (-100, 0, 30), "leftArm": (-60, 0, -10)}, {"rightArm": (-105, 0, 32), "leftArm": (-65, 0, -10), "body": (0, 6, 0)}),
    "duo_waltz_go": seq(70, [(0, {"rightArm": (-100, 0, 30), "leftArm": (-60, 0, -10)}),
                             (12, {"rightArm": (-100, 0, 30), "leftArm": (-60, 0, -10), "body": (0, 40, 0), "rightLeg": (-20, 0, 0)}),
                             (24, {"rightArm": (-100, 0, 30), "leftArm": (-60, 0, -10), "body": (0, -40, 0), "leftLeg": (-20, 0, 0)}),
                             (36, {"rightArm": (-100, 0, 30), "leftArm": (-60, 0, -10), "body": (0, 40, 0), "rightLeg": (-20, 0, 0)}),
                             (50, {"rightArm": (-140, 0, 40), "leftArm": (-40, 0, -30), "body": (-25, 0, 0), "head": (-20, 0, 0)}),
                             (58, {"rightArm": (-140, 0, 40), "leftArm": (-40, 0, -30), "body": (-25, 0, 0), "head": (-20, 0, 0)}), (70, {})]),
    # Heart Shape: each makes half a heart over the head
    "duo_heart": invite({"rightArm": (-160, 0, -20)}, {"rightArm": (-165, 0, -25), "head": (-8, 0, 0)}),
    "duo_heart_go": seq(48, [(0, {"rightArm": (-160, 0, -20)}),
                             (10, {"rightArm": (-170, 0, -35), "leftArm": (-170, 0, 35), "body": (0, 0, 10)}),
                             (38, {"rightArm": (-170, 0, -35), "leftArm": (-170, 0, 35), "body": (0, 0, 10)}), (48, {})]),
    # Back to Back: turn, cross arms, cool stance
    "duo_backtoback": invite({"rightArm": (-60, 0, -30), "leftArm": (-60, 0, 30)}, {"rightArm": (-65, 0, -32), "leftArm": (-65, 0, 32), "head": (0, 20, 0)}),
    "duo_backtoback_go": seq(44, [(0, {"rightArm": (-60, 0, -30), "leftArm": (-60, 0, 30)}),
                                  (8, {"body": (0, 60, 0), "head": (0, 70, 0), "rightArm": (-70, 0, -40), "leftArm": (-70, 0, 40)}),
                                  (14, {"body": (-6, 60, 0), "head": (-10, 70, 0), "rightArm": (-75, 0, -45), "leftArm": (-75, 0, 45), "rightLeg": (0, 0, 10), "leftLeg": (0, 0, -10)}),
                                  (34, {"body": (-6, 60, 0), "head": (-10, 70, 0), "rightArm": (-75, 0, -45), "leftArm": (-75, 0, 45), "rightLeg": (0, 0, 10), "leftLeg": (0, 0, -10)}), (44, {})]),
    # Celebrate: spin jump with fists in the air, three times
    "duo_celebrate": invite({"rightArm": (-170, 0, 20)}, lift({"rightArm": (-170, 0, 30), "leftArm": (-40, 0, -20)}, 1), length=20),
    "duo_celebrate_go": seq(40, [(0, {}), (6, lift({"rightArm": (-170, 0, 25), "leftArm": (-170, 0, -25), "body": (0, 30, 0)}, 6)),
                                 (10, {"body": (0, 60, 0)}), (14, lift({"rightArm": (-170, 0, 25), "leftArm": (-170, 0, -25), "body": (0, 90, 0)}, 6)),
                                 (18, {"body": (0, 120, 0)}), (22, lift({"rightArm": (-170, 0, 25), "leftArm": (-170, 0, -25), "body": (0, 150, 0)}, 6)),
                                 (28, {"rightArm": (-160, 0, 30), "leftArm": (-160, 0, -30)}), (40, {})]),
}
E.update(D)


# ---------------------------------------------------------------- 1.0.45 solo emotes
S = {
    "emote_dab": seq(30, [(0, {}), (6, {"rightArm": (-100, 0, 80), "leftArm": (-140, 0, 20), "head": (30, 0, -20), "body": (10, 0, -10)}),
                          (20, {"rightArm": (-100, 0, 80), "leftArm": (-140, 0, 20), "head": (30, 0, -20), "body": (10, 0, -10)}), (30, {})]),
    "emote_floss": seq(16, [(0, {"rightArm": (10, 0, 30), "leftArm": (-10, 0, 30), "body": (0, 0, -6)}),
                            (8, {"rightArm": (-10, 0, -30), "leftArm": (10, 0, -30), "body": (0, 0, 6)}),
                            (16, {"rightArm": (10, 0, 30), "leftArm": (-10, 0, 30), "body": (0, 0, -6)})], loop=True),
    "emote_chicken": seq(12, [(0, {"rightArm": (0, 0, 20), "leftArm": (0, 0, -20), "head": (-10, 0, 0)}),
                              (6, lift({"rightArm": (0, 0, 70), "leftArm": (0, 0, -70), "head": (20, 0, 0)}, 1)),
                              (12, {"rightArm": (0, 0, 20), "leftArm": (0, 0, -20), "head": (-10, 0, 0)})], loop=True),
    "emote_karate": seq(40, [(0, {}), (6, {"rightArm": (-90, 0, 0), "leftArm": (-60, 0, -30)}), (10, {"rightArm": (-60, 0, 30), "leftArm": (-90, 0, 0)}),
                             (16, {"rightLeg": (-90, 0, 0), "body": (-10, 0, 0), "leftArm": (-40, 0, -40), "rightArm": (-40, 0, 40)}),
                             (22, {"leftLeg": (-80, 0, 0), "body": (-10, 0, 0)}), (30, {"rightArm": (-170, 0, 0), "leftArm": (-170, 0, 0)}), (40, {})]),
    "emote_snowball_throw": seq(30, [(0, {}), (6, {"body": (35, 0, 0), "rightArm": (-20, 0, 0), "leftArm": (-20, 0, 0), "head": (25, 0, 0)}),
                                     (12, {"rightArm": (-60, 0, 0), "leftArm": (-60, 0, 0)}), (16, {"rightArm": (-180, 0, 10), "body": (-10, 0, 0)}),
                                     (20, {"rightArm": (-50, 0, -10), "body": (14, 0, 0)}), (30, {})]),
    "emote_shiver": seq(6, [(0, {"rightArm": (-60, 0, -40), "leftArm": (-60, 0, 40), "head": (15, 0, 0), "body": (6, 0, 2)}),
                            (3, {"rightArm": (-60, 0, -42), "leftArm": (-60, 0, 42), "head": (15, 0, 0), "body": (6, 0, -2)}),
                            (6, {"rightArm": (-60, 0, -40), "leftArm": (-60, 0, 40), "head": (15, 0, 0), "body": (6, 0, 2)})], loop=True),
    "emote_present_open": seq(50, [(0, {}), (8, {"rightArm": (-50, 0, 0), "leftArm": (-50, 0, 0), "head": (30, 0, 0), "body": (15, 0, 0)}),
                                   (16, {"rightArm": (-60, 0, -10), "leftArm": (-60, 0, 10), "head": (30, 0, 0), "body": (15, 0, 0)}),
                                   (22, {"rightArm": (-120, 0, 40), "leftArm": (-120, 0, -40), "head": (-15, 0, 0)}),
                                   (28, lift({"rightArm": (-170, 0, 20), "leftArm": (-170, 0, -20), "head": (-25, 0, 0)}, 5)),
                                   (34, {"rightArm": (-90, 0, -10), "leftArm": (-90, 0, 10), "head": (10, 0, 0)}),
                                   (44, {"rightArm": (-90, 0, -10), "leftArm": (-90, 0, 10), "head": (10, 0, 0)}), (50, {})]),
    "emote_jingle": seq(10, [(0, {"rightArm": (-130, 0, 20), "leftArm": (-130, 0, -20), "head": (-10, 0, 0)}),
                             (5, {"rightArm": (-140, 0, 35), "leftArm": (-140, 0, -35), "head": (-10, 0, 0), "body": (0, 0, 4)}),
                             (10, {"rightArm": (-130, 0, 20), "leftArm": (-130, 0, -20), "head": (-10, 0, 0)})], loop=True),
    "emote_conductor": seq(24, [(0, {"rightArm": (-110, 0, 20), "leftArm": (-80, 0, -10)}), (6, {"rightArm": (-150, 0, 0), "leftArm": (-90, 0, -20)}),
                                (12, {"rightArm": (-110, 0, -20), "leftArm": (-80, 0, -10), "head": (-8, 0, 0)}), (18, {"rightArm": (-100, 0, 40)}),
                                (24, {"rightArm": (-110, 0, 20), "leftArm": (-80, 0, -10)})], loop=True),
    "emote_air_drums": seq(8, [(0, {"rightArm": (-80, 0, 0), "leftArm": (-40, 0, 0), "head": (10, 0, 0)}),
                               (4, {"rightArm": (-40, 0, 0), "leftArm": (-80, 0, 0), "head": (-10, 0, 0)}),
                               (8, {"rightArm": (-80, 0, 0), "leftArm": (-40, 0, 0), "head": (10, 0, 0)})], loop=True),
    "emote_zombie": seq(30, [(0, {"rightArm": (-90, 0, 0), "leftArm": (-90, 0, 0), "head": (10, 0, 10)}),
                             (15, {"rightArm": (-85, 0, 5), "leftArm": (-95, 0, -5), "head": (10, 0, -10), "body": (0, 0, 4)}),
                             (30, {"rightArm": (-90, 0, 0), "leftArm": (-90, 0, 0), "head": (10, 0, 10)})], loop=True),
    "emote_swim": seq(20, [(0, {"rightArm": (-170, 0, 0), "leftArm": (0, 0, 0), "body": (15, 0, 0)}),
                           (10, {"rightArm": (0, 0, 0), "leftArm": (-170, 0, 0), "body": (15, 0, 0)}),
                           (20, {"rightArm": (-170, 0, 0), "leftArm": (0, 0, 0), "body": (15, 0, 0)})], loop=True),
    "emote_kneel": seq(60, [(0, {}), (10, {"rightLeg": ((-90, 0, 0), (0, 4, 0)), "leftLeg": ((0, 0, 0), (0, 4, 0)), "body": ((0, 0, 0), (0, 4, 0)),
                                           "head": ((0, 0, 0), (0, 4, 0)), "rightArm": ((-60, 0, 0), (0, 4, 0)), "leftArm": ((0, 0, 0), (0, 4, 0))}),
                            (50, {"rightLeg": ((-90, 0, 0), (0, 4, 0)), "leftLeg": ((0, 0, 0), (0, 4, 0)), "body": ((0, 0, 0), (0, 4, 0)),
                                  "head": ((-10, 0, 0), (0, 4, 0)), "rightArm": ((-90, 0, 0), (0, 4, 0)), "leftArm": ((0, 0, 0), (0, 4, 0))}), (60, {})]),
    "emote_peace": seq(30, [(0, {}), (6, {"rightArm": (-150, 0, -30), "head": (0, 0, 12)}), (24, {"rightArm": (-150, 0, -30), "head": (0, 0, 12)}), (30, {})]),
    "emote_stretch": seq(50, [(0, {}), (12, lift({"rightArm": (-175, 0, 10), "leftArm": (-175, 0, -10), "head": (-20, 0, 0), "body": (-8, 0, 0)}, 1)),
                              (24, {"rightArm": (-170, 0, 10), "leftArm": (-170, 0, -10), "body": (0, 0, 15)}),
                              (34, {"rightArm": (-170, 0, 10), "leftArm": (-170, 0, -10), "body": (0, 0, -15)}), (50, {})]),
    "emote_sneeze": seq(36, [(0, {}), (8, {"head": (-25, 0, 0), "body": (-8, 0, 0)}), (12, {"head": (-30, 0, 0), "body": (-10, 0, 0)}),
                             (16, {"head": (35, 0, 0), "body": (25, 0, 0), "rightArm": (-60, 0, -20)}), (24, {"head": (10, 0, 0), "rightArm": (-90, 0, -20)}), (36, {})]),
    "emote_magic": seq(40, [(0, {}), (10, {"rightArm": (-100, 0, 30), "leftArm": (-100, 0, -30), "head": (10, 0, 0)}),
                            (18, {"rightArm": (-110, 0, 40), "leftArm": (-110, 0, -40), "body": (0, 20, 0)}),
                            (24, {"rightArm": (-110, 0, 40), "leftArm": (-110, 0, -40), "body": (0, -20, 0)}),
                            (30, lift({"rightArm": (-170, 0, 30), "leftArm": (-170, 0, -30), "head": (-20, 0, 0)}, 2)), (40, {})]),
    "emote_boxing": seq(12, [(0, {"rightArm": (-80, 0, -10), "leftArm": (-50, 0, 15), "body": (0, 10, 0)}),
                             (3, {"rightArm": (-95, 0, -5), "leftArm": (-50, 0, 15), "body": (0, -15, 0)}),
                             (6, {"rightArm": (-60, 0, -15), "leftArm": (-50, 0, 15), "body": (0, 10, 0)}),
                             (9, {"rightArm": (-60, 0, -15), "leftArm": (-95, 0, 5), "body": (0, 20, 0)}),
                             (12, {"rightArm": (-80, 0, -10), "leftArm": (-50, 0, 15), "body": (0, 10, 0)})], loop=True),
    "emote_hula": seq(20, [(0, {"rightArm": (-90, 0, 60), "leftArm": (-90, 0, -60), "body": ((0, 0, 0), (1, 0, 0))}),
                           (5, {"rightArm": (-90, 0, 50), "leftArm": (-90, 0, -50), "body": ((0, 0, 0), (0, 0, 1))}),
                           (10, {"rightArm": (-90, 0, 60), "leftArm": (-90, 0, -60), "body": ((0, 0, 0), (-1, 0, 0))}),
                           (15, {"rightArm": (-90, 0, 50), "leftArm": (-90, 0, -50), "body": ((0, 0, 0), (0, 0, -1))}),
                           (20, {"rightArm": (-90, 0, 60), "leftArm": (-90, 0, -60), "body": ((0, 0, 0), (1, 0, 0))})], loop=True),
    "emote_lookout": seq(60, [(0, {}), (8, {"rightArm": (-150, 0, -40), "head": (-5, 0, 0)}),
                              (20, {"rightArm": (-150, 30, -40), "head": (-5, 40, 0), "body": (0, 10, 0)}),
                              (34, {"rightArm": (-150, -30, -40), "head": (-5, -40, 0), "body": (0, -10, 0)}),
                              (46, {"rightArm": (-150, 0, -40), "head": (-5, 0, 0)}), (60, {})]),
}
E.update(S)


def main():
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "cosmetics", "catalog.json"), encoding="utf-8") as f:
        ids = [i["id"] for i in json.load(f) if i["slot"] == "emote"]
    # each duo emote also needs its together animation (not a store item of its own)
    ids += [i + "_go" for i in ids if i.startswith("duo_")]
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
