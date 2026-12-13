"""Faces that move: brows, eyelids, jaws and ears for every boss, and the expressions that go with each animation.

The bosses' heads are built from many small cubes (brows, beards, lips, teeth) that all hung from the head bone, so a face
could only move as one block. This script gives each face its own bones and plays them:

- brows: the brow cubes regrouped under a bone each (`face_brow_*`), so they knit in anger, lift in pain and droop when dazed;
- jaws: for heads that had none, the chin, lips, beard and lower teeth regrouped under `face_jaw*`, hinged at the back, so the
  mouth opens to roar and gapes when hit (heads that already had a jaw keep theirs, and get keys only in animations that
  never moved it);
- eyelids: a small lid of the face's own skin (`face_lid_*`) set just inside the head over each eye, which slides forward to
  blink, squeeze shut when hurt and close in death;
- ears: dog and bull ears regrouped (`face_ear_*`), flattened when they strike, twitching while they wait.

Every animation then gets face keys by what it is: idle loops blink and twitch; blows knit the brows through the wind-up and
open the jaw on the blow (the first event past its start), then settle; roars (intro, phase, howl) open the jaw wide; hurt
squeezes the eyes and lifts the brows; staggers hang the jaw and droop the brows; death closes the eyes for good.

Edits the .bbmodel files in place and is safe to re-run: regrouping finds its bones already there, the lids are replaced,
and every face key it wrote is taken out again before new ones go in (they are marked with their own colour). Run it after a remake script (tools/art/remake/*.py rebuilds a head's cubes) and after attack_anims.py
(so the combined animations get faces too), then tools/gen_bosses.py and tools/gen_holidays.py.

    python3 tools/art/face_rig.py [model ...]

Rotations follow Blockbench like every model in tools/art: a jaw opens with -X (the chin goes down), a brow on the +X side
knits (inner end down) with +Z.
"""
import base64
import io
import json
import math
import os
import sys
import uuid

from PIL import Image

ART = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "versions", "26.4", "art")
NS = uuid.UUID("2f8d3c1e-9b47-4c62-a1d5-6e0f7b3a9c41")
MARK = 6   # the colour of every key this script writes (Blockbench's teal), so a re-run can take them out

# model -> head bone -> what its face is made of. "skull": the cube whose front carries the eyes (lids are found from the
# glow of its painted eyes, or given as "eyes": [(x, y, w, h), ...] in that face's pixels); "brows": bone -> cubes;
# "jaw": cubes for a new jaw (None: the head has its own, named in "old_jaw"); "ears": bone -> cubes, or "old_ears".
FACES = {
    "minos": {"head": {"skull": "skull", "brows": {"face_brow_l": ["brow_l"], "face_brow_r": ["brow_r"]}, "old_jaw": "jaw"}},
    "cerberus": {f"head_{s}": {"skull": f"skull_{s}", "brows": {f"face_brow_{s}": [f"brow_{s}"]}, "old_jaw": f"jaw_{s}",
                               "ears": {f"face_ear_{s}_l": [f"ear_{s}_l"], f"face_ear_{s}_r": [f"ear_{s}_r"]}}
                 for s in ("mid", "left", "right")},
    "plutus": {"head": {"skull": "skull", "old_jaw": "jaw", "ears": {"face_ear_l": ["ear_l"], "face_ear_r": ["ear_r"]}}},
    "phlegyas": {"head": {"skull": "skull", "brows": {"face_brow_l": ["brow_l"], "face_brow_r": ["brow_r"]}, "old_jaw": "jaw"}},
    "fury": {"head": {"skull": "skull", "brows": {"face_brow": ["brow"]}, "old_jaw": "jaw"}},
    "medusa": {"head": {"brows": {"face_brow_l": ["left_brow"], "face_brow_r": ["right_brow"]},
                        "jaw": ["chin", "lower_lip", "lower_face"]}},
    "farinata": {"head": {"skull": "head", "brows": {"face_brow_l": ["brow_left"], "face_brow_r": ["brow_right"]},
                          "jaw": ["beard", "beard_left", "beard_point", "beard_right", "beard_under"]}},
    "minotaur": {"head": {"skull": "face", "brows": {"face_brow": ["brow"]}, "old_jaw": "jaw", "old_ears": ["right_ear", "left_ear"]}},
    "geryon": {"head": {"skull": "head", "brows": {"face_brow_l": ["brow_left"], "face_brow_r": ["brow_right"]},
                        "jaw": ["beard", "beard_end", "beard_mid", "beard_tip"]}},
    "cyclops": {"head": {"brows": {"face_brow": ["brow", "brow_lump"]},
                         "jaw": ["jaw", "tooth_0", "tooth_1", "tooth_2", "tooth_3", "tusk_l", "tusk_left", "tusk_r", "tusk_right",
                                 "tusk_tip_left", "tusk_tip_right"],
                         "lid_cubes": {"face_lid": ["lid_upper"]}}},
    "vulcan": {"head": {"skull": "skull", "brows": {"face_brow_l": ["brow_left", "eyebrow_left"], "face_brow_r": ["brow_right", "eyebrow_right"]},
                        "jaw": ["beard", "beard_braid_left", "beard_braid_right", "beard_mid", "beard_ring", "beard_ring_left",
                                "beard_ring_right", "beard_tip"]}},
    "seraph": {"head": {"skull": "cranium", "brows": {"face_brow": ["brow"]}, "jaw": ["chin"]}},
    "fallen_seraph": {"head": {"skull": "head", "brows": {"face_brow_l": ["brow_left"], "face_brow_r": ["brow_right"]},
                               "jaw": ["chin"]}},
    "emperor": {"head": {"brows": {
        "face_brow_front_l": ["brow_front_left", "brow_spike_front_left0", "brow_spike_front_left1", "brow_spike_front_left2"],
        "face_brow_front_r": ["brow_front_right", "brow_spike_front_right0", "brow_spike_front_right1", "brow_spike_front_right2"],
        "face_brow_left": ["brow_left", "brow_spike_left0", "brow_spike_left1", "brow_spike_left2"],
        "face_brow_right": ["brow_right", "brow_spike_right0", "brow_spike_right1", "brow_spike_right2"]},
        "jaws": {
            "face_jaw_front": ["jaw_front"] + [f"tooth_front_low{i}" for i in range(8)],
            "face_jaw_left": ["jaw_left"] + [f"tooth_left_low{i}" for i in range(6)],
            "face_jaw_right": ["jaw_right"] + [f"tooth_right_low{i}" for i in range(6)]}}},
}

LOOPS = ("idle", "dormant", "hold", "carry", "low")
SKIP = ("walk", "charge")
ROARS = ("intro", "phase", "howl", "roar", "snap", "reveal", "pape", "shriek", "gloria", "summon", "host")
DAZED = ("stagger", "broken", "slump", "riposte_hit")


def uid(*parts):
    return str(uuid.uuid5(NS, "/".join(str(p) for p in parts)))


def load(model):
    with open(os.path.join(ART, model + ".bbmodel")) as f:
        return json.load(f)


def save(model, doc):
    with open(os.path.join(ART, model + ".bbmodel"), "w") as f:
        f.write(json.dumps(doc, indent=1) + "\n")


def groups(doc):
    out = {}

    def walk(children, parent):
        for c in children:
            if isinstance(c, dict):
                out[c["name"]] = (c, parent)
                walk(c.get("children", []), c)

    walk(doc["outliner"], None)
    return out


def elements(doc):
    return {e["name"]: e for e in doc["elements"]}


def bounds(cubes):
    lo = [min(c["from"][i] for c in cubes) for i in range(3)]
    hi = [max(c["to"][i] for c in cubes) for i in range(3)]
    return lo, hi


def new_group(head, name, origin, rotation=None):
    g = {"name": name, "origin": [round(v, 4) for v in origin], "color": head.get("color", 0), "uuid": uid(head["uuid"], name),
         "export": True, "mirror_uv": False, "isOpen": False, "locked": False, "visibility": True, "autouv": 0, "children": []}
    if rotation:
        g["rotation"] = rotation
    return g


def regroup(doc, head, name, cube_names, pivot):
    """Moves these cubes (direct children of the head, or already in the bone) under a bone of the head; returns the bone."""
    gs = groups(doc)
    els = elements(doc)
    if name in gs:
        bone = gs[name][0]
    else:
        bone = new_group(head, name, pivot(cube_names))
        head["children"].append(bone)
    for n in cube_names:
        if n not in els:
            raise SystemExit(f"{doc['name']}: no cube {n}")
        u = els[n]["uuid"]
        if u in head["children"]:
            head["children"].remove(u)
            bone["children"].append(u)
        elif u not in bone["children"]:
            raise SystemExit(f"{doc['name']}: {n} is not on {head['name']}")
    bone["origin"] = [round(v, 4) for v in pivot(cube_names)]
    return bone


def texture(doc, i):
    src = doc["textures"][i]["source"].split(",", 1)[1]
    return Image.open(io.BytesIO(base64.b64decode(src))).convert("RGBA")


def eyes_of(doc, skull):
    """The painted eyes on the skull cube's front, from the glow texture: [(x, y, w, h)] in the face's pixels, a box each."""
    if len(doc["textures"]) < 2:
        return []
    u0, v0, u1, v1 = skull["faces"]["north"]["uv"]
    glow = texture(doc, 1).crop((u0, v0, u1, v1))
    pts = [(x, y) for y in range(glow.height) for x in range(glow.width) if glow.getpixel((x, y))[3] > 0]
    # two clusters, either side of the middle; stray glow far from both rows is left out
    if not pts:
        return []
    mid = glow.width / 2
    rows = sorted({y for _, y in pts})
    eye_row = max(rows, key=lambda r: sum(1 for _, y in pts if abs(y - r) <= 1))
    pts = [(x, y) for x, y in pts if abs(y - eye_row) <= 2]
    out = []
    for side in (lambda x: x < mid, lambda x: x >= mid):
        ps = [(x, y) for x, y in pts if side(x)]
        if ps:
            x0, x1 = min(x for x, _ in ps), max(x for x, _ in ps)
            y0, y1 = min(y for _, y in ps), max(y for _, y in ps)
            out.append((x0, y0, x1 - x0 + 1, y1 - y0 + 1))
    return out


def box_faces(u, v, w, h, d):
    return {"north": [u + d, v + d, u + d + w, v + d + h], "east": [u, v + d, u + d, v + d + h],
            "south": [u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h], "west": [u + d + w, v + d, u + 2 * d + w, v + d + h],
            "up": [u + d, v, u + d + w, v + d], "down": [u + d + w, v, u + d + 2 * w, v + d]}


def add_lids(doc, head, skull):
    """A lid per painted eye: the face's own skin from just above the eye, set inside the head, slid forward to close."""
    eyes = eyes_of(doc, skull)
    if len(eyes) != 2:
        print(f"  {doc['name']}:{head['name']}: no pair of glowing eyes on {skull['name']}, no lids")
        return []
    glow = texture(doc, 1)
    u0, v0, _, _ = skull["faces"]["north"]["uv"]
    fx0, fy1, fz = skull["from"][0], skull["to"][1], skull["from"][2]
    fx1 = skull["to"][0]
    bones = []
    template = skull
    for k, (x, y, w, h) in enumerate(eyes):
        # a margin round the eye, so the lid hides its socket too
        x, y, w, h = x - 1, y - 1, w + 2, h + 2
        d = 1
        # skin to paint it with: the face just above the eye, free of glow
        sy = max(0, y - h)
        clean = all(glow.getpixel((u0 + xx, v0 + yy))[3] == 0 for xx in range(x, x + w) for yy in range(sy, sy + h))
        if not clean:
            sy = min(skull["faces"]["north"]["uv"][3] - v0 - h, y + h)
        uo = [u0 + x - d, v0 + sy - d]
        # the face's pixel x runs from the cube's +X edge (its "to") toward -X when seen from the front
        mx1 = fx1 - x
        mx0 = mx1 - w
        if mx0 < fx0 - 0.01 or mx1 > fx1 + 0.01:
            mx0, mx1 = fx0 + x, fx0 + x + w
        my1 = fy1 - y
        my0 = my1 - h
        side = "l" if (mx0 + mx1) / 2 > 0 else "r"
        name = f"face_lid_{head['name']}_{side}" if head["name"] != "head" else f"face_lid_{side}"
        cube = {k2: v for k2, v in template.items() if k2 not in ("faces", "uuid", "name", "from", "to", "origin", "uv_offset", "rotation")}
        cube.update({"name": name + "_cube", "uuid": uid(doc["name"], name, "cube"), "from": [mx0, my0, fz + 0.6],
                     "to": [mx1, my1, fz + 0.6 + d], "origin": [(mx0 + mx1) / 2, my1, fz], "uv_offset": uo, "inflate": 0.0,
                     "faces": {f: {"uv": uv, "texture": 0} for f, uv in box_faces(uo[0], uo[1], w, h, d).items()}})
        doc["elements"] = [e for e in doc["elements"] if e["uuid"] != cube["uuid"]]
        doc["elements"].append(cube)
        gs = groups(doc)
        if name in gs:
            bone = gs[name][0]
            bone["children"] = []
        else:
            bone = new_group(head, name, [(mx0 + mx1) / 2, my1, fz])
            head["children"].append(bone)
        bone["children"].append(cube["uuid"])
        bones.append(name)
    return bones


def rig(doc, model):
    """Builds every face's bones; returns the parts to animate."""
    gs = groups(doc)
    els = elements(doc)
    parts = []
    for head_name, spec in FACES[model].items():
        head = gs[head_name][0]
        face = {"head": head_name, "brows": [], "jaws": [], "lids": [], "ears": [], "old": set()}
        for bone, cubes in spec.get("brows", {}).items():
            def brow_pivot(names):
                lo, hi = bounds([els[n] for n in names])
                return [(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2]
            b = regroup(doc, head, bone, cubes, brow_pivot)
            face["brows"].append((bone, b["origin"][0]))
        jaws = dict(spec.get("jaws", {}))
        if spec.get("jaw"):
            jaws["face_jaw" if head_name == "head" else f"face_jaw_{head_name}"] = spec["jaw"]
        hc = head["origin"]
        for bone, cubes in jaws.items():
            def jaw_pivot(names):
                lo, hi = bounds([els[n] for n in names])
                cx, cz = (lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2
                # hinged at the top of the jaw, at its back (the side away from where it faces)
                dx, dz = cx - hc[0], cz - hc[2]
                if abs(dx) > abs(dz):
                    return [lo[0] if dx > 0 else hi[0], hi[1], cz]
                return [cx, hi[1], hi[2] if dz < 0 else lo[2]]
            b = regroup(doc, head, bone, cubes, jaw_pivot)
            lo, hi = bounds([els[n] for n in cubes])
            dx, dz = (lo[0] + hi[0]) / 2 - hc[0], (lo[2] + hi[2]) / 2 - hc[2]
            # which way it faces: -Z (the front), +X or -X (the Emperor's side faces)
            facing = "x+" if abs(dx) > abs(dz) and dx > 0 else "x-" if abs(dx) > abs(dz) else "z-"
            face["jaws"].append((bone, facing))
        if spec.get("old_jaw"):
            face["jaws"].append((spec["old_jaw"], "z-"))
            face["old"].add(spec["old_jaw"])
        for bone, cubes in spec.get("ears", {}).items():
            def ear_pivot(names):
                lo, hi = bounds([els[n] for n in names])
                return [(lo[0] + hi[0]) / 2, lo[1], (lo[2] + hi[2]) / 2]
            b = regroup(doc, head, bone, cubes, ear_pivot)
            face["ears"].append((bone, b["origin"][0] - hc[0]))
        for bone in spec.get("old_ears", []):
            g = gs[bone][0]
            face["ears"].append((bone, g["origin"][0] - hc[0]))
            face["old"].add(bone)
        for bone, cubes in spec.get("lid_cubes", {}).items():
            def lid_pivot(names):
                lo, hi = bounds([els[n] for n in names])
                return [(lo[0] + hi[0]) / 2, hi[1], hi[2]]
            regroup(doc, head, bone, cubes, lid_pivot)
            face["lids"].append((bone, "drop", bounds([els[n] for n in cubes])))
        if spec.get("skull"):
            for bone in add_lids(doc, head, els[spec["skull"]]):
                face["lids"].append((bone, "slide", None))
        parts.append(face)
    return parts


# ------------------------------------------------------------------ expressions

def key(model, anim, bone, channel, t, xyz):
    return {"channel": channel, "data_points": [{"x": float(xyz[0]), "y": float(xyz[1]), "z": float(xyz[2])}],
            "uuid": uid(model, anim, bone, channel, round(t, 4)), "time": round(float(t), 4),
            "color": MARK, "interpolation": "catmullrom"}


# events that warn or wind down, not the moment itself
NOT_THE_MOMENT = ("flash", "rise", "lift", "ready", "end", "go", "set", "inhale", "free", "release", "sink", "turn", "signal", "speak")


def events(anim):
    """The times of the events that are a moment of force (a blow, a roar), in order."""
    out = []
    for a in anim["animators"].values():
        if a.get("type") == "effect":
            out += [k["time"] for k in a["keyframes"] if k["channel"] == "timeline"
                    and not k["data_points"][0]["script"].rstrip("0123456789").startswith(NOT_THE_MOMENT)]
    return sorted(out)


def kind(short):
    if short in SKIP:
        return None
    if short in LOOPS:
        return "loop"
    if short == "hurt":
        return "hurt"
    if short == "death":
        return "death"
    if any(short.startswith(d) for d in DAZED):
        return "dazed"
    if any(r in short for r in ROARS):
        return "roar"
    return "strike"


def moved(anim, bone_uuid):
    a = anim["animators"].get(bone_uuid)
    return bool(a and any(k.get("color") != MARK for k in a["keyframes"]))


def clamp_times(keys, length):
    """Keys sorted, inside the animation, and none closer than a frame to the one before (the last kept)."""
    out = {}
    for t, v in sorted(keys, key=lambda k: k[0]):
        t = round(min(max(t, 0.0), length), 2)
        out[t] = v
    ts = sorted(out)
    kept = []
    for t in ts:
        if kept and t - kept[-1][0] < 0.05 and t != length:
            continue
        kept.append((t, out[t]))
    if len(kept) >= 2 and kept[-1][0] - kept[-2][0] < 0.05:
        kept.pop(-2)
    return kept


def expression(k, length, hit):
    """Curves for this kind of animation: (brow knit degrees, brow lift, jaw open degrees, lids closed 0..1, ears back degrees)
    as key lists [(t, value)]."""
    L = length
    z = 0.0
    if k == "loop":
        b = min(L * 0.55, L - 0.3)
        blink = [(0, z), (b, z), (b + 0.06, 1.0), (b + 0.16, 1.0), (b + 0.24, z), (L, z)]
        if L >= 4.0:
            b2 = L * 0.15
            blink = [(0, z), (b2, z), (b2 + 0.06, 1.0), (b2 + 0.14, 1.0), (b2 + 0.22, z)] + blink[1:]
        return {"knit": [(0, z), (L * 0.3, 3.0), (L * 0.7, -2.0), (L, z)], "lift": [(0, z), (L, z)],
                "jaw": [(0, z), (L * 0.5, -3.0), (L, z)], "lids": blink,
                "ears": [(0, z), (L * 0.35, z), (L * 0.38, 14.0), (L * 0.44, z), (L * 0.8, z), (L * 0.83, 10.0), (L * 0.9, z), (L, z)]}
    if k == "hurt":
        return {"knit": [(0, z), (L * 0.25, -14.0), (L, z)], "lift": [(0, z), (L * 0.25, 0.8), (L, z)],
                "jaw": [(0, z), (L * 0.3, -16.0), (L, z)], "lids": [(0, z), (L * 0.2, 1.0), (L * 0.6, 1.0), (L, z)],
                "ears": [(0, z), (L * 0.25, 30.0), (L, z)]}
    if k == "death":
        return {"knit": [(0, z), (L * 0.15, -16.0), (L * 0.6, -8.0), (L, -8.0)], "lift": [(0, z), (L * 0.15, 0.8), (L, 0.2)],
                "jaw": [(0, z), (L * 0.15, -24.0), (L * 0.5, -14.0), (L, -18.0)],
                "lids": [(0, z), (L * 0.1, 1.0), (L * 0.2, 0.2), (L * 0.55, 0.4), (L * 0.75, 1.0), (L, 1.0)],
                "ears": [(0, z), (L * 0.2, 35.0), (L, 40.0)]}
    if k == "dazed":
        s = min(0.2, L * 0.1)
        return {"knit": [(0, z), (s, -12.0), (L * 0.75, -10.0), (L, z)], "lift": [(0, z), (s, 1.0), (L * 0.75, 0.6), (L, z)],
                "jaw": [(0, z), (s, -18.0), (L * 0.75, -12.0), (L, z)],
                "lids": [(0, z), (s, 0.6), (L * 0.3, 0.5), (L * 0.35, 1.0), (L * 0.42, 0.5), (L * 0.75, 0.5), (L, z)],
                "ears": [(0, z), (s, 30.0), (L * 0.75, 24.0), (L, z)]}
    # a blow or a roar: knit through the wind-up, open on the moment, settle after
    pre = max(0.1, hit - min(0.45, hit * 0.6))
    after = min(L - 0.05, hit + max(0.25, (L - hit) * 0.35))
    if k == "roar":
        hold = min(L - 0.1, hit + max(0.4, (L - hit) * 0.6))
        return {"knit": [(0, z), (pre, 12.0), (hit, 22.0), (hold, 20.0), (L, z)], "lift": [(0, z), (pre, -0.4), (hold, -0.6), (L, z)],
                "jaw": [(0, z), (pre, -6.0), (hit, -32.0), (hold, -28.0), (L, z)],
                "lids": [(0, z), (pre, 0.15), (pre + 0.08, 1.0), (pre + 0.18, 1.0), (hit, z), (L, z)],
                "ears": [(0, z), (pre, 20.0), (hit, 40.0), (hold, 36.0), (L, z)]}
    return {"knit": [(0, z), (pre, 14.0), (hit, 20.0), (after, 10.0), (L, z)], "lift": [(0, z), (pre, -0.5), (hit, -0.6), (after, -0.2), (L, z)],
            "jaw": [(0, z), (pre, 3.0), (hit - 0.04 if hit > 0.1 else hit, -8.0), (hit + 0.06, -24.0), (after, -10.0), (L, z)],
            "lids": [(0, z), (pre, 0.25), (hit, 0.3), (after, 0.1), (L, z)],
            "ears": [(0, z), (pre, 28.0), (hit, 36.0), (after, 18.0), (L, z)]}


def animate(doc, model, parts):
    gs = groups(doc)
    for anim in doc["animations"]:
        short = anim["name"].split(".")[-1]
        # take out every face key this script wrote before (a re-run)
        for a in anim["animators"].values():
            if a.get("type") == "bone":
                a["keyframes"] = [kf for kf in a["keyframes"] if not kf.get("color") == MARK]
        anim["animators"] = {k: a for k, a in anim["animators"].items() if a.get("type") != "bone" or a["keyframes"]}
        k = kind(short)
        if k is None:
            continue
        L = float(anim["length"])
        ev = [t for t in events(anim) if t > L * 0.15]
        hit = ev[0] if ev else L * 0.5
        curves = expression(k, L, hit)
        for face in parts:
            def put(bone, channel, keys):
                g = gs[bone][0]
                if bone in face["old"] and moved(anim, g["uuid"]):
                    return
                a = anim["animators"].setdefault(g["uuid"], {"name": bone, "type": "bone", "keyframes": []})
                for t, v in clamp_times(keys, L):
                    a["keyframes"].append(key(model, short, bone, channel, t, v))
            for bone, x in face["brows"]:
                # +X side knits with +Z, -X side with -Z; a single brow across the face lowers its middle instead
                single = len(face["brows"]) == 1 or abs(x - gs[face["head"]][0]["origin"][0]) < 1.0
                if single:
                    put(bone, "position", [(t, (0, lift - knit * 0.05, 0)) for (t, knit), (_, lift) in zip(curves["knit"], match(curves["lift"], curves["knit"]))])
                    put(bone, "rotation", [(t, (knit * 0.4, 0, 0)) for t, knit in curves["knit"]])
                else:
                    sign = 1 if x > gs[face["head"]][0]["origin"][0] else -1
                    put(bone, "rotation", [(t, (0, 0, sign * knit)) for t, knit in curves["knit"]])
                    put(bone, "position", [(t, (0, lift, 0)) for t, lift in curves["lift"]])
            for bone, facing in face["jaws"]:
                if facing == "z-":
                    put(bone, "rotation", [(t, (j, 0, 0)) for t, j in curves["jaw"]])
                else:
                    s = 1 if facing == "x+" else -1
                    put(bone, "rotation", [(t, (0, 0, s * j)) for t, j in curves["jaw"]])
            for bone, how, box in face["lids"]:
                if how == "slide":
                    put(bone, "position", [(t, (0, 0, -1.4 * c)) for t, c in curves["lids"]])
                else:
                    lo, hi = box
                    drop = (hi[1] - lo[1]) * 1.2
                    put(bone, "position", [(t, (0, -drop * c, 0)) for t, c in curves["lids"]])
            for bone, side in face["ears"]:
                s = 1 if side > 0 else -1
                put(bone, "rotation", [(t, (e, 0, s * e * 0.3)) for t, e in curves["ears"]])


def match(keys, like):
    """keys resampled at the times of `like` (linear)."""
    out = []
    for t, _ in like:
        for (t0, v0), (t1, v1) in zip(keys, keys[1:]):
            if t0 <= t <= t1:
                f = 0 if t1 == t0 else (t - t0) / (t1 - t0)
                out.append((t, v0 + (v1 - v0) * f))
                break
        else:
            out.append((t, keys[-1][1]))
    return out


def main(models):
    for model in models or FACES:
        doc = load(model)
        parts = rig(doc, model)
        animate(doc, model, parts)
        save(model, doc)
        print(f"{model}: " + "; ".join(f"{p['head']}: brows {len(p['brows'])}, jaws {len(p['jaws'])}, lids {len(p['lids'])}, ears {len(p['ears'])}"
                                       for p in parts))


if __name__ == "__main__":
    main(sys.argv[1:])
