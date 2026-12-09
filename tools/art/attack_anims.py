"""Animations made in code for the attacks that had none, and the combined animations of bosses that strike twice at once.

Every boss attack should read from the boss itself: its own wind-up, then the blow. A few attacks played no animation at
all (Phlegyas calling up the sullen, Plutus's rolling coins, Vulcan's seams, the Emperor's icefall); this script writes one
for each. Lucifer's true form also strikes with two parts of his body at once (a clap with a wingbeat, a slam with a
wingbeat, both hands while he weeps, a bite with a slam beside it): each combined animation takes some bones from one of his
animations and the rest from another, shifted in time, and carries both animations' events (their names never clash), so
the server times each blow by the event of the same name it always used (hazard/lucifer/EmperorAttacks).

Edits the .bbmodel files in place. Re-running is safe: the animations it writes are replaced, nothing else is touched. Then
run tools/gen_bosses.py (Minecraft keyframes, the server's event times, the Emperor's bone track for his weak points).

    python3 tools/art/attack_anims.py
    python3 tools/gen_bosses.py

Rotations follow Blockbench, like every model in tools/art: +X swings a hanging arm forward and tips a body or head back.
"""
import copy
import json
import os
import uuid

ART = os.path.join(os.path.dirname(__file__), "..", "..", "versions", "26.3", "art")
NS = uuid.UUID("6c1f3b52-6a0e-4a51-9d4a-8f3e2b1c0d77")


def uid(*parts):
    return str(uuid.uuid5(NS, "/".join(str(p) for p in parts)))


def load(model):
    with open(os.path.join(ART, model + ".bbmodel")) as f:
        return json.load(f)


def save(model, doc):
    with open(os.path.join(ART, model + ".bbmodel"), "w") as f:
        f.write(json.dumps(doc, indent=1) + "\n")


def bone_uuids(doc):
    out = {}

    def walk(children):
        for c in children:
            if isinstance(c, dict):
                out[c["name"]] = c["uuid"]
                walk(c.get("children", []))

    walk(doc["outliner"])
    return out


def full_name(doc, short):
    return f"animation.{doc['name']}.{short}"


def find(doc, short):
    for a in doc["animations"]:
        if a["name"].split(".")[-1] == short:
            return a
    raise SystemExit(f"{doc['name']}: no animation {short}")


def put(doc, anim):
    """Adds an animation, replacing one of the same name (a re-run)."""
    doc["animations"] = [a for a in doc["animations"] if a["name"] != anim["name"]]
    doc["animations"].append(anim)


def blank(doc, short, length):
    return {
        "uuid": uid(doc["name"], short),
        "name": full_name(doc, short),
        "loop": "once",
        "override": False,
        "length": length,
        "snapping": 20,
        "selected": False,
        "anim_time_update": "",
        "blend_weight": "",
        "start_delay": "",
        "loop_delay": "",
        "animators": {},
    }


def key(model, anim, bone, channel, t, xyz, interp="catmullrom"):
    return {"channel": channel, "data_points": [{"x": float(xyz[0]), "y": float(xyz[1]), "z": float(xyz[2])}],
            "uuid": uid(model, anim, bone, channel, t), "time": round(float(t), 4), "color": -1, "interpolation": interp}


def events_animator(model, anim, events):
    return {"name": "Effects", "type": "effect", "keyframes": [
        {"channel": "timeline", "data_points": [{"script": name}], "uuid": uid(model, anim, "event", name), "time": round(float(t), 4),
         "color": -1, "interpolation": "linear"} for t, name in sorted(events)]}


def made(doc, short, length, bones, events):
    """A new animation from keys: bones maps a bone to {"rotation": [(t, (x, y, z)), ...], "position": [...]}."""
    ids = bone_uuids(doc)
    a = blank(doc, short, length)
    for bone, channels in bones.items():
        assert bone in ids, f"{doc['name']}: no bone {bone}"
        frames = []
        for channel, keys in channels.items():
            frames += [key(doc["name"], short, bone, channel, t, v) for t, v in keys]
        a["animators"][ids[bone]] = {"name": bone, "type": "bone", "keyframes": frames}
    a["animators"]["effects"] = events_animator(doc["name"], short, events)
    put(doc, a)


def combined(doc, short, base, overlays):
    """
    A combined animation: every bone the base animation moves, except those the overlays take; each overlay
    (animation, offset in seconds, bones) gives its own keys for those bones, shifted by the offset (held at their first
    key before it). Events of all of them, the overlays' shifted too.
    """
    src = find(doc, base)
    a = blank(doc, short, src["length"])
    taken = set()
    for _, _, bones in overlays:
        taken |= set(bones)
    events = []
    for key_id, animator in src["animators"].items():
        if animator.get("type") == "effect":
            events += [(k["time"], k["data_points"][0]["script"]) for k in animator["keyframes"] if k["channel"] == "timeline"]
            continue
        if animator["name"] in taken:
            continue
        copied = copy.deepcopy(animator)
        for k in copied["keyframes"]:
            k["uuid"] = uid(doc["name"], short, animator["name"], k["channel"], k["time"], "base")
        a["animators"][key_id] = copied
    for anim, offset, bones in overlays:
        over = find(doc, anim)
        a["length"] = max(a["length"], round(over["length"] + offset, 4))
        for key_id, animator in over["animators"].items():
            if animator.get("type") == "effect":
                events += [(k["time"] + offset, k["data_points"][0]["script"]) for k in animator["keyframes"] if k["channel"] == "timeline"]
                continue
            if animator["name"] not in bones:
                continue
            frames = []
            for channel in sorted({k["channel"] for k in animator["keyframes"]}):
                keys = sorted((k for k in animator["keyframes"] if k["channel"] == channel), key=lambda k: k["time"])
                if offset > 0:
                    first = copy.deepcopy(keys[0])
                    first["time"] = 0.0
                    first["uuid"] = uid(doc["name"], short, animator["name"], channel, "hold")
                    frames.append(first)
                for k in keys:
                    k = copy.deepcopy(k)
                    k["time"] = round(k["time"] + offset, 4)
                    k["uuid"] = uid(doc["name"], short, animator["name"], channel, k["time"], anim)
                    frames.append(k)
            a["animators"][key_id] = {"name": animator["name"], "type": "bone", "keyframes": frames}
    names = [n for _, n in events]
    assert len(names) == len(set(names)), f"{doc['name']}: {short} has two events of one name: {names}"
    a["animators"]["effects"] = events_animator(doc["name"], short, [(round(t, 4), n) for t, n in events])
    put(doc, a)


def shudder(sign, start, end, low, high, step=0.1):
    """Keys of a bone shaking between two angles (about Z), for wings shivering."""
    keys = [(0.0, (0, 0, 0)), (start, (0, 0, sign * (low + high) / 2))]
    t = start + step
    flip = True
    while t < end - 1e-6:
        keys.append((round(t, 3), (0, 0, sign * (high if flip else low))))
        flip = not flip
        t += step
    return keys


# ---------------------------------------------------------------------------------------------------------- the Emperor

WINGS = ["right_wing0", "right_wing1", "right_wing2", "left_wing0", "left_wing1", "left_wing2"]


def emperor():
    doc = load("emperor")
    # Icefall: he shakes his six wings and roars up at the dark; icicles break off them (event "shake") and fall
    bones = {}
    for w in WINGS:
        sign = 1 if w.startswith("left") else -1
        bones[w] = {"rotation": shudder(sign, 0.25, 1.35, 4, 28) + [(1.6, (0, 0, sign * 10)), (2.2, (0, 0, 0))]}
    bones["upper"] = {"rotation": [(0.0, (0, 0, 0)), (0.3, (7, 0, 0)), (0.5, (5, 0, 2)), (0.7, (7, 0, -2)), (0.9, (5, 0, 2)),
                                   (1.1, (7, 0, -2)), (1.35, (6, 0, 0)), (2.2, (0, 0, 0))]}
    bones["head"] = {"rotation": [(0.0, (0, 0, 0)), (0.45, (22, 0, 0)), (1.3, (20, 0, 0)), (2.2, (0, 0, 0))]}
    made(doc, "icefall", 2.2, bones, [(0.5, "shake")])
    # two blows at once
    combined(doc, "clap_wings", "clap", [("wingbeat", 0.75, WINGS)])
    combined(doc, "slam_wings_right", "slam_right", [("wingbeat", 0.8, WINGS)])
    combined(doc, "slam_wings_left", "slam_left", [("wingbeat", 0.8, WINGS)])
    combined(doc, "slam_both_weep", "slam_both", [("weep", 0.0, ["head"] + WINGS)])
    combined(doc, "bite_slam_right", "bite", [("slam_right", 0.6, ["right_arm"])])
    combined(doc, "bite_slam_left", "bite", [("slam_left", 0.6, ["left_arm"])])
    save("emperor", doc)


# ---------------------------------------------------------------------------------------------------------- Phlegyas


def phlegyas():
    doc = load("phlegyas")
    # Rise, ye sullen: he lifts the oar and drives it down into the marsh ("plant"), then flings his free hand up to the sky
    # and the drowned hands come up through the red circles ("rise")
    made(doc, "hands", 2.6, {
        "arm_r": {"rotation": [(0.0, (0, 0, 0)), (0.6, (130, 0, 10)), (1.0, (20, 0, 6)), (2.0, (24, 0, 6)), (2.6, (0, 0, 0))]},
        "forearm_r": {"rotation": [(0.0, (0, 0, 0)), (0.6, (-30, 0, 0)), (1.0, (-10, 0, 0)), (2.0, (-10, 0, 0)), (2.6, (0, 0, 0))]},
        "oar": {"rotation": [(0.0, (0, 0, 0)), (0.6, (-20, 0, 0)), (1.0, (10, 0, 0)), (2.0, (10, 0, 0)), (2.6, (0, 0, 0))]},
        "arm_l": {"rotation": [(0.0, (0, 0, 0)), (0.6, (-24, 0, -18)), (1.2, (165, 0, -25)), (2.0, (160, 0, -28)), (2.6, (0, 0, 0))]},
        "forearm_l": {"rotation": [(0.0, (0, 0, 0)), (0.6, (-20, 0, 0)), (1.2, (-6, 0, 0)), (2.0, (-8, 0, 0)), (2.6, (0, 0, 0))]},
        "hand_l": {"rotation": [(0.0, (0, 0, 0)), (1.2, (-30, 0, 0)), (2.0, (-30, 0, 0)), (2.6, (0, 0, 0))]},
        "torso": {"rotation": [(0.0, (0, 0, 0)), (0.6, (10, -10, 0)), (1.0, (-14, 0, 0)), (1.3, (8, 0, 0)), (2.0, (6, 0, 0)), (2.6, (0, 0, 0))]},
        "head": {"rotation": [(0.0, (0, 0, 0)), (0.6, (10, 0, 0)), (1.0, (-6, 0, 0)), (1.3, (24, 0, 0)), (2.0, (18, 0, 0)), (2.6, (0, 0, 0))]},
        "jaw": {"rotation": [(0.0, (0, 0, 0)), (1.0, (-10, 0, 0)), (1.3, (-32, 0, 0)), (2.0, (-24, 0, 0)), (2.4, (0, 0, 0))]},
        "hips": {"position": [(0.0, (0, 0, 0)), (0.6, (0, 3, 0)), (1.0, (0, -8, 0)), (1.4, (0, -2, 0)), (2.6, (0, 0, 0))]},
        "cloak": {"rotation": [(0.0, (0, 0, 0)), (0.6, (-6, 0, 0)), (1.0, (12, 0, 0)), (1.4, (-4, 0, 0)), (2.6, (0, 0, 0))]},
        "beard": {"rotation": [(0.0, (0, 0, 0)), (1.0, (12, 0, 0)), (1.35, (-8, 0, 0)), (2.0, (-4, 0, 0)), (2.6, (0, 0, 0))]},
    }, [(1.0, "plant"), (1.5, "rise")])
    save("phlegyas", doc)


# ---------------------------------------------------------------------------------------------------------- Plutus


def plutus():
    doc = load("plutus")
    # Roll, wasters: he swings one great arm back and bowls a coin along the ground ("roll"), then the other
    made(doc, "coins", 2.6, {
        "arm_r": {"rotation": [(0.0, (0, 0, 0)), (0.8, (-62, 0, -10)), (1.2, (-66, 0, -12)), (1.5, (72, 0, -6)), (1.8, (60, 0, -4)), (2.6, (0, 0, 0))]},
        "forearm_r": {"rotation": [(0.0, (0, 0, 0)), (1.0, (-30, 0, 0)), (1.5, (-8, 0, 0)), (2.6, (0, 0, 0))]},
        "hand_r": {"rotation": [(0.0, (0, 0, 0)), (1.2, (-20, 0, 0)), (1.5, (30, 0, 0)), (2.0, (0, 0, 0))]},
        "arm_l": {"rotation": [(0.0, (0, 0, 0)), (1.0, (-50, 0, 10)), (1.45, (-58, 0, 12)), (1.75, (66, 0, 6)), (2.05, (54, 0, 4)), (2.6, (0, 0, 0))]},
        "forearm_l": {"rotation": [(0.0, (0, 0, 0)), (1.2, (-30, 0, 0)), (1.75, (-8, 0, 0)), (2.6, (0, 0, 0))]},
        "body": {"rotation": [(0.0, (0, 0, 0)), (0.8, (4, -22, 0)), (1.2, (6, -26, 0)), (1.5, (-14, 16, 0)), (1.75, (-14, -10, 0)), (2.1, (-6, 0, 0)), (2.6, (0, 0, 0))],
                 "position": [(0.0, (0, 0, 0)), (0.8, (0, -4, 0)), (1.5, (0, -6, 0)), (2.0, (0, -2, 0)), (2.6, (0, 0, 0))]},
        "belly": {"rotation": [(0.0, (0, 0, 0)), (1.5, (-6, 0, 0)), (1.65, (4, 0, 0)), (1.8, (-3, 0, 0)), (1.95, (2, 0, 0)), (2.1, (0, 0, 0))]},
        "head": {"rotation": [(0.0, (0, 0, 0)), (0.8, (-10, 0, 0)), (1.5, (12, 0, 0)), (2.0, (16, 0, 0)), (2.6, (0, 0, 0))]},
        "jaw": {"rotation": [(0.0, (0, 0, 0)), (1.5, (-30, 0, 0)), (1.7, (-8, 0, 0)), (1.9, (-28, 0, 0)), (2.1, (-8, 0, 0)), (2.4, (0, 0, 0))]},
        "cloak": {"rotation": [(0.0, (0, 0, 0)), (1.2, (8, 0, 0)), (1.6, (-8, 0, 0)), (2.6, (0, 0, 0))]},
    }, [(1.5, "roll")])
    save("plutus", doc)


# ---------------------------------------------------------------------------------------------------------- Vulcan


def vulcan():
    doc = load("vulcan")
    # The seams: the hammer raised in both hands and driven into the floor ("strike"); the floor's seams split from it
    made(doc, "seams", 2.4, {
        "right_arm": {"rotation": [(0.0, (8, 0, 6)), (0.8, (172, 0, 16)), (1.15, (38, 0, 8)), (1.6, (40, 0, 8)), (2.4, (8, 0, 6))]},
        "left_arm": {"rotation": [(0.0, (0, 0, 0)), (0.8, (172, 0, -16)), (1.15, (38, 0, -8)), (1.6, (40, 0, -8)), (2.4, (0, 0, 0))]},
        "right_forearm": {"rotation": [(0.0, (0, 0, 0)), (0.8, (-24, 0, 0)), (1.15, (-8, 0, 0)), (2.4, (0, 0, 0))]},
        "left_forearm": {"rotation": [(0.0, (0, 0, 0)), (0.8, (-24, 0, 0)), (1.15, (-8, 0, 0)), (2.4, (0, 0, 0))]},
        "torso": {"rotation": [(0.0, (0, 0, 0)), (0.8, (16, 0, 0)), (1.15, (-30, 0, 0)), (1.6, (-26, 0, 0)), (2.4, (0, 0, 0))]},
        "head": {"rotation": [(0.0, (0, 0, 0)), (0.8, (14, 0, 0)), (1.15, (-8, 0, 0)), (2.4, (0, 0, 0))]},
        "hips": {"position": [(0.0, (0, 0, 0)), (0.8, (0, 2, 0)), (1.15, (0, -10, 0)), (1.6, (0, -8, 0)), (2.4, (0, 0, 0))]},
        "right_thigh": {"rotation": [(0.0, (0, 0, 0)), (1.15, (34, 0, 0)), (1.6, (30, 0, 0)), (2.4, (0, 0, 0))]},
        "left_thigh": {"rotation": [(0.0, (0, 0, 0)), (1.15, (34, 0, 0)), (1.6, (30, 0, 0)), (2.4, (0, 0, 0))]},
        "right_shin": {"rotation": [(0.0, (0, 0, 0)), (1.15, (-46, 0, 0)), (1.6, (-40, 0, 0)), (2.4, (0, 0, 0))]},
        "left_shin": {"rotation": [(0.0, (0, 0, 0)), (1.15, (-46, 0, 0)), (1.6, (-40, 0, 0)), (2.4, (0, 0, 0))]},
    }, [(1.15, "strike")])
    save("vulcan", doc)


def main():
    emperor()
    phlegyas()
    plutus()
    vulcan()
    print("attack animations written: emperor (icefall and six combined blows), phlegyas hands, plutus coins, vulcan seams")


if __name__ == "__main__":
    main()
