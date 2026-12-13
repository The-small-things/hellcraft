#!/usr/bin/env python3
"""Close-ups of a boss's face through an animation (offline, like render.py), to check what face_rig.py does: only the
head is drawn (everything that isn't the head, under it or above it is left out), framed on the rest pose's head.

    python3 tools/art/face_preview.py vulcan --anim phase --times 0,0.8,1.5 [--head head] [--views front,three]

Writes versions/26.4/build/art-preview/face_<model>_<anim>.png.
"""
import argparse
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("model")
    ap.add_argument("--anim", default="idle")
    ap.add_argument("--times", default="0")
    ap.add_argument("--head", default="head")
    ap.add_argument("--views", default="front,three")
    ap.add_argument("--size", type=int, default=320)
    args = ap.parse_args()
    with open(os.path.join(render.ART, args.model + ".bbmodel")) as f:
        doc = json.load(f)
    keep = set()

    def walk(children, chain):
        for c in children:
            if isinstance(c, dict):
                if c["name"] == args.head:
                    keep.update(chain + [c["name"]])
                    stack = [c]
                    while stack:
                        g = stack.pop()
                        for k in g.get("children", []):
                            if isinstance(k, dict):
                                keep.add(k["name"])
                                stack.append(k)
                walk(c.get("children", []), chain + [c["name"]])

    walk(doc["outliner"], [])

    def strip(children):
        # the head's ancestors keep their bones (the head hangs from them) but not their own cubes
        for c in children:
            if isinstance(c, dict) and c["name"] in keep and c["name"] != args.head:
                c["children"] = [k for k in c["children"] if isinstance(k, dict)]
                strip(c["children"])

    strip(doc["outliner"])
    doc["outliner"] = [c for c in doc["outliner"] if isinstance(c, dict)]
    everything = set()

    def names(children):
        for c in children:
            if isinstance(c, dict):
                everything.add(c["name"])
                names(c.get("children", []))

    names(doc["outliner"])
    # leave out every group off the head's line; its ancestors' own cubes stay out too by hiding their other children
    render.HIDDEN.update(everything - keep)
    tex, glow = render.load_texture(doc, 0), render.load_texture(doc, 1)
    times = [float(t) for t in args.times.split(",")]
    views = [render.VIEWS[v] for v in args.views.split(",")]
    sheet = Image.new("RGB", (args.size * len(times), args.size * len(views)))
    draw = ImageDraw.Draw(sheet)
    for r, (yaw, pitch) in enumerate(views):
        for c, t in enumerate(times):
            poses = render.pose_of(doc, args.anim, t)
            img, _ = render.render(doc, tex, glow, poses, yaw, pitch, args.size, head_bounds(doc, tex, glow, yaw, pitch, args.size))
            sheet.paste(Image.fromarray(img), (c * args.size, r * args.size))
            draw.text((c * args.size + 4, r * args.size + 3), f"{args.anim} {t:.2f}s", fill=(240, 220, 120))
    out = os.path.join(render.OUT, f"face_{args.model}_{args.anim}.png")
    os.makedirs(render.OUT, exist_ok=True)
    sheet.save(out)
    print(out)


def head_bounds(doc, tex, glow, yaw, pitch, size):
    """The rest pose's bounds of what is drawn, a little wider (so the face keeps still while it moves)."""
    faces = render.collect(doc, {})
    cam = render.rot_matrix((pitch, 0, 0)) @ render.rot_matrix((0, -yaw, 0))
    view = np.diag([-1.0, 1.0, 1.0]) @ cam
    pts = np.array([view @ corner for p, pu, pv, n, uv in faces for corner in (p, p + pu, p + pv, p + pu + pv)])
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    pad = (hi - lo) * 0.15
    return lo - pad, hi + pad


if __name__ == "__main__":
    main()
