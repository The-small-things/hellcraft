"""The bosses' strings of blows, leaps and hops: animations made of whole-body poses with the feet on the ground.

The first animations moved one part at a time over frozen legs. These are drawn the way a fighter moves: the hips lead,
the shoulders follow and the hands arrive last (`LAG`), weight goes onto the leg that steps, and the legs are worked out
from where the feet stand (two-bone inverse kinematics), so a boss bends into its blows instead of sliding under them.
One animation holds a whole string of blows, each with its own events `flash<n>` (it shows itself) and `hit<n>` (it lands),
and `next` (it is free again); the server steps the body into each of them (hazard/guardian/GuardianFight.flow), so nothing
here moves the body across the floor.

An animation is a list of key poses `K(time, part=(x, y, z), ...)`: a bone's turn away from rest in degrees, `at` how far
the hips are moved, and `steps`: (from, to, foot, x, y, z), where a foot goes and how high it is lifted on the way. Each
part passes through its keys on a curve that never overshoots them; a part not named in a key simply passes that moment by.
Everything starts and ends at rest.

Edits the .bbmodel files in place, only the animations it writes (marked `hellcraft_flow`; expressive.py leaves them
alone). Run after expressive.py and before face_rig.py, then tools/gen_bosses.py:

    python3 tools/art/flow_anims.py [model ...]

Rotations follow Blockbench, like every model in tools/art. The model faces -Z and its right hand is on +X:
+X swings a hanging arm forward and up and tips a body or head back; +Y turns it to its own left; +Z swings a hanging arm
out to its right.
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import attack_anims  # noqa: E402
import render  # noqa: E402

TICK = 0.05
# how far behind the hips each part moves, in seconds (negative: ahead of its key)
LAG = {"hips": -0.06, "torso": -0.03, "head": 0.0, "arm": 0.0, "fore": 0.03, "end": 0.045}
# how far the written keys may stray from the pose, in degrees and model units
TOLERANCE = {"rotation": 1.2, "position": 0.25}


def K(t, **parts):
    return t, parts


class Rig:
    """What a model's parts are called, and which of them walk."""

    def __init__(self, model, hips, legs, parts, torso=None, head=None):
        self.model = model
        self.hips = hips
        self.legs = legs  # name -> (upper bone, lower bone, foot's height above the ground at rest)
        self.parts = parts  # short name -> (bone, lag group)
        self.torso = torso
        self.head = head


class Curve:
    """A value through its keys: piecewise cubic, no overshoot (Fritsch and Carlson), still at its ends."""

    def __init__(self, keys):
        self.t = [k[0] for k in keys]
        self.v = np.array([k[1] for k in keys], dtype=float)
        n = len(keys)
        self.m = np.zeros_like(self.v)
        for i in range(1, n - 1):
            h0, h1 = self.t[i] - self.t[i - 1], self.t[i + 1] - self.t[i]
            d0, d1 = (self.v[i] - self.v[i - 1]) / h0, (self.v[i + 1] - self.v[i]) / h1
            for c in range(self.v.shape[1]):
                if d0[c] * d1[c] > 0:
                    w0, w1 = 2 * h1 + h0, h1 + 2 * h0
                    self.m[i][c] = (w0 + w1) / (w0 / d0[c] + w1 / d1[c])

    def at(self, t):
        if t <= self.t[0]:
            return self.v[0]
        if t >= self.t[-1]:
            return self.v[-1]
        i = max(j for j in range(len(self.t)) if self.t[j] <= t)
        h = self.t[i + 1] - self.t[i]
        s = (t - self.t[i]) / h
        return ((1 + 2 * s) * (1 - s) ** 2 * self.v[i] + s * (1 - s) ** 2 * h * self.m[i]
                + s * s * (3 - 2 * s) * self.v[i + 1] + s * s * (s - 1) * h * self.m[i + 1])


def groups(doc):
    out = {}

    def walk(children, parent):
        for c in children:
            if isinstance(c, dict):
                out[c["name"]] = (c, parent)
                walk(c.get("children", []), c["name"])

    walk(doc["outliner"], None)
    return out


class Leg:
    def __init__(self, gs, upper, lower, sole):
        self.upper, self.lower = upper, lower
        u, lo = gs[upper][0], gs[lower][0]
        self.hip = np.array(u["origin"], dtype=float)
        self.rest_upper = np.array(u.get("rotation", [0, 0, 0]), dtype=float)
        self.rest_lower = np.array(lo.get("rotation", [0, 0, 0]), dtype=float)
        knee = np.array(lo["origin"], dtype=float)
        self.thigh = knee - self.hip
        self.shin = render.rot_matrix(self.rest_lower) @ np.array([0.0, sole - knee[1], 0.0])
        self.foot = knee + self.shin
        self.a = math.hypot(self.thigh[1], self.thigh[2])
        self.b = math.hypot(self.shin[1], self.shin[2])
        self.side = self.foot[0] - self.hip[0]

    def solve(self, target):
        """The turns (away from rest) of its two bones that put the foot at `target`, given in the hips' own frame."""
        v = target - self.hip
        z = math.atan2(v[0] - self.side, -v[1])
        down = math.hypot(v[0] - self.side, v[1])
        d = min(max(math.hypot(down, v[2]), abs(self.a - self.b) + 1), (self.a + self.b) * 0.999)
        line = math.atan2(-v[2], down)
        at_hip = math.acos(max(-1, min(1, (self.a ** 2 + d * d - self.b ** 2) / (2 * self.a * d))))
        at_knee = math.pi - math.acos(max(-1, min(1, (self.a ** 2 + self.b ** 2 - d * d) / (2 * self.a * self.b))))
        own_a = math.atan2(-self.thigh[2], -self.thigh[1])
        own_b = math.atan2(-self.shin[2], -self.shin[1])
        upper = line + at_hip - own_a
        lower = line + at_hip - at_knee - own_b - upper
        return (math.degrees(upper), 0.0, math.degrees(z)), (math.degrees(lower), 0.0, 0.0)


def foot_at(steps, t):
    """Where a foot stands or is on its way to, as an offset from rest."""
    here = np.zeros(3)
    for t0, t1, x, y, z in steps:
        to = np.array([x, 0.0, z], dtype=float)
        if t >= t1:
            here = to
            continue
        if t > t0:
            s = (t - t0) / (t1 - t0)
            e = s * s * (3 - 2 * s)
            return here + (to - here) * e + np.array([0, y * math.sin(math.pi * s), 0])
        break
    return here


def fewest(times, values, tolerance):
    """The few of these samples that a Catmull-Rom curve needs to come within `tolerance` of them all."""
    picked = {0, len(times) - 1}
    while True:
        keys = [(times[i], values[i], "catmullrom") for i in sorted(picked)]
        worst, at = tolerance, None
        for i, t in enumerate(times):
            off = float(np.abs(render.sample(keys, t) - values[i]).max())
            if off > worst:
                worst, at = off, i
        if at is None:
            return [(times[i], values[i]) for i in sorted(picked)]
        picked.add(at)


def animate(doc, rig, short, length, keys, events, steps=()):
    """Writes one animation from its key poses."""
    gs = groups(doc)
    legs = {n: Leg(gs, *spec) for n, spec in rig.legs.items()}
    names = {p for _, parts in keys for p in parts}
    curves = {}
    for p in names:
        own = sorted((t, parts[p]) for t, parts in keys if p in parts)
        curves[p] = Curve([(0.0, np.zeros(3))] + own + ([] if own[-1][0] >= length - 0.08 else [(length - 0.08, np.zeros(3))]))
    count = int(round(length / TICK))
    times = [round(i * TICK, 4) for i in range(count + 1)]
    tracks = {}

    def note(bone, channel, i, v):
        tracks.setdefault((bone, channel), [np.zeros(3)] * (count + 1))[i] = np.array(v, dtype=float)

    def value(p, t):
        if p not in curves:
            return np.zeros(3)
        lag = LAG["hips"] if p in ("at", "hips") else LAG[rig.parts[p][1]]
        return curves[p].at(t - lag) if 0 < t < length else curves[p].at(t)

    for i, t in enumerate(times):
        at, turn = value("at", t), value("hips", t)
        if "at" in curves or legs:
            note(rig.hips, "position", i, at)
        note(rig.hips, "rotation", i, turn)
        for p in names - {"at", "hips"}:
            note(rig.parts[p][0], "rotation", i, value(p, t))
        if rig.head and "head" not in names:
            # its eyes stay on its prey while the body turns under them
            torso = value("torso", t)
            yaw = torso[1] + (turn[1] if abs(turn[1]) < 90 else 0)
            note(rig.head, "rotation", i, (-0.55 * (torso[0] + turn[0]), -0.7 * yaw, -0.5 * (torso[2] + turn[2])))
        body = render.translate(at) @ render.affine(turn, gs[rig.hips][0]["origin"])
        back = np.linalg.inv(body)
        for n, leg in legs.items():
            own = [s[:2] + s[3:] for s in steps if s[2] == n]
            foot = leg.foot + foot_at(own, t)
            spun = render.affine((0, turn[1], 0), gs[rig.hips][0]["origin"]) if abs(turn[1]) > 60 else np.eye(4)
            up, low = leg.solve((back @ spun @ np.append(foot, 1))[:3])
            note(leg.upper, "rotation", i, up)
            note(leg.lower, "rotation", i, low)
    ids = attack_anims.bone_uuids(doc)
    a = attack_anims.blank(doc, short, length)
    a["hellcraft_flow"] = True
    for (bone, channel), values in tracks.items():
        if max(float(np.abs(v).max()) for v in values) < 0.05:
            continue
        frames = a["animators"].setdefault(ids[bone], {"name": bone, "type": "bone", "keyframes": []})["keyframes"]
        for t, v in fewest(times, values, TOLERANCE[channel]):
            frames.append(attack_anims.key(rig.model, short, bone, channel, t, [round(float(c), 2) for c in v]))
    a["animators"]["effects"] = attack_anims.events_animator(rig.model, short, events)
    attack_anims.put(doc, a)


def biped(model, hips, r, l, arms, torso="torso", head="head", sole=0.0, more=None):
    parts = {"torso": (torso, "torso"), "head": (head, "head"), "r": (arms[0], "arm"), "rf": (arms[1], "fore"), "l": (arms[2], "arm"),
             "lf": (arms[3], "fore")}
    parts.update(more or {})
    return Rig(model, hips, {"r": (*r, sole), "l": (*l, sole)}, parts, torso, head)


def hop(doc, rig, low, arms):
    """Springs back out of reach: a crouch, both feet off the ground, and a landing that gives at the knees."""
    animate(doc, rig, "hop", 0.85, [
        K(0.12, at=(0, -low, 2), torso=(-22, 0, 0), r=(-20, 0, arms * 0.6), l=(-20, 0, -arms * 0.6), rf=(20, 0, 0), lf=(20, 0, 0)),
        K(0.28, at=(0, low * 0.2, -4), torso=(8, 0, 0), r=(35, 0, arms), l=(35, 0, -arms), rf=(45, 0, 0), lf=(45, 0, 0)),
        K(0.55, at=(0, -low * 1.15, 3), torso=(-26, 0, 0), r=(10, 0, arms * 0.8), l=(10, 0, -arms * 0.8), rf=(30, 0, 0), lf=(30, 0, 0)),
    ], [(0.5, "land")], [(0.12, 0.5, "r", 0, low * 1.5, 6), (0.14, 0.54, "l", 0, low * 1.3, -6), (0.6, 0.76, "r", 0, 2, 0), (0.62, 0.78, "l", 0, 2, 0)])


# ----------------------------------------------------------------------------------------------- the bosses

def minotaur(doc):
    rig = biped("minotaur", "hips", ("right_thigh", "right_shin"), ("left_thigh", "left_shin"),
                ("right_arm", "right_forearm", "left_arm", "left_forearm"))
    # horns one way and straight back the other, a hoof scraping the ground, a barge that carries him clean through, and a kick behind
    animate(doc, rig, "rush", 3.7, [
        K(0.3, at=(4, -11, 4), hips=(-4, -14, 0), torso=(-34, -28, 10), head=(-8, -20, -14), r=(-30, 0, 28), rf=(55, 0, 0), l=(-20, 0, -30), lf=(60, 0, 0)),
        K(0.62, at=(-3, -6, -10), hips=(-2, 18, 0), torso=(-16, 34, -10), head=(30, 24, 22), r=(-40, 0, 40), rf=(40, 0, 0), l=(-45, 0, -40), lf=(40, 0, 0)),
        K(0.76, at=(-4, -8, -9), hips=(-4, 22, 0), torso=(-26, 42, -10), head=(4, 26, 16), r=(-35, 0, 40), rf=(50, 0, 0), l=(-45, 0, -36), lf=(50, 0, 0)),
        K(1.02, at=(3, -4, -11), hips=(0, -18, 0), torso=(-10, -34, 10), head=(38, -26, -24), r=(-45, 0, 44), rf=(35, 0, 0), l=(-40, 0, -44), lf=(35, 0, 0)),
        K(1.18, at=(3, -5, -8), hips=(0, -16, 0), torso=(-16, -30, 8), head=(30, -20, -18), r=(-30, 0, 36), rf=(45, 0, 0), l=(-30, 0, -36), lf=(45, 0, 0)),
        K(1.5, at=(0, -15, 7), hips=(-10, 4, 0), torso=(-48, 0, 0), head=(26, 0, 0), r=(-55, 0, 30), rf=(30, 0, 0), l=(-55, 0, -30), lf=(30, 0, 0)),
        K(1.78, at=(0, -17, 9), hips=(-12, -6, 0), torso=(-52, 6, 0), head=(30, -4, 0), r=(-62, 0, 34), rf=(30, 0, 0), l=(-60, 0, -34), lf=(30, 0, 0)),
        K(2.02, at=(0, -9, -14), hips=(-8, -16, 0), torso=(-36, -40, 6), head=(24, 46, 0), r=(-48, 0, 30), rf=(70, 0, 0), l=(62, 26, -8), lf=(100, 0, 0)),
        K(2.32, at=(0, -7, -10), hips=(-6, -14, 0), torso=(-30, -36, 6), head=(20, 42, 0), r=(-40, 0, 28), rf=(80, 0, 0), l=(55, 20, -8), lf=(105, 0, 0)),
        K(2.56, at=(-4, -6, 3), hips=(-8, 14, 0), torso=(-18, 22, 0), head=(4, 45, 0), r=(35, 0, 25), rf=(50, 0, 0), l=(25, 0, -25), lf=(50, 0, 0)),
        K(2.84, at=(-5, -3, -8), hips=(-34, 6, 0), torso=(-26, 8, 0), head=(10, 34, 0), r=(80, 0, 30), rf=(30, 0, 0), l=(80, 0, -30), lf=(30, 0, 0)),
        K(2.96, at=(-5, -3, -9), hips=(-38, 4, 0), torso=(-28, 6, 0), head=(12, 28, 0), r=(88, 0, 34), rf=(30, 0, 0), l=(88, 0, -34), lf=(30, 0, 0)),
        K(3.25, at=(0, -7, 0), hips=(-8, 0, 0), torso=(-18, 0, 0), head=(6, 0, 0), r=(20, 0, 16), rf=(35, 0, 0), l=(20, 0, -16), lf=(35, 0, 0)),
    ], [(0.25, "flash1"), (0.62, "hit1"), (0.7, "flash2"), (1.02, "hit2"), (1.35, "flash3"), (1.95, "hit3"), (2.42, "flash4"), (2.84, "hit4"), (3.4, "next")],
        [(0.32, 0.6, "l", -2, 8, -18), (0.72, 1.0, "r", 2, 8, -18), (1.08, 1.24, "l", 0, 4, 0), (1.24, 1.42, "r", 2, 9, -12), (1.42, 1.54, "r", 2, 1, 16),
         (1.54, 1.68, "r", 2, 9, -12), (1.68, 1.82, "r", 2, 1, 18), (1.9, 2.06, "r", 0, 16, -28), (2.02, 2.18, "l", 0, 16, -28), (2.1, 2.28, "r", 0, 4, 24),
         (2.24, 2.4, "l", 0, 12, 4), (2.34, 2.56, "r", 0, 16, -8), (2.56, 3.08, "r", 0, 46, 44), (3.08, 3.28, "r", 0, 8, 0), (3.3, 3.45, "l", 0, 3, 0)])
    # the mule's kick, for whoever stands behind him
    animate(doc, rig, "kick", 1.5, [
        K(0.4, at=(-4, -6, 3), hips=(-8, 14, 0), torso=(-18, 22, 0), head=(4, 45, 0), r=(35, 0, 25), rf=(50, 0, 0), l=(25, 0, -25), lf=(50, 0, 0)),
        K(0.7, at=(-5, -3, -8), hips=(-34, 6, 0), torso=(-26, 8, 0), head=(10, 30, 0), r=(80, 0, 30), rf=(30, 0, 0), l=(80, 0, -30), lf=(30, 0, 0)),
        K(0.82, at=(-5, -3, -9), hips=(-38, 4, 0), torso=(-28, 6, 0), head=(12, 24, 0), r=(88, 0, 34), rf=(30, 0, 0), l=(88, 0, -34), lf=(30, 0, 0)),
        K(1.1, at=(0, -7, 0), hips=(-8, 0, 0), torso=(-18, 0, 0), head=(6, 0, 0), r=(20, 0, 16), rf=(35, 0, 0), l=(20, 0, -16), lf=(35, 0, 0)),
    ], [(0.3, "flash1"), (0.7, "hit1"), (1.25, "next")],
        [(0.22, 0.42, "r", 0, 14, -8), (0.42, 0.96, "r", 0, 46, 44), (0.96, 1.16, "r", 0, 8, 0)])
    # he leaps, both fists over his head, and comes down with them
    animate(doc, rig, "leap", 2.1, [
        K(0.42, at=(0, -20, 4), hips=(-10, 0, 0), torso=(-38, 0, 0), head=(28, 0, 0), r=(-50, 0, 25), rf=(25, 0, 0), l=(-50, 0, -25), lf=(25, 0, 0)),
        K(0.72, at=(0, 2, 0), hips=(6, 0, 0), torso=(16, 0, 0), head=(-8, 0, 0), r=(165, 0, 10), rf=(35, 0, 0), l=(165, 0, -10), lf=(35, 0, 0)),
        K(0.95, at=(0, 2, 0), hips=(8, 0, 0), torso=(20, 0, 0), head=(-14, 0, 0), r=(178, 0, 8), rf=(50, 0, 0), l=(178, 0, -8), lf=(50, 0, 0)),
        K(1.15, at=(0, -20, -2), hips=(-12, 0, 0), torso=(-44, 0, 0), head=(26, 0, 0), r=(58, 0, -4), rf=(8, 0, 0), l=(58, 0, 4), lf=(8, 0, 0)),
        K(1.27, at=(0, -25, -2), hips=(-14, 0, 0), torso=(-50, 0, 0), head=(30, 0, 0), r=(50, 0, -4), rf=(12, 0, 0), l=(50, 0, 4), lf=(12, 0, 0)),
        K(1.6, at=(0, -14, 0), hips=(-6, 0, 0), torso=(-26, 0, 0), head=(20, 0, 0), r=(30, 0, 10), rf=(25, 0, 0), l=(30, 0, -10), lf=(25, 0, 0)),
    ], [(0.5, "flash1"), (1.15, "hit1"), (1.85, "next")],
        [(0.5, 1.12, "r", 4, 26, -10), (0.52, 1.12, "l", -4, 26, 10), (1.6, 1.8, "r", 0, 3, 0), (1.75, 1.95, "l", 0, 3, 0)])
    hop(doc, rig, 9, 30)


def vulcan(doc):
    rig = biped("vulcan", "hips", ("right_thigh", "right_shin"), ("left_thigh", "left_shin"),
                ("right_arm", "right_forearm", "left_arm", "left_forearm"), more={"hammer": ("hammer", "end"), "chain": ("chain", "end")})
    # the smith at his anvil, bent over the work with his chain hand holding it: a long stroke, two taps, and the slag flung up off the floor
    animate(doc, rig, "anvil", 3.7, [
        K(0.48, at=(0, -8, 4), hips=(-4, -8, 0), torso=(-8, -16, 4), head=(6, 10, 0), r=(168, -10, 0), rf=(45, 0, 0), hammer=(30, 0, 0), l=(46, 14, 0), lf=(12, 0, 0)),
        K(0.85, at=(0, -17, -6), hips=(-12, 4, 0), torso=(-40, 6, 0), head=(24, -4, 0), r=(66, 4, 0), rf=(4, 0, 0), hammer=(30, 0, 0), l=(64, 16, 0), lf=(8, 0, 0)),
        K(0.93, at=(0, -18, -6), hips=(-13, 4, 0), torso=(-42, 6, 0), head=(26, -4, 0), r=(66, 4, 0), rf=(8, 0, 0), hammer=(30, 0, 0), l=(64, 16, 0), lf=(8, 0, 0)),
        K(1.08, at=(0, -16, -5), hips=(-11, 2, 0), torso=(-36, 0, 0), head=(22, 0, 0), r=(92, 0, -4), rf=(72, 0, 0), hammer=(34, 0, 0), l=(62, 16, 0), lf=(8, 0, 0)),
        K(1.25, at=(0, -18, -6), hips=(-13, 4, 0), torso=(-41, 6, 0), head=(26, -4, 0), r=(66, 4, 0), rf=(6, 0, 0), hammer=(30, 0, 0), l=(64, 16, 0), lf=(8, 0, 0)),
        K(1.4, at=(0, -16, -5), hips=(-11, 2, 0), torso=(-37, 0, 0), head=(22, 0, 0), r=(88, 0, -4), rf=(62, 0, 0), hammer=(34, 0, 0), l=(62, 16, 0), lf=(8, 0, 0)),
        K(1.55, at=(0, -18, -6), hips=(-13, 4, 0), torso=(-42, 6, 0), head=(26, -4, 0), r=(66, 4, 0), rf=(6, 0, 0), hammer=(30, 0, 0), l=(64, 16, 0), lf=(8, 0, 0)),
        K(2.0, at=(4, -17, 7), hips=(-6, -26, 0), torso=(-34, -34, 8), head=(20, 34, 0), r=(-30, -8, 16), rf=(14, 0, 0), hammer=(-16, 0, 0), l=(50, 20, -10), lf=(30, 0, 0)),
        K(2.32, at=(0, -8, -8), hips=(-2, 8, 0), torso=(-6, 6, 0), head=(4, -4, 0), r=(72, 4, 0), rf=(2, 0, 0), hammer=(10, 0, 0), l=(0, 0, -34), lf=(35, 0, 0)),
        K(2.46, at=(-2, 2, -9), hips=(8, 20, 0), torso=(20, 18, -4), head=(-10, -14, 0), r=(142, 8, 0), rf=(10, 0, 0), hammer=(14, 0, 0), l=(-28, 0, -46), lf=(40, 0, 0)),
        K(2.62, at=(-2, 3, -8), hips=(9, 24, 0), torso=(25, 22, -4), head=(-14, -16, 0), r=(172, 10, 0), rf=(30, 0, 0), hammer=(26, 0, 0), l=(-34, 0, -48), lf=(40, 0, 0)),
        K(3.05, at=(0, -6, 0), hips=(-2, 4, 0), torso=(-14, 4, 0), head=(8, 0, 0), r=(50, 0, 6), rf=(25, 0, 0), hammer=(10, 0, 0), l=(5, 0, -14), lf=(25, 0, 0)),
    ], [(0.4, "flash1"), (0.85, "hit1"), (0.95, "flash2"), (1.25, "hit2"), (1.3, "flash3"), (1.55, "hit3"), (1.72, "flash4"), (2.36, "hit4"), (3.3, "next")],
        [(0.5, 0.8, "l", -5, 8, -16), (0.2, 0.45, "r", 5, 5, 8), (1.7, 1.95, "r", 7, 5, 12), (2.05, 2.34, "r", 3, 9, -20), (2.9, 3.1, "r", 0, 4, 0),
         (3.1, 3.3, "l", 0, 3, 0)])
    # the chain swung round him at the ankles
    animate(doc, rig, "whirl", 2.4, [
        K(0.55, at=(0, -8, 0), hips=(0, 40, 0), torso=(-10, 30, 0), l=(40, 50, -20), lf=(35, 0, 0), chain=(20, 0, 0), r=(30, 0, 30), rf=(50, 0, 0)),
        K(1.05, at=(0, -14, 0), hips=(0, -110, 0), torso=(-16, -20, 0), l=(24, 0, -52), lf=(5, 0, 0), chain=(0, 0, -20), r=(20, 0, 40), rf=(50, 0, 0)),
        K(1.45, at=(0, -14, 0), hips=(0, -300, 0), torso=(-14, -26, 0), l=(16, 0, -58), lf=(5, 0, 0), chain=(0, 0, -26), r=(20, 0, 44), rf=(50, 0, 0)),
        K(1.8, at=(0, -8, 0), hips=(0, -360, 0), torso=(-10, -10, 0), l=(10, 0, -30), lf=(20, 0, 0), chain=(0, 0, -8), r=(10, 0, 20), rf=(30, 0, 0)),
        K(2.4, hips=(0, -360, 0)),
    ], [(0.5, "flash1"), (1.05, "hit1"), (2.1, "next")])
    hop(doc, rig, 8, 24)


def cyclops(doc):
    rig = biped("cyclops", "hips", ("right_thigh", "right_shin"), ("left_thigh", "left_shin"),
                ("right_arm", "right_forearm", "left_arm", "left_forearm"), more={"maul": ("maul", "end")})
    # his maul swung up from the ground with both hands, like a stick at a ball, and then he jumps and sits down on whoever is left
    animate(doc, rig, "combo", 3.6, [
        K(0.6, at=(5, -8, 5), hips=(0, -30, 0), torso=(-16, -52, 10), head=(8, 58, 0), r=(66, -86, 0), rf=(30, 0, 0), maul=(30, 0, 0), l=(64, -44, 0), lf=(30, 0, 0)),
        K(0.94, at=(0, -13, -3), hips=(-8, 4, 0), torso=(-30, 2, 0), head=(20, 0, 0), r=(34, 4, 0), rf=(4, 0, 0), maul=(4, 0, 0), l=(36, -8, 0), lf=(18, 0, 0)),
        K(1.06, at=(-3, -4, -6), hips=(2, 24, 0), torso=(4, 36, -8), head=(-4, -20, 0), r=(98, 46, 0), rf=(8, 0, 0), maul=(-8, 0, 0), l=(90, 40, 0), lf=(35, 0, 0)),
        K(1.22, at=(-4, 0, -5), hips=(6, 34, 0), torso=(16, 50, -10), head=(-12, -44, 0), r=(136, 58, 0), rf=(34, 0, 0), maul=(-10, 0, 0), l=(118, 60, 0), lf=(55, 0, 0)),
        K(1.62, at=(0, -17, 5), hips=(-8, 4, 0), torso=(-34, 4, 0), head=(26, 0, 0), r=(-36, 0, 26), rf=(24, 0, 0), maul=(0, 0, 0), l=(-36, 0, -26), lf=(24, 0, 0)),
        K(1.92, at=(0, 26, 0), hips=(14, 0, 0), torso=(-6, 0, 0), head=(-20, 0, 0), r=(140, 0, 46), rf=(25, 0, 0), maul=(20, 0, 0), l=(140, 0, -46), lf=(25, 0, 0)),
        K(2.15, at=(0, -26, 8), hips=(18, 0, 0), torso=(-20, 0, 0), head=(10, 0, 0), r=(60, 0, 40), rf=(20, 0, 0), maul=(10, 0, 0), l=(60, 0, -40), lf=(20, 0, 0)),
        K(2.28, at=(0, -29, 8), hips=(14, 0, 0), torso=(-32, 0, 0), head=(20, 0, 0), r=(35, 0, 34), rf=(20, 0, 0), maul=(10, 0, 0), l=(35, 0, -34), lf=(20, 0, 0)),
        K(2.6, at=(0, -27, 8), hips=(16, 0, 0), torso=(-22, 0, 0), head=(4, 14, 8), r=(22, 0, 26), rf=(25, 0, 0), maul=(10, 0, 0), l=(22, 0, -26), lf=(25, 0, 0)),
        K(3.05, at=(0, -13, -2), hips=(-6, 0, 0), torso=(-28, 0, 0), head=(16, 0, 0), r=(30, 0, 8), rf=(20, 0, 0), maul=(10, 0, 0), l=(30, 0, -8), lf=(20, 0, 0)),
    ], [(0.45, "flash1"), (0.96, "hit1"), (1.45, "flash2"), (2.15, "hit2"), (3.3, "next")],
        [(0.3, 0.55, "l", -4, 4, -6), (0.7, 0.98, "l", -5, 6, -14), (1.4, 1.58, "l", -3, 4, 0), (1.72, 2.13, "r", 5, 34, -26), (1.72, 2.13, "l", -5, 34, -26),
         (2.72, 2.92, "r", 3, 7, 0), (2.86, 3.08, "l", -3, 7, 0), (3.2, 3.35, "r", 0, 3, 0), (3.35, 3.5, "l", 0, 3, 0)])


def plutus(doc):
    rig = biped("plutus", "body", ("leg_r", "shin_r"), ("leg_l", "shin_l"), ("arm_r", "forearm_r", "arm_l", "forearm_l"), torso="belly",
                more={"cloak": ("cloak", "end"), "belly": ("belly", "end")})
    rig.torso = None
    # he counts his coin on the floor with his fists, each quicker than the last, then drops his whole weight on both and hangs there puffing
    beats = [(0.8, "r"), (1.3, "l"), (1.72, "r"), (2.06, "l")]
    counting = [K(0.42, at=(4, 1, 5), hips=(10, -12, 5), head=(-4, 8, 0), r=(166, 0, -6), rf=(40, 0, 0), l=(40, 0, -10), lf=(25, 0, 0))]
    for i, (hit, side) in enumerate(beats):
        up, m = "l" if side == "r" else "r", 1 if side == "r" else -1
        counting.append(K(hit, at=(-3 * m, -15 - i, -8), hips=(-31 - i, 9 * m, -7 * m), head=(24, -6 * m, 0),
                          **{side: (52, 4 * m, -8 * m), side + "f": (-16, 0, 0), up: (84, 0, 10 * -m), up + "f": (45, 0, 0)}))
        if i < 3:
            gap = beats[i + 1][0] - hit
            counting.append(K(hit + gap * 0.52, at=(-3 * m, -7 - i, -3), hips=(-12 - i, 10 * m, -5 * m), head=(10, -8 * m, 0),
                              **{side: (52, 2 * m, -8 * m), side + "f": (0, 0, 0), up: (158 - 6 * i, 0, 6 * m), up + "f": (40, 0, 0)}))
    animate(doc, rig, "pummel", 4.3, counting + [
        K(2.52, at=(0, 5, 9), hips=(20, 0, 0), head=(-12, 0, 0), r=(172, 0, 14), rf=(35, 0, 0), l=(172, 0, -14), lf=(35, 0, 0)),
        K(2.68, at=(0, 6, 9), hips=(22, 0, 0), head=(-14, 0, 0), r=(180, 0, 12), rf=(45, 0, 0), l=(180, 0, -12), lf=(45, 0, 0)),
        K(2.96, at=(0, -18, -9), hips=(-28, 0, 0), head=(20, 0, 0), r=(58, 0, -8), rf=(-14, 0, 0), l=(58, 0, 8), lf=(-14, 0, 0)),
        K(3.08, at=(0, -21, -9), hips=(-31, 0, 0), head=(22, 0, 0), r=(52, 0, -8), rf=(-8, 0, 0), l=(52, 0, 8), lf=(-8, 0, 0)),
        K(3.35, at=(0, -17, -7), hips=(-24, 0, 0), head=(6, 0, 0), r=(56, 0, -6), rf=(-6, 0, 0), l=(56, 0, 6), lf=(-6, 0, 0)),
        K(3.65, at=(0, -20, -8), hips=(-29, 0, 0), head=(20, 0, 0), r=(52, 0, -6), rf=(-6, 0, 0), l=(52, 0, 6), lf=(-6, 0, 0)),
        K(3.95, at=(0, -9, -3), hips=(-11, 0, 0), head=(6, 0, 0), r=(26, 0, 0), rf=(5, 0, 0), l=(26, 0, 0), lf=(5, 0, 0)),
    ], [(0.35, "flash1"), (0.8, "hit1"), (0.92, "flash2"), (1.3, "hit2"), (1.38, "flash3"), (1.72, "hit3"), (1.78, "flash4"), (2.06, "hit4"), (2.36, "flash5"),
        (2.96, "hit5"), (4.1, "next")],
        [(0.46, 0.78, "l", -4, 7, -14), (0.96, 1.26, "r", 4, 7, -14), (1.4, 1.7, "l", -5, 6, -6), (1.8, 2.04, "r", 5, 6, -6), (2.2, 2.45, "l", -5, 5, 2),
         (2.66, 2.94, "r", 6, 6, -12), (3.8, 3.98, "r", 0, 4, 0), (3.95, 4.12, "l", 0, 3, 0)])
    # he turns on whoever is at his back
    animate(doc, rig, "backhand", 1.7, [
        K(0.42, at=(-4, -5, 0), hips=(0, 45, 0), head=(0, -30, 0), r=(70, 70, 0), rf=(50, 0, 0), l=(20, 0, -20), lf=(35, 0, 0)),
        K(0.8, at=(4, -8, 4), hips=(4, -75, 4), head=(0, -30, 0), r=(80, -60, 0), rf=(-14, 0, 0), l=(25, 0, -45), lf=(30, 0, 0)),
        K(0.94, at=(4, -8, 4), hips=(4, -92, 4), head=(0, -20, 0), r=(80, -84, 0), rf=(-10, 0, 0), l=(25, 0, -50), lf=(30, 0, 0)),
        K(1.25, at=(0, -4, 0), hips=(0, -30, 0), head=(0, 10, 0), r=(35, -20, 10), rf=(15, 0, 0), l=(10, 0, -20), lf=(20, 0, 0)),
    ], [(0.35, "flash1"), (0.8, "hit1"), (1.5, "next")])
    hop(doc, rig, 7, 20)


def phlegyas(doc):
    rig = biped("phlegyas", "hips", ("leg_r", "shin_r"), ("leg_l", "shin_l"), ("arm_r", "forearm_r", "arm_l", "forearm_l"),
                more={"oar": ("oar", "end"), "rh": ("hand_r", "end")})
    # the ferryman's three uses for an oar: a thrust with it level, a long haul in with its blade hooked, and driven straight down like a pole
    animate(doc, rig, "flurry", 3.7, [
        K(0.45, at=(4, -7, 8), hips=(0, -12, 0), torso=(-4, -20, 0), head=(4, 24, 0), r=(-52, 8, 8), rf=(98, 24, 0), oar=(42, 0, 0), l=(58, -30, 0), lf=(20, 0, 0)),
        K(0.8, at=(-2, -10, -13), hips=(-6, 14, 0), torso=(-16, 20, 0), head=(10, -24, 0), r=(82, -32, 0), rf=(-16, 0, 0), oar=(26, 0, 0), l=(-30, 0, -20), lf=(50, 0, 0)),
        K(0.95, at=(-2, -10, -14), hips=(-6, 15, 0), torso=(-16, 23, 0), head=(10, -26, 0), r=(82, -35, 0), rf=(-14, 0, 0), oar=(26, 0, 0), l=(-34, 0, -20), lf=(50, 0, 0)),
        K(1.28, at=(-2, -7, -10), hips=(-4, 6, 0), torso=(-10, 10, 6), head=(6, -8, 0), r=(86, -34, 0), rf=(-8, 0, 0), oar=(4, 0, 30), l=(20, 0, -24), lf=(40, 0, 0)),
        K(1.5, at=(-1, -7, -7), hips=(-4, 8, 0), torso=(-10, 16, 0), head=(6, -12, 0), r=(74, -6, 0), rf=(-4, 0, 0), oar=(0, 0, 40), l=(66, -20, 0), lf=(10, 0, 0)),
        K(1.8, at=(4, -10, 13), hips=(8, -30, 0), torso=(20, -36, 0), head=(-4, 50, 0), r=(-34, -14, 12), rf=(92, 0, 0), oar=(24, 0, 30), l=(24, -30, 0), lf=(80, 0, 0)),
        K(2.2, at=(2, 4, 4), hips=(4, -6, 0), torso=(14, -6, 0), head=(-6, 6, 0), r=(140, 10, 0), rf=(22, 0, 0), oar=(-164, 0, 0), l=(140, -10, 0), lf=(22, 0, 0)),
        K(2.34, at=(2, 5, 4), hips=(5, -4, 0), torso=(17, -4, 0), head=(-10, 4, 0), r=(150, 10, 0), rf=(24, 0, 0), oar=(-174, 0, 0), l=(150, -10, 0), lf=(24, 0, 0)),
        K(2.6, at=(0, -13, -9), hips=(-10, 0, 0), torso=(-32, 0, 0), head=(22, 0, 0), r=(78, 12, 0), rf=(8, 0, 0), oar=(-48, 0, 0), l=(78, -12, 0), lf=(8, 0, 0)),
        K(2.74, at=(0, -16, -9), hips=(-12, 0, 0), torso=(-36, 0, 0), head=(26, 0, 0), r=(74, 12, 0), rf=(12, 0, 0), oar=(-46, 0, 0), l=(74, -12, 0), lf=(12, 0, 0)),
        K(3.1, at=(0, -13, -7), hips=(-9, 0, 0), torso=(-28, 0, 0), head=(18, 0, 0), r=(70, 10, 0), rf=(14, 0, 0), oar=(-48, 0, 0), l=(70, -10, 0), lf=(14, 0, 0)),
    ], [(0.32, "flash1"), (0.8, "hit1"), (1.12, "flash2"), (1.6, "hit2"), (1.95, "flash3"), (2.6, "hit3"), (3.45, "next")],
        [(0.5, 0.78, "l", -3, 6, -18), (0.2, 0.42, "r", 3, 4, 8), (1.5, 1.76, "l", -3, 5, -4), (2.3, 2.56, "l", -4, 7, -14), (3.1, 3.3, "r", 0, 3, 0),
         (3.28, 3.48, "l", 0, 3, 0)])


def cerberus(doc):
    legs = {"fr": ("front_leg_r", "front_paw_r", 0.0), "fl": ("front_leg_l", "front_paw_l", 0.0), "br": ("back_leg_r", "back_hock_r", 0.0),
            "bl": ("back_leg_l", "back_hock_l", 0.0)}
    parts = {f"tail{i}": (f"tail_{i}", "end" if i > 3 else "fore") for i in range(1, 7)}
    for s, n in (("m", "mid"), ("r", "right"), ("l", "left")):
        parts.update({f"n{s}": (f"neck_{n}", "torso"), f"k{s}": (f"neck2_{n}", "arm"), f"h{s}": (f"head_{n}", "fore"), f"j{s}": (f"jaw_{n}", "arm")})
    rig = Rig("cerberus", "body", legs, parts)

    def heads(neck, second, head, jaw, only="mrl"):
        out = {}
        for s in only:
            out.update({f"n{s}": neck, f"k{s}": second, f"h{s}": head, f"j{s}": (jaw, 0, 0)})
        return out

    def tail(y, x=0.0):
        return {f"tail{i}": (x, y, 0) for i in range(1, 7)}

    # he gathers himself and springs
    animate(doc, rig, "pounce", 2.0, [
        K(0.42, at=(0, -15, 10), hips=(5, 0, 0), **heads((-22, 0, 0), (12, 0, 0), (16, 0, 0), -6), **tail(0, 7)),
        K(0.72, at=(0, 2, -4), hips=(16, 0, 0), **heads((16, 0, 0), (8, 0, 0), (-4, 0, 0), -30), **tail(0, -6)),
        K(0.98, at=(0, 2, -4), hips=(-6, 0, 0), **heads((8, 0, 0), (6, 0, 0), (-10, 0, 0), -36), **tail(0, 5)),
        K(1.15, at=(0, -16, -6), hips=(-10, 0, 0), **heads((-26, 0, 0), (-6, 0, 0), (12, 0, 0), -14), **tail(0, 10)),
        K(1.28, at=(0, -19, -6), hips=(-10, 0, 0), **heads((-30, 0, 0), (-6, 0, 0), (16, 0, 0), -4), **tail(0, 8)),
        K(1.6, at=(0, -7, 0), hips=(-2, 0, 0), **heads((-10, 0, 0), (2, 0, 0), (8, 0, 0), -10), **tail(0, 2)),
    ], [(0.5, "flash1"), (1.12, "hit1"), (1.75, "next")],
        [(0.46, 1.04, "fr", 2, 26, -22), (0.48, 1.06, "fl", -2, 26, -22), (0.54, 1.16, "br", 0, 20, 14), (0.54, 1.16, "bl", 0, 20, 14),
         (1.45, 1.62, "fr", 0, 5, 0), (1.55, 1.72, "fl", 0, 5, 0), (1.62, 1.78, "br", 0, 4, 0), (1.7, 1.86, "bl", 0, 4, 0)])
    # a head at a time, each at its own side: left, right, middle, and again, the last with all his neck behind it; then they hang panting
    side = {"l": 1, "r": -1, "m": 0}
    snaps = [(0.6, "l"), (0.95, "r"), (1.3, "m"), (1.65, "l"), (2.0, "r")]
    feeding = [K(0.28, at=(0, -7, 6), hips=(6, 0, 0), **tail(0, 5), jr=(-14, 0, 0), jm=(-14, 0, 0))]
    for i, (hit, s) in enumerate(snaps):
        y = side[s]
        feeding += [
            K(hit - 0.2, **heads((20, 10 * y, 6 * y), (14, 4 * y, 0), (-14, 0, 0), -38, s)),
            K(hit, at=(-5 * y, -10, -7), hips=(-6, 9 * y, 5 * y), **tail(-9 * y, 2), **heads((-24, 26 * y, -10 * y), (-12, 12 * y, 0), (12, 6 * y, 0), 3, s)),
            K(hit + 0.08, **heads((-24, 24 * y, -10 * y), (-12, 12 * y, 0), (16, 4 * y, 10 * (y or 1)), 3, s)),
            K(hit + 0.24, **heads((-4, 8 * y, 0), (2, 2 * y, 0), (0, 0, 0), -14, s)),
        ]
    animate(doc, rig, "maul", 4.0, feeding + [
        K(2.4, at=(0, -11, 13), hips=(5, 0, 0), **tail(0, 7), **heads((30, 0, 0), (20, 0, 0), (-18, 0, 0), -40, "m"), **heads((14, 0, 0), (8, 0, 0), (-8, 0, 0), -20, "rl")),
        K(2.7, at=(0, -11, -15), hips=(-7, 0, 0), **tail(0, -5), **heads((-24, 0, 0), (-16, 0, 0), (16, 0, 0), 4, "m"),
          **heads((-6, 0, 0), (-6, 0, 0), (2, 0, 0), -30, "rl")),
        K(2.82, at=(0, -12, -15), **heads((-26, 0, 0), (-16, 0, 0), (20, 0, 12), 4, "m"), **heads((-8, 0, 0), (-6, 0, 0), (2, 0, 0), -26, "rl")),
        K(3.1, at=(0, -10, -4), hips=(-3, 0, 0), **tail(0, -3), **heads((-26, 0, 0), (-4, 0, 0), (22, 0, 0), -26)),
        K(3.3, at=(0, -8, -4), **heads((-22, 0, 0), (-4, 0, 0), (20, 0, 0), -12)),
        K(3.5, at=(0, -10, -4), hips=(-3, 0, 0), **heads((-26, 0, 0), (-4, 0, 0), (22, 0, 0), -28)),
        K(3.7, at=(0, -7, -2), **heads((-16, 0, 0), (-2, 0, 0), (14, 0, 0), -12)),
    ], [(0.25, "flash1"), (0.6, "hit1"), (0.65, "flash2"), (0.95, "hit2"), (1.0, "flash3"), (1.3, "hit3"), (1.35, "flash4"), (1.65, "hit4"), (1.7, "flash5"),
        (2.0, "hit5"), (2.2, "flash6"), (2.7, "hit6"), (3.5, "next")],
        [(0.4, 0.58, "fl", -4, 9, -10), (0.76, 0.93, "fr", 4, 9, -10), (1.1, 1.28, "bl", 0, 7, -8), (1.44, 1.62, "br", 0, 7, -8), (1.8, 1.98, "fl", -2, 8, -4),
         (2.2, 2.4, "fr", 2, 6, 4), (2.46, 2.68, "fr", 4, 12, -20), (2.5, 2.72, "fl", -4, 12, -20), (3.1, 3.28, "bl", 0, 5, 0), (3.25, 3.42, "br", 0, 5, 0),
         (3.4, 3.58, "fr", 0, 5, 0), (3.55, 3.74, "fl", 0, 5, 0)])
    # the serpent of his tail, for whoever stands behind him
    animate(doc, rig, "lash", 1.7, [
        K(0.42, at=(4, -5, 0), hips=(0, 12, 0), **heads((4, 24, 0), (0, 8, 0), (0, 8, 0), -14), **tail(22, 3)),
        K(0.78, at=(-4, -7, 0), hips=(0, -10, 0), **heads((4, 10, 0), (0, 4, 0), (0, 4, 0), -24), **tail(-14, 0)),
        K(0.94, at=(-4, -7, 0), hips=(0, -14, 0), **heads((4, 4, 0), (0, 2, 0), (0, 0, 0), -20), **tail(-24, 1)),
        K(1.25, at=(0, -3, 0), **heads((2, 0, 0), (0, 0, 0), (0, 0, 0), -6), **tail(-6, 0)),
    ], [(0.35, "flash1"), (0.78, "hit1"), (1.45, "next")], [(0.2, 0.42, "br", 4, 5, 6), (0.24, 0.48, "bl", -4, 5, 6), (1.2, 1.38, "br", 0, 4, 0), (1.3, 1.48, "bl", 0, 4, 0)])
    animate(doc, rig, "hop", 0.85, [
        K(0.12, at=(0, -10, -4), hips=(-4, 0, 0), **heads((-10, 0, 0), (4, 0, 0), (6, 0, 0), -6)),
        K(0.3, at=(0, 3, 4), hips=(8, 0, 0), **heads((12, 0, 0), (4, 0, 0), (-6, 0, 0), -22)),
        K(0.55, at=(0, -12, 3), hips=(-3, 0, 0), **heads((-12, 0, 0), (4, 0, 0), (8, 0, 0), -14)),
    ], [(0.5, "land")], [(0.12, 0.48, "fr", 0, 16, 6), (0.12, 0.48, "fl", 0, 16, 6), (0.16, 0.54, "br", 0, 14, -4), (0.16, 0.54, "bl", 0, 14, -4),
                         (0.6, 0.74, "fr", 0, 2, 0), (0.6, 0.76, "fl", 0, 2, 0), (0.62, 0.76, "br", 0, 2, 0), (0.62, 0.78, "bl", 0, 2, 0)])


def minos(doc):
    rig = Rig("minos", "waist", {}, {"torso": ("torso", "torso"), "head": ("head", "head"), "r": ("arm_r", "arm"), "rf": ("forearm_r", "fore"),
                                     "rh": ("hand_r", "end"), "l": ("arm_l", "arm"), "lf": ("forearm_l", "fore"), "lh": ("hand_l", "end"),
                                     **{f"tail{i}": (f"tail_{i}", "end") for i in range(1, 9)}}, "torso", "head")
    # the judge reads a sentence: one claw straight down like a gavel, his tail once round the floor, and both hands shut like a book
    def coil(first, rest):
        return {"tail1": (0, first, 0), **{f"tail{i}": (0, rest - i * 0.8 * (1 if rest > 0 else -1 if rest < 0 else 0), 0) for i in range(2, 9)}}

    animate(doc, rig, "rend", 4.3, [
        K(0.6, at=(0, 5, 5), hips=(8, -12, 0), torso=(16, -14, 4), head=(-10, 12, 0), r=(156, -6, 6), rf=(-14, 0, 0), rh=(-24, 0, 0), l=(16, 0, -18), lf=(10, 0, 0)),
        K(0.92, at=(0, 6, 6), hips=(9, -13, 0), torso=(19, -16, 4), head=(-12, 14, 0), r=(168, -6, 6), rf=(-4, 0, 0), rh=(-30, 0, 0), l=(18, 0, -20), lf=(10, 0, 0),
          **coil(0, 0)),
        K(1.12, at=(0, -7, -9), hips=(-20, 6, 0), torso=(-34, 10, 0), head=(26, -8, 0), r=(58, 4, 0), rf=(-40, 0, 0), rh=(26, 0, 0), l=(-24, 0, -26), lf=(16, 0, 0)),
        K(1.26, at=(0, -9, -9), hips=(-22, 6, 0), torso=(-38, 10, 0), head=(30, -8, 0), r=(52, 4, 0), rf=(-36, 0, 0), rh=(28, 0, 0), l=(-28, 0, -28), lf=(16, 0, 0)),
        K(1.75, at=(0, 2, 2), hips=(4, 24, -3), torso=(8, 16, 0), head=(0, -34, 0), r=(24, -20, 30), rf=(10, 0, 0), rh=(0, 0, 0), l=(24, 20, -30), lf=(10, 0, 0),
          **coil(-88, -14)),
        K(2.0, at=(0, 2, 2), hips=(4, 26, -3), torso=(8, 18, 0), head=(0, -38, 0), r=(28, -24, 36), rf=(6, 0, 0), l=(28, 24, -36), lf=(6, 0, 0), **coil(-104, -22)),
        K(2.22, hips=(2, -8, 3), torso=(0, -8, 0), head=(4, 10, 0), r=(30, -20, 44), rf=(4, 0, 0), l=(30, 20, -44), lf=(4, 0, 0), **coil(90, -30)),
        K(2.5, hips=(0, -26, 4), torso=(-4, -16, 0), head=(4, 34, 0), r=(24, -10, 34), rf=(8, 0, 0), l=(24, 10, -34), lf=(8, 0, 0), **coil(346, -26)),
        K(2.92, at=(0, 5, 6), hips=(8, 0, 0), torso=(16, 0, 0), head=(-10, 0, 0), r=(80, -84, 0), rf=(-30, 0, 0), rh=(-20, 0, 0), l=(80, 84, 0), lf=(-30, 0, 0),
          lh=(-20, 0, 0), **coil(360, -6)),
        K(3.26, at=(0, -4, -9), hips=(-14, 0, 0), torso=(-20, 0, 0), head=(16, 0, 0), r=(74, 22, 0), rf=(-34, 0, 0), rh=(14, 0, 0), l=(74, -22, 0), lf=(-34, 0, 0),
          lh=(14, 0, 0)),
        K(3.4, at=(0, -5, -9), hips=(-15, 0, 0), torso=(-23, 0, 0), head=(18, 0, 0), r=(70, 28, 0), rf=(-30, 0, 0), rh=(18, 0, 0), l=(70, -28, 0), lf=(-30, 0, 0),
          lh=(18, 0, 0), **coil(360, 0)),
        K(3.8, at=(0, -2, -3), hips=(-5, 0, 0), torso=(-8, 0, 0), head=(6, 0, 0), r=(24, 4, 6), rf=(-6, 0, 0), rh=(0, 0, 0), l=(24, -4, -6), lf=(-6, 0, 0), lh=(0, 0, 0)),
        K(4.3, tail1=(0, 360, 0)),
    ], [(0.55, "flash1"), (1.12, "hit1"), (1.6, "flash2"), (2.2, "hit2"), (2.65, "flash3"), (3.26, "hit3"), (4.1, "next")])


def farinata(doc):
    rig = Rig("farinata", "body", {}, {"torso": ("torso", "torso"), "head": ("head", "head"), "r": ("right_arm", "arm"), "rf": ("right_forearm", "fore"),
                                       "l": ("left_arm", "arm"), "lf": ("left_forearm", "fore")}, "torso", "head")
    # one hand behind his back, chin up, he flicks fire off the other's fingertips: out, back, out; then lifts it and lets it fall
    away = {"l": (-34, 0, 20), "lf": (24, 0, 34)}
    animate(doc, rig, "scorn", 3.8, [
        K(0.38, hips=(2, 10, 0), torso=(8, 18, 0), head=(8, -14, 6), r=(58, 58, 0), rf=(88, 0, 0), **away),
        K(0.75, hips=(0, -8, 0), torso=(6, -14, 0), head=(10, 10, 6), r=(84, -26, 0), rf=(4, 0, 0), **away),
        K(0.86, hips=(0, -8, 0), torso=(6, -16, 0), head=(10, 12, 6), r=(82, -40, 0), rf=(8, 0, 0), **away),
        K(1.04, hips=(1, -7, 0), torso=(7, -14, 0), head=(10, 10, 5), r=(70, -48, 0), rf=(66, 0, 0), **away),
        K(1.25, hips=(0, 4, 0), torso=(6, 8, 0), head=(10, -6, 4), r=(84, 18, 0), rf=(4, 0, 0), **away),
        K(1.36, hips=(0, 5, 0), torso=(6, 10, 0), head=(10, -8, 4), r=(82, 32, 0), rf=(8, 0, 0), **away),
        K(1.54, hips=(1, 7, 0), torso=(7, 13, 0), head=(10, -10, 5), r=(64, 50, 0), rf=(78, 0, 0), **away),
        K(1.75, hips=(0, -7, 0), torso=(6, -12, 0), head=(10, 10, 6), r=(84, -22, 0), rf=(4, 0, 0), **away),
        K(1.88, hips=(0, -8, 0), torso=(6, -15, 0), head=(10, 12, 6), r=(82, -38, 0), rf=(8, 0, 0), **away),
        K(2.35, at=(0, 2, 3), hips=(8, 0, 0), torso=(15, -4, 0), head=(8, 0, 0), r=(172, 0, 8), rf=(12, 0, 0), **away),
        K(2.52, at=(0, 2, 3), hips=(9, 0, 0), torso=(17, -4, 0), head=(8, 0, 0), r=(180, 0, 8), rf=(20, 0, 0), **away),
        K(2.72, at=(0, -1, -3), hips=(-9, 4, 0), torso=(-14, 10, 0), head=(16, -8, 0), r=(76, 4, 0), rf=(0, 0, 0), l=(-44, 0, 26), lf=(24, 0, 34)),
        K(2.9, at=(0, -1, -3), hips=(-9, 4, 0), torso=(-16, 12, 0), head=(18, -8, 0), r=(66, 4, 0), rf=(0, 0, 0), l=(-44, 0, 26), lf=(24, 0, 34)),
        K(3.3, hips=(0, 0, 0), torso=(4, 0, 0), head=(8, 0, 0), r=(28, 14, 0), rf=(50, 0, 0), l=(-20, 0, 12), lf=(16, 0, 18)),
    ], [(0.3, "flash1"), (0.75, "hit1"), (0.85, "flash2"), (1.25, "hit2"), (1.35, "flash3"), (1.75, "hit3"), (2.1, "flash4"), (2.72, "hit4"), (3.6, "next")])


def seraph(doc):
    parts = {"torso": ("chest", "torso"), "head": ("head", "head"), "r": ("right_arm", "arm"), "l": ("left_arm", "arm"), "rw": ("right_wing", "arm"),
             "rt": ("right_wing_tip", "end"), "lw": ("left_wing", "arm"), "lt": ("left_wing_tip", "end"), "rfw": ("right_foot_wing", "end"),
             "lfw": ("left_foot_wing", "end"), "rf": ("right_forearm", "fore"), "lf": ("left_forearm", "fore")}
    rig = Rig("seraph", "body", {}, parts, "chest", "head")
    # a waltz: three times it whirls right through its prey with its wings out like a skirt, then folds them round itself and throws them open
    def spread(back, up, tip):
        return {"rw": (0, -back, up), "rt": (0, -tip, up * 0.4), "lw": (0, back, -up), "lt": (0, tip, -up * 0.4)}

    waltz = []
    for i in range(3):
        t, turned = 0.85 * i, 360 * i
        waltz += [
            K(0.44 + t, at=(0, 4, 4), hips=(6, turned - 34, -6), torso=(6, -12, 0), r=(10, -20, 40), l=(30, 0, -30), **spread(34, 26, 24)),
            K(0.72 + t, at=(0, -3, -3), hips=(-12, turned + 110, 10), torso=(-8, 16, 0), r=(80, -40, 30), l=(20, 0, -70), **spread(-6, 8, -6)),
            K(0.96 + t, at=(0, 0, 0), hips=(-6, turned + 320, 6), torso=(-4, 14, 0), r=(60, -30, 50), l=(30, 0, -60), **spread(10, 14, 6)),
        ]
    animate(doc, rig, "dance", 4.4, waltz + [
        K(2.8, at=(0, 1, 0), hips=(0, 1080, 0), torso=(-2, 0, 0), r=(30, 0, 30), l=(30, 0, -30), **spread(4, 10, 0)),
        K(3.12, at=(0, -7, -2), hips=(-10, 1080, 0), torso=(-22, 0, 0), head=(-10, 0, 0), r=(70, 40, 0), l=(70, -40, 0), **spread(-104, -8, -44)),
        K(3.4, at=(0, 9, 0), hips=(8, 1080, 0), torso=(18, 0, 0), head=(-12, 0, 0), r=(20, 0, 96), l=(20, 0, -96), **spread(26, 40, 18)),
        K(3.56, at=(0, 11, 0), hips=(10, 1080, 0), torso=(22, 0, 0), head=(-16, 0, 0), r=(14, 0, 112), l=(14, 0, -112), **spread(38, 48, 26)),
        K(3.95, at=(0, 4, 0), hips=(2, 1080, 0), torso=(4, 0, 0), head=(0, 0, 0), r=(10, 0, 40), l=(10, 0, -40), **spread(14, 16, 10)),
        K(4.4, hips=(0, 1080, 0)),
    ], [(0.15, "flash1"), (0.6, "hit1"), (1.02, "flash2"), (1.45, "hit2"), (1.87, "flash3"), (2.3, "hit3"), (2.8, "flash4"), (3.36, "hit4"), (4.1, "next")])


def fallen_seraph(doc):
    parts = {"torso": ("torso", "torso"), "head": ("head", "head"), "r": ("right_arm", "arm"), "l": ("left_arm", "arm"), "b": ("blade", "arm"),
             "rl": ("right_leg", "hips"), "ll": ("left_leg", "hips")}
    for s, n in (("rw", "right_wing"), ("lw", "left_wing")):
        parts.update({f"{s}{i}": (f"{n}{i}", "end") for i in range(3)})
    rig = Rig("fallen_seraph", "body", {}, parts, "torso", "head")

    def arm(x, y, z=0.0):
        """His sword arm and the blade in it."""
        return {"r": (x, y, z), "b": (x, y, z)}

    def wings(back, up=0.0):
        """Both sets of wings swept back (degrees) and raised."""
        out = {}
        for i in range(3):
            out[f"rw{i}"] = (0, -back, up)
            out[f"lw{i}"] = (0, back, -up)
        return out

    # five cuts without a pause: across, back, up from under, round, and down
    animate(doc, rig, "dance", 3.3, [
        K(0.26, at=(1, -2, 2), hips=(0, -24, 0), torso=(4, -34, 4), l=(40, -20, 0), rl=(-18, 0, 4), ll=(16, 0, -4), **arm(80, -84), **wings(12, 6)),
        K(0.5, at=(-1, -4, -5), hips=(-6, 20, 0), torso=(-12, 24, -4), l=(-24, 0, -30), rl=(26, 0, 4), ll=(-24, 0, -4), **arm(86, 6), **wings(30, -4)),
        K(0.6, at=(-1, -4, -5), hips=(-6, 28, 0), torso=(-12, 42, -4), l=(-34, 0, -36), rl=(28, 0, 4), ll=(-26, 0, -4), **arm(84, 58), **wings(34, -6)),
        K(0.72, at=(-1, -3, -2), hips=(-2, 28, 0), torso=(-6, 44, -4), l=(-20, 0, -30), rl=(12, 0, 4), ll=(-6, 0, -4), **arm(80, 72), **wings(16, 2)),
        K(0.92, at=(1, -4, -5), hips=(-6, -16, 0), torso=(-12, -16, 4), l=(30, 0, -34), rl=(-24, 0, 4), ll=(26, 0, -4), **arm(88, -14), **wings(30, -4)),
        K(1.02, at=(1, -4, -5), hips=(-6, -26, 0), torso=(-10, -34, 4), l=(40, 0, -36), rl=(-26, 0, 4), ll=(28, 0, -4), **arm(92, -66), **wings(34, -6)),
        K(1.22, at=(1, -7, 0), hips=(-8, -30, 0), torso=(-22, -30, 6), l=(50, 0, -20), rl=(-20, 0, 6), ll=(28, 0, -6), **arm(-20, -20, 20), **wings(8, -8)),
        K(1.45, at=(0, 2, -5), hips=(6, 10, 0), torso=(12, 16, 0), l=(-30, 0, -30), rl=(18, 0, 4), ll=(-18, 0, -4), **arm(108, 0), **wings(26, 14)),
        K(1.56, at=(0, 4, -5), hips=(8, 20, 0), torso=(18, 24, 0), l=(-40, 0, -34), rl=(20, 0, 4), ll=(-22, 0, -4), **arm(158, 6), **wings(34, 20)),
        K(1.8, at=(0, 0, -2), hips=(0, 200, 0), torso=(-4, 20, 0), l=(20, 0, -50), rl=(14, 0, 8), ll=(-14, 0, -8), **arm(92, -80), **wings(40, 8)),
        K(1.98, at=(0, -4, -5), hips=(-4, 366, 0), torso=(-8, 14, 0), l=(-10, 0, -50), rl=(26, 0, 6), ll=(-24, 0, -6), **arm(88, -10), **wings(44, 0)),
        K(2.1, at=(0, -4, -5), hips=(-4, 384, 0), torso=(-8, 34, 0), l=(-20, 0, -46), rl=(26, 0, 6), ll=(-24, 0, -6), **arm(86, 46), **wings(40, -4)),
        K(2.42, at=(0, 6, 4), hips=(8, 360, 0), torso=(20, -6, 0), head=(-12, 0, 0), l=(150, 0, 10), rl=(-18, 0, 4), ll=(14, 0, -4), **arm(190, 0), **wings(8, 26)),
        K(2.68, at=(0, -7, -7), hips=(-12, 360, 0), torso=(-34, 0, 0), head=(24, 0, 0), l=(48, 0, 12), rl=(34, 0, 4), ll=(-26, 0, -4), **arm(54, 0, -6), **wings(42, -10)),
        K(2.8, at=(0, -8, -7), hips=(-14, 360, 0), torso=(-38, 0, 0), head=(28, 0, 0), l=(42, 0, 12), rl=(36, 0, 4), ll=(-28, 0, -4), **arm(46, 0, -6), **wings(46, -12)),
        K(3.3, hips=(0, 360, 0)),
    ], [(0.25, "flash1"), (0.5, "hit1"), (0.68, "flash2"), (0.92, "hit2"), (1.16, "flash3"), (1.45, "hit3"), (1.66, "flash4"), (1.98, "hit4"), (2.25, "flash5"),
        (2.68, "hit5"), (3.1, "next")])
    # a sidestep: gone before the blow arrives, the wings still following
    for short, s in (("slip_right", 1), ("slip_left", -1)):
        animate(doc, rig, short, 0.7, [
            K(0.14, at=(4 * s, -4, 0), hips=(0, -10 * s, -16 * s), torso=(-10, 14 * s, -14 * s), l=(20, 0, -30), rl=(4, 0, 24 * s), ll=(-6, 0, 20 * s),
              **arm(30, 0, 34), **wings(26, 8)),
            K(0.34, at=(3 * s, -3, 0), hips=(0, -6 * s, -10 * s), torso=(-12, 8 * s, -8 * s), l=(24, 0, -24), rl=(10, 0, 8 * s), ll=(-10, 0, 6 * s),
              **arm(40, 0, 26), **wings(32, 0)),
        ], [(0.3, "land")])


def emperor(doc):
    """Hand over hand on the ice, three times: the arm's own slam, quicker, each hand lifting as the other falls."""
    rig = Rig("emperor", "upper", {}, {"r": ("right_arm", "arm"), "l": ("left_arm", "arm"), "head": ("head", "head")}, None, "head")
    slam = attack_anims.find(doc, "slam_right")
    ids = attack_anims.bone_uuids(doc)

    def arm_keys(bone, short):
        a = attack_anims.find(doc, short)["animators"].get(ids[bone])
        out = {}
        for k in a["keyframes"]:
            out.setdefault(k["channel"], []).append((k["time"], [float(k["data_points"][0][c]) for c in "xyz"], "catmullrom"))
        return {c: sorted(v, key=lambda k: k[0]) for c, v in out.items()}

    assert slam
    length = 5.0
    # how far through its slam (seconds of the old animation, which lands at 1.2 and lifts at 3.6) each arm is
    right = Curve([(0.0, [0.0]), (0.7, [0.9]), (0.95, [1.2]), (1.35, [1.3]), (1.75, [1.05]), (2.35, [0.85]), (2.75, [1.2]), (3.6, [1.6]), (4.9, [4.3])])
    left = Curve([(0.0, [0.0]), (0.55, [0.0]), (1.45, [0.9]), (1.85, [1.2]), (2.5, [1.35]), (3.2, [3.2]), (4.3, [4.3])])
    count = int(round(length / TICK))
    times = [round(i * TICK, 4) for i in range(count + 1)]
    a = attack_anims.blank(doc, "hammer", length)
    a["hellcraft_flow"] = True
    for bone, short, curve in (("right_arm", "slam_right", right), ("left_arm", "slam_left", left)):
        frames = []
        for channel, keys in arm_keys(bone, short).items():
            values = [render.sample(keys, float(curve.at(t)[0])) for t in times]
            for t, v in fewest(times, values, 0.8):
                frames.append(attack_anims.key("emperor", "hammer", bone, channel, t, [round(float(c), 2) for c in v]))
        a["animators"][ids[bone]] = {"name": bone, "type": "bone", "keyframes": frames}
    a["animators"]["effects"] = attack_anims.events_animator("emperor", "hammer", [(0.95, "slam1"), (1.85, "slam2"), (2.75, "slam3"), (3.9, "lift")])
    attack_anims.put(doc, a)


BOSSES = {f.__name__: f for f in (minotaur, vulcan, cyclops, plutus, phlegyas, cerberus, minos, farinata, seraph, fallen_seraph, emperor)}


def main(models):
    for model in models or BOSSES:
        doc = attack_anims.load(model)
        BOSSES[model](doc)
        attack_anims.save(model, doc)
        made = [a["name"].split(".")[-1] for a in doc["animations"] if a.get("hellcraft_flow")]
        print(f"{model}: {', '.join(made)}")


if __name__ == "__main__":
    main(sys.argv[1:])
