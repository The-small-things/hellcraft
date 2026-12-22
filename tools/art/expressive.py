"""Bigger, livelier boss animations: every boss's poses pushed further from rest, and a follow-through after each blow.

The 2026-12-13 playtest asked for bosses that read from across an arena. Two of the old principles of animation, done in
code over the animations the bosses already have, without moving a single event (the server times every blow by them):

- exaggeration: each bone's turn away from rest is scaled up (`FACTORS`, by what the animation is: blows and roars 1.2,
  hurt 1.6, staggers 1.25, breathing 1.3, death 1.15), eased in over the first moment and out over the last so it still
  starts and ends where it did (the cross-fades to and from idle are unchanged; a loop is scaled evenly, so it still loops);
- follow-through: on the moment of a blow (the first event of force, as face_rig.py finds it), every bone still swinging
  carries on past it a little (`OVERSHOOT` of its last 0.15 s of travel) before the old keys bring it back.

Left alone: entrances (their cutscenes frame them), Antaeus (his hand carries riders along a fixed path), the Emperor's
blows (his hands land on the danger marks; his breathing, flinch and slump are done), the combined animations of
attack_anims.py, the strings of blows of flow_anims.py (their feet are placed), positions (lunges and leaps match the server's movement), and the face bones of face_rig.py.

Safe to re-run: the first run keeps each animation's own rotation keys in the .bbmodel (`hellcraft_expressive`), and every
run starts again from those. Run after attack_anims.py and before face_rig.py; then tools/gen_bosses.py.

    python3 tools/art/expressive.py [model ...]
"""
import copy
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import face_rig  # noqa: E402

ART = face_rig.ART
MODELS = ["minos", "cerberus", "plutus", "phlegyas", "fury", "medusa", "farinata", "minotaur", "geryon", "cyclops", "vulcan",
          "seraph", "fallen_seraph", "emperor"]
FACTORS = {"strike": 1.2, "roar": 1.2, "hurt": 1.6, "dazed": 1.25, "loop": 1.3, "death": 1.15}
OVERSHOOT = 0.3
EASE_IN = 0.12
EASE_OUT = 0.15
# the Emperor's own: only these (his blows must land where their marks are)
EMPEROR_ONLY = ("idle", "hurt", "slump", "death")
COMBINED = ("clap_wings", "slam_wings_right", "slam_wings_left", "slam_both_weep", "bite_slam_right", "bite_slam_left")
STORE = "hellcraft_expressive"


def smooth(x):
    x = min(max(x, 0.0), 1.0)
    return x * x * (3 - 2 * x)


def weight(t, length, loop):
    if loop:
        return 1.0
    return min(smooth(t / EASE_IN), smooth((length - t) / EASE_OUT))


def sample(keys, t):
    """A rotation channel's value at t (linear between keys; enough to judge travel)."""
    keys = sorted(keys, key=lambda k: k["time"])
    vals = [(k["time"], [k["data_points"][0][c] for c in "xyz"]) for k in keys]
    if t <= vals[0][0]:
        return vals[0][1]
    for (t0, v0), (t1, v1) in zip(vals, vals[1:]):
        if t0 <= t <= t1:
            f = 0 if t1 == t0 else (t - t0) / (t1 - t0)
            return [a + (b - a) * f for a, b in zip(v0, v1)]
    return vals[-1][1]


def num(v):
    try:
        return float(v)
    except (TypeError, ValueError):
        return None


def process(doc, model):
    store = doc.setdefault(STORE, {})
    changed = 0
    for anim in doc["animations"]:
        short = anim["name"].split(".")[-1]
        kind = face_rig.kind(short)
        if kind is None or short == "intro" or short in COMBINED or anim.get("hellcraft_flow"):
            continue
        if model == "emperor" and short not in EMPEROR_ONLY:
            continue
        L = float(anim["length"])
        loop = anim.get("loop") == "loop"
        kept = store.setdefault(anim["uuid"], {})
        ev = [t for t in face_rig.events(anim) if t > L * 0.15]
        hit = ev[0] if ev and kind in ("strike", "roar") else None
        factor = FACTORS[kind]
        for aid, animator in anim["animators"].items():
            if animator.get("type") != "bone" or animator["name"].startswith("face_"):
                continue
            own = [k for k in animator["keyframes"] if k["channel"] == "rotation" and k.get("color") != face_rig.MARK]
            if aid not in kept:
                kept[aid] = copy.deepcopy(own)
            original = copy.deepcopy(kept[aid])
            others = [k for k in animator["keyframes"] if not (k["channel"] == "rotation" and k.get("color") != face_rig.MARK)]
            if not original or any(num(k["data_points"][0][c]) is None for k in original for c in "xyz"):
                animator["keyframes"] = others + original
                continue
            out = []
            for k in original:
                w = weight(k["time"], L, loop)
                s = 1 + (factor - 1) * w
                k = copy.deepcopy(k)
                for c in "xyz":
                    k["data_points"][0][c] = round(float(k["data_points"][0][c]) * s, 3)
                out.append(k)
            if hit is not None and len(original) >= 2:
                at = round(hit + 0.12, 2)
                v1 = sample(out, hit)
                v0 = sample(out, max(0.0, hit - 0.15))
                travel = [b - a for a, b in zip(v0, v1)]
                if at < L - 0.1 and max(abs(d) for d in travel) > 8 and not any(abs(k["time"] - at) < 0.06 for k in out):
                    k = copy.deepcopy(out[0])
                    k["time"] = at
                    k["uuid"] = face_rig.uid(model, short, animator["name"], "follow", at)
                    for c, a, d in zip("xyz", sample(out, at), travel):
                        k["data_points"][0][c] = round(a + d * OVERSHOOT, 3)
                    out.append(k)
            animator["keyframes"] = others + sorted(out, key=lambda k: k["time"])
            changed += 1
    return changed


def main(models):
    for model in models or MODELS:
        doc = face_rig.load(model)
        n = process(doc, model)
        face_rig.save(model, doc)
        print(f"{model}: {n} bone tracks livened")


if __name__ == "__main__":
    main(sys.argv[1:])
