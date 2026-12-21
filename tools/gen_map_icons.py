#!/usr/bin/env python3
"""The damned's icon on the maps: textures/gui/damned_head.png for Hellcraft's own minimap (client hud/Minimap), whose
MobHeads would draw the damned's hidden props (the hypocrites' gilded hood) with the head, and the same picture for Xaero's
Minimap, for players who use it instead.

Xaero's draws a creature's icon from its model, which can't be relied on for ours: a definition in
assets/xaerominimap/entity/icon/definition/hellcraft/<name>.json names a picture instead (assets/xaerominimap/entity/icon/sprite/).
The picture is the head seen from the front, put together from the generated mesh and texture, so run this after
gen_bosses.py. Nothing reads these files without Xaero's Minimap. Deterministic.
"""
import json
import os
import re

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "versions", "26.4", "src")
MESH = os.path.join(ROOT, "client", "java", "net", "thesmallthings", "hellcraft", "client", "render", "gen")
ASSETS = os.path.join(ROOT, "main", "resources", "assets")
ICONS = os.path.join(ASSETS, "xaerominimap", "entity", "icon")
# Xaero's recommended canvas; a head of 8 game pixels is 16 on it, which is our models' double detail one to one
CANVAS = 64

CUBE = re.compile(r"texOffs\((\d+), (\d+)\)\.mirror\((false)?\)\.addBox\(([^)]*)\)")


def head(mesh, texture):
    """The head bone's cubes from the front, far ones first."""
    with open(os.path.join(MESH, mesh + ".java")) as f:
        line = next(row for row in f if 'addOrReplaceChild("head"' in row)
    cubes = []
    for u, v, plain, box in CUBE.findall(line):
        x, y, z, w, h, d = (float(n.strip().rstrip("F")) for n in box.split(","))
        if y + h > 0:
            continue  # the neck, below the head's joint
        cubes.append((z, x, y, int(u), int(v), int(w), int(h), int(d), not plain))
    art = Image.open(texture).convert("RGBA")
    left = min(c[1] for c in cubes)
    right = max(c[1] + c[5] for c in cubes)
    top = min(c[2] for c in cubes)
    bottom = max(c[2] + c[6] for c in cubes)
    out = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
    ox = CANVAS / 2 - (left + right) / 2
    oy = CANVAS / 2 - (top + bottom) / 2
    for z, x, y, u, v, w, h, d, mirrored in sorted(cubes, key=lambda c: -c[0]):
        face = art.crop((u + d, v + d, u + d + w, v + d + h))
        if mirrored:
            face = face.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        out.alpha_composite(face, (round(x + ox), round(y + oy)))
    return out


def main():
    for name, mesh in (("damned", "DamnedMesh"),):
        sprite = os.path.join(ICONS, "sprite", "hellcraft", name + ".png")
        os.makedirs(os.path.dirname(sprite), exist_ok=True)
        icon = head(mesh, os.path.join(ASSETS, "hellcraft", "textures", "entity", name + ".png"))
        icon.save(sprite)
        icon.crop(icon.getbbox()).save(os.path.join(ASSETS, "hellcraft", "textures", "gui", name + "_head.png"))
        definition = os.path.join(ICONS, "definition", "hellcraft", name + ".json")
        os.makedirs(os.path.dirname(definition), exist_ok=True)
        with open(definition, "w") as f:
            json.dump({"variants": {"default": "outlined_sprite:hellcraft/%s.png" % name}}, f, indent=2)
            f.write("\n")


if __name__ == "__main__":
    main()
