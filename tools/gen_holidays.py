#!/usr/bin/env python3
"""Where each of Hell's monsters wears its holiday accessory (client holiday/HolidayLayer): for every model in
versions/26.4/art, the bones down to its head and the spot on top of its skull, worked out from the .bbmodel, written
to client/render/gen/HolidayFits.java.

An accessory (tools/art/holiday.py) is built for a head 16 model pixels wide with its crown's top at y = 24. A wearer's
fit moves it to the top of the wearer's skull (the largest plain cube of its head bone, raised by any hair or scalp on
top of it) and scales it by the skull's width over 16; the jack-o'-lantern is fitted to the skull's width, height and
depth. OVERRIDES nudges a fit by hand where the guess misses (a crown, horns, a hood).

Run from the repo root, after tools/art/holiday.py and tools/gen_bosses.py:
    python3 tools/gen_holidays.py              # writes HolidayFits.java
    python3 tools/gen_holidays.py --preview    # also draws every wearer in every accessory (build/art-preview/holiday_*.png)
    python3 tools/gen_holidays.py --preview glutton,minos --views front,side
"""
import argparse
import base64
import copy
import io
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "art"))
import holiday  # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "versions", "26.3")
ART = os.path.join(ROOT, "art")
OUT = os.path.join(ROOT, "src", "client", "java", "net", "thesmallthings", "hellcraft", "client", "render", "gen", "HolidayFits.java")
PREVIEW = os.path.join(ROOT, "build", "art-preview")

# model -> its heads (the bones accessories sit on). Not here: the coin and the ferry (no head), the mimic (a chest: a
# hat would give it away), the player's rig, and the accessories themselves.
WEARERS = {
    "glutton": ["head"], "wrathful": ["head"], "heretic": ["head"], "centaur": ["head"], "angel": ["head"], "harpy": ["head"],
    "thief": ["head"], "malebranche": ["head"], "malacoda": ["head"], "hoarder": ["head"], "shade": ["head"], "damned": ["head"],
    "lovers": ["soul_a_head", "soul_b_head"],
    "minos": ["head"], "cerberus": ["head_left", "head_mid", "head_right"], "plutus": ["head"], "phlegyas": ["head"],
    "fury": ["head"], "medusa": ["head"], "farinata": ["head"], "minotaur": ["head"], "geryon": ["head"], "antaeus": ["head"],
    "cyclops": ["head"], "vulcan": ["head"], "seraph": ["head"], "fallen_seraph": ["head"], "emperor": ["head"],
}
# the guardians, Lucifer's bodies and the mini-bosses: they dress up only while holidayBosses is on
BOSSES = {"minos", "cerberus", "plutus", "phlegyas", "fury", "medusa", "farinata", "minotaur", "geryon", "antaeus", "cyclops",
          "vulcan", "seraph", "fallen_seraph", "emperor"}
# cubes that rise above the skull but shouldn't lift a hat (it sits on the head, in their place or between them)
NOT_ON_TOP = ("crown", "horn", "halo", "ear", "snake", "spike", "fin", "plume", "antler", "eye", "brow", "flame")
# model:head -> changes to its fit: "up"/"forward"/"right" in model pixels (Blockbench's axes: up +Y, forward -Z,
# right -X... the model's own right), "scale" times the guess
OVERRIDES = {
    # her snakes stand up round her head: the hat sits higher and bigger, among their heads
    "medusa:head": {"up": 6, "scale": 1.4},
}


def find(node, name, path=()):
    if isinstance(node, str):
        return None
    here = path + (node["name"],)
    if node["name"] == name:
        return node, here
    for c in node.get("children", []):
        r = find(c, name, here)
        if r:
            return r
    return None


def plain(e):
    return not any(abs(r) > 1e-9 for r in e.get("rotation", [0, 0, 0]))


def size(e):
    return [e["to"][i] - e["from"][i] for i in range(3)]


def fit(doc, head_name, model):
    elements = {e["uuid"]: e for e in doc["elements"]}
    for g in doc["outliner"]:
        r = find(g, head_name)
        if r:
            group, path = r
            break
    else:
        raise SystemExit(f"{model}: no bone {head_name}")
    cubes = [elements[c] for c in group["children"] if isinstance(c, str) and plain(elements[c])]
    if not cubes:
        raise SystemExit(f"{model}:{head_name}: no plain cubes in the head bone")
    skull = max(cubes, key=lambda e: (size(e)[0] * size(e)[1] * size(e)[2], e["name"]))
    cx = (skull["from"][0] + skull["to"][0]) / 2
    cz = (skull["from"][2] + skull["to"][2]) / 2
    top = skull["to"][1]
    for e in cubes:
        if any(w in e["name"].lower() for w in NOT_ON_TOP):
            continue
        if e["from"][0] <= cx <= e["to"][0] and e["from"][2] <= cz <= e["to"][2] and e["to"][1] <= top + 4:
            top = max(top, e["to"][1])
    w, h, d = size(skull)
    height = top - skull["from"][1]
    o = OVERRIDES.get(f"{model}:{head_name}", {})
    cx -= o.get("right", 0)
    cz -= o.get("forward", 0)
    top += o.get("up", 0)
    k = o.get("scale", 1.0)
    pivot = group["origin"]
    return {
        "path": list(path), "bb": (cx, top, cz), "scale": w / 16 * k,
        "fitted": (w / 16 * k, height / 16 * k, d / 16 * k),
        # in the head bone's own space as the game has it (pixels, Y down, +X the model's left; tools/gen_bosses.py)
        "java": (pivot[0] - cx, pivot[1] - top, cz - pivot[2]),
    }


def fits():
    out = {}
    for model, heads in WEARERS.items():
        with open(os.path.join(ART, model + ".bbmodel")) as fh:
            doc = json.load(fh)
        out[model] = [fit(doc, h, model) for h in heads]
    return out


def f(v):
    s = f"{float(v):.4f}".rstrip("0").rstrip(".")
    return (s if s not in ("-0", "") else "0") + "F"


def java(all_fits):
    lines = []
    for model, fl in all_fits.items():
        parts = []
        for x in fl:
            path = ", ".join(f'"{p}"' for p in x["path"])
            jx, jy, jz = x["java"]
            sx, sy, sz = x["fitted"]
            parts.append(f"new Fit(new String[]{{{path}}}, {f(jx / 16)}, {f(jy / 16)}, {f(jz / 16)}, {f(x['scale'])}, {f(sx)}, {f(sy)}, {f(sz)})")
        boss = "true" if model in BOSSES else "false"
        lines.append(f"\t\tWEARERS.put(\"{model}\", new Wearer({boss}, " + ", ".join(parts) + "));")
    accessories = ", ".join(f'"{a}"' for a in holiday.ACCESSORIES)
    body = "\n".join(lines)
    return f"""package net.thesmallthings.hellcraft.client.render.gen;

// Generated by tools/gen_holidays.py from the models in art/: edit the script (or tools/art/holiday.py), not this file.

import java.util.HashMap;
import java.util.Map;

/** Where each model wears its holiday accessory (client holiday/HolidayLayer): its head bones and the top of each skull. */
public final class HolidayFits {{
	private HolidayFits() {{
	}}

	/**
	 * One head: the bones from the model's root down to it, the top of its skull in the head bone's own space (blocks), the
	 * accessory's scale (the skull's width over 16 model pixels) and the jack-o'-lantern's (width, height and depth over 16).
	 */
	public record Fit(String[] path, float x, float y, float z, float scale, float fitX, float fitY, float fitZ) {{
	}}

	/** A model's heads, and whether it is a boss (dressed up only while the server's holidayBosses is on). */
	public record Wearer(boolean boss, Fit... heads) {{
	}}

	/** The accessories' bones in HolidayMesh, by name (tools/art/holiday.py). */
	public static final String[] ACCESSORIES = {{{accessories}}};

	public static final Map<String, Wearer> WEARERS = new HashMap<>();

	static {{
{body}
	}}
}}
"""


# ------------------------------------------------------------------------------------------------- previews

def texture_array(doc, index):
    for i, t in enumerate(doc.get("textures", [])):
        if i == index:
            from PIL import Image
            return np.asarray(Image.open(io.BytesIO(base64.b64decode(t["source"].split(",", 1)[1]))).convert("RGBA"))
    return None


def dressed(doc, hat_doc, accessory, model_fits):
    """A copy of a wearer's model with an accessory's cubes added under each head, on one stacked texture."""
    from PIL import Image
    doc = copy.deepcopy(doc)
    base = texture_array(doc, 0)
    hat = texture_array(hat_doc, 0)
    h1 = base.shape[0]
    width = max(base.shape[1], hat.shape[1])
    tex = np.zeros((h1 + hat.shape[0], width, 4), dtype=np.uint8)
    tex[:h1, :base.shape[1]] = base
    tex[h1:, :hat.shape[1]] = hat
    glow = np.zeros_like(tex)
    g0 = texture_array(doc, 1) if len(doc.get("textures", [])) > 1 else None
    g1 = texture_array(hat_doc, 1) if len(hat_doc.get("textures", [])) > 1 else None
    if g0 is not None:
        glow[:h1, :g0.shape[1]] = g0
    if g1 is not None:
        glow[h1:, :g1.shape[1]] = g1
    hat_elements = {e["uuid"]: e for e in hat_doc["elements"]}
    bone = next(g for g in hat_doc["outliner"] if g["name"] == accessory)

    for n, x in enumerate(model_fits):
        ax, ay, az = x["bb"]
        s = np.array(x["fitted"]) if accessory == "pumpkin" else np.array([x["scale"]] * 3)
        anchor = np.array([ax, ay, az])

        def place(p):
            return list(anchor + s * (np.array(p, dtype=float) - np.array([0, holiday.TOP, 0])))

        def copy_group(g):
            out = {"name": f"hat{n}_{g['name']}", "origin": place(g["origin"]), "children": []}
            if "rotation" in g:
                out["rotation"] = list(g["rotation"])
            for c in g["children"]:
                if isinstance(c, dict):
                    out["children"].append(copy_group(c))
                    continue
                e = copy.deepcopy(hat_elements[c])
                e["uuid"] = f"hat-{n}-{e['uuid']}"
                e["from"], e["to"] = place(e["from"]), place(e["to"])
                e["origin"] = place(e.get("origin", g["origin"]))
                e["inflate"] = float(e.get("inflate", 0) or 0) * float(s[0])
                for face in e["faces"].values():
                    u0, v0, u1, v1 = face["uv"]
                    face["uv"] = [u0, v0 + h1, u1, v1 + h1]
                doc["elements"].append(e)
                out["children"].append(e["uuid"])
            return out

        group, _ = next(r for r in (find(g, x["path"][-1]) for g in doc["outliner"]) if r)
        group["children"].append(copy_group(bone))

    def encode(a):
        buf = io.BytesIO()
        Image.fromarray(a).save(buf, "PNG")
        return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()
    doc["textures"] = [{"id": "0", "name": "t", "source": encode(tex)}, {"id": "1", "name": "g", "source": encode(glow)}]
    return doc


def preview(all_fits, models, views, size):
    from PIL import Image, ImageDraw
    import render
    with open(os.path.join(ART, "holiday.bbmodel")) as fh:
        hat_doc = json.load(fh)
    angles = [render.VIEWS[v] for v in views]
    # parts the game hides at rest (the Cyclops's boulder, Medusa's open eyes)
    render.HIDDEN.update({"boulder", "eyes"})
    os.makedirs(PREVIEW, exist_ok=True)
    written = []
    for model in models:
        with open(os.path.join(ART, model + ".bbmodel")) as fh:
            doc = json.load(fh)
        cols = len(holiday.ACCESSORIES)
        sheet = Image.new("RGB", (cols * size, len(angles) * size))
        draw = ImageDraw.Draw(sheet)
        for c, acc in enumerate(holiday.ACCESSORIES):
            d = dressed(doc, hat_doc, acc, all_fits[model])
            tex = render.load_texture(d, 0)
            glow = render.load_texture(d, 1)
            for r, (yaw, pitch) in enumerate(angles):
                # framed on the head, so the accessory reads
                img, _ = render.render(d, tex, glow, {}, yaw, pitch, size, head_bounds(d, all_fits[model], yaw, pitch))
                sheet.paste(Image.fromarray(img), (c * size, r * size))
                draw.text((c * size + 3, r * size + 2), f"{model} {acc}", fill=(240, 220, 120))
        out = os.path.join(PREVIEW, f"holiday_{model}.png")
        sheet.save(out)
        written.append(out)
    return written


def head_bounds(doc, model_fits, yaw, pitch):
    import render
    cam = render.rot_matrix((pitch, 0, 0)) @ render.rot_matrix((0, -yaw, 0))
    view = np.diag([-1.0, 1.0, 1.0]) @ cam
    pts = []
    for x in model_fits:
        a = np.array(x["bb"])
        r = 16 * x["scale"] * 1.25
        for dx in (-r, r):
            for dy in (-r * 1.1, r * 1.3):
                for dz in (-r, r):
                    pts.append(view @ (a + np.array([dx, dy, dz])))
    pts = np.array(pts)
    return pts.min(axis=0), pts.max(axis=0)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--preview", nargs="?", const="all", help="draw these wearers (comma-separated, or all)")
    ap.add_argument("--views", default="three,front", help="comma-separated views (tools/art/render.py)")
    ap.add_argument("--size", type=int, default=200)
    args = ap.parse_args()
    all_fits = fits()
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w") as fh:
        fh.write(java(all_fits))
    print(f"Wrote {os.path.relpath(OUT)}: {sum(len(v) for v in all_fits.values())} heads on {len(all_fits)} models")
    if args.preview:
        models = list(WEARERS) if args.preview == "all" else args.preview.split(",")
        for p in preview(all_fits, models, args.views.split(","), args.size):
            print(p)


if __name__ == "__main__":
    main()
