#!/usr/bin/env python3
"""The holiday accessories Hell's monsters wear on their days (client holiday/HolidayLayer): one bone per accessory in
versions/26.4/art/holiday.bbmodel, which tools/gen_bosses.py turns into HolidayMesh and textures/entity/holiday.png
(+ holiday_glow.png: the jack-o'-lantern's carved face).

Each accessory is built for a head 16 model pixels wide (the remade monsters' scale: two model pixels to a texel of
their own, so a hat here matches them at 1 texel a pixel), its crown's top at y = 24, centred on x = 0, z = 0, the
face toward -Z. Each bone's pivot is that point, so the game places a bone by moving it to a wearer's crown
(tools/gen_holidays.py works out where that is for every model) and scaling it to the wearer's head.

Run from the repo root:  python3 tools/art/holiday.py && python3 tools/gen_bosses.py && python3 tools/gen_holidays.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bbmodel import Model, material, mix, shade, hexc  # noqa: E402

TOP = 24.0
ACCESSORIES = ("santa_hat", "antlers", "party_hat", "heart_band", "top_hat", "propeller_cap", "bunny_ears", "witch_hat",
               "pumpkin")


def clear(face):
    for fy in range(face.h):
        for fx in range(face.w):
            face.px(fx, fy, (0, 0, 0), 0)


def stripes(colour, every=4, width=2, slant=1):
    """Diagonal stripes round a cone's tiers (a party hat's)."""
    c = hexc(colour)

    def detail(faces):
        for name, face in faces.items():
            if name in ("top", "bottom"):
                continue
            for fy in range(face.h):
                for fx in range(face.w):
                    if (fx + slant * fy) % every < width:
                        face.px(fx, fy, shade(c, 1.0 - 0.12 * fy / max(1, face.h)))
    return detail


HEART = [".##.##.",
         "#######",
         "#######",
         ".#####.",
         "..###..",
         "...#..."]


def heart(light, dark):
    """A heart cut out of a thin plate: the front and back painted, every other pixel see-through."""
    lc, dc = hexc(light), hexc(dark)

    def detail(faces):
        for name, face in faces.items():
            clear(face)
            if name not in ("front", "back"):
                continue
            for fy, row in enumerate(HEART):
                for fx, ch in enumerate(row):
                    if ch == "#":
                        edge = fy == 0 or fx in (0, 6) or row[max(0, fx - 1)] == "." or (fy + 1 < len(HEART) and HEART[fy + 1][fx] == ".")
                        c = dc if edge else lc
                        if (fx, fy) in ((1, 1), (2, 1)):
                            c = mix(lc, (255, 255, 255), 0.55)
                        face.px(fx, fy, c)
    return detail


FACE = ["................",
        "................",
        "................",
        "..###......###..",
        "..####....####..",
        "...###....###...",
        "................",
        ".......##.......",
        "................",
        "..############..",
        "..#.##.##.##.#..",
        "...##########...",
        "....###..###....",
        "................",
        "................",
        "................"]


def jack_face(faces):
    """The jack-o'-lantern's carved face, lit from inside (the glow layer), on a pumpkin's ribs."""
    f = faces["front"]
    rows = len(FACE)
    for fy in range(f.h):
        for fx in range(f.w):
            ry = int(fy * rows / f.h)
            rx = int(fx * 16 / f.w)
            if FACE[ry][rx] == "#":
                inner = ry in (4, 10, 11) and 3 <= rx <= 12
                f.glow(fx, fy, hexc("ffe36b") if inner else hexc("ffb12e"))
    for name, face in faces.items():
        if name in ("top", "bottom"):
            continue
        for fy in range(face.h):
            for fx in range(face.w):
                if fx % 6 == 0 and not (name == "front" and face.canvas.get(face.x + fx, face.y + fy)[0] > 240):
                    c = face.canvas.get(face.x + fx, face.y + fy)
                    face.px(fx, fy, shade(tuple(c[:3]), 0.78))


def quarters(faces):
    """A propeller beanie's four coloured panels."""
    colours = [hexc("d8342c"), hexc("f3c623"), hexc("2f6fd6"), hexc("3aa64a")]
    for name, face in faces.items():
        for fy in range(face.h):
            for fx in range(face.w):
                if name == "top":
                    q = (0 if fx < face.w // 2 else 1) + (0 if fy < face.h // 2 else 2)
                elif name in ("front", "back"):
                    q = 0 if fx < face.w // 2 else 1
                else:
                    q = 2 if fx < face.w // 2 else 3
                face.px(fx, fy, shade(colours[q], {"top": 1.1, "bottom": 0.7}.get(name, 1.0 - 0.1 * fy / max(1, face.h))))


def inner_ear(faces):
    """A bunny ear's pink inside, on its front."""
    f = faces["front"]
    for fy in range(1, f.h - 1):
        for fx in range(1, f.w - 1):
            f.px(fx, fy, shade(hexc("f2a3b6"), 1.0 - 0.15 * fy / f.h))


def build():
    m = Model("holiday", texture_width=128)
    red = material("santa_red", "flat", base="c8202a")
    fur = material("santa_fur", "hair", light="ffffff", dark="d9dbe0")
    antler = material("antler", "horn", root="8a6a44", tip="c9ad80")
    band = material("band", "flat", base="5a3a22")
    nose = material("nose", "flat", base="e8262e")
    cone_blue = material("party_blue", "flat", base="3b6fe0")
    gold = material("gold", "metal", base="e3b33c", high="fff1a8", low="9a6a18")
    pink = material("heart_band", "flat", base="e04a7a")
    heart_mat = material("heart", "flat", base="e8233f", edges=False)
    stick = material("spring", "metal", base="c8c8d0", high="ffffff", low="77777f")
    green = material("leprechaun", "flat", base="1f8a3a")
    black = material("hat_band", "flat", base="1c1c1c")
    beanie = material("beanie", "flat", base="d8342c")
    visor = material("visor", "flat", base="2f6fd6")
    blade = material("blade", "flat", base="e8402e")
    bunny = material("bunny", "hair", light="ffffff", dark="d8d2d6")
    witch = material("witch", "flat", base="3d3150")
    witch_band = material("witch_band", "flat", base="7b3fb0")
    pumpkin = material("pumpkin", "flat", base="e2741c")
    stem = material("stem", "flat", base="4f6b22")

    # Christmas: a Santa hat, its tip flopped over to the back
    b = m.bone("santa_hat", (0, TOP, 0))
    b.cube("santa_trim", (-9, TOP - 1, -9), (18, 4, 18), fur)
    b.cube("santa_cone_0", (-7, TOP + 3, -7), (14, 4, 14), red)
    b.cube("santa_cone_1", (-5.5, TOP + 7, -5), (11, 3, 11), red)
    # the top half flops over toward the back
    flop = b.bone("santa_flop", (0, TOP + 9, 2), rotation=(115, 0, 0))
    flop.cube("santa_cone_2", (-4, TOP + 9, -2), (8, 4, 8), red)
    flop.cube("santa_cone_3", (-3, TOP + 13, -0.5), (6, 3, 5), red)
    flop.cube("santa_cone_4", (-2, TOP + 16, 0), (4, 3, 4), red)
    flop.cube("santa_pompom", (-2.5, TOP + 18, -0.5), (5, 5, 5), fur)

    # Christmas: a reindeer's antlers on a headband, and a red nose... no: the nose would sit on every kind of face. Antlers only.
    b = m.bone("antlers", (0, TOP, 0))
    b.cube("antler_band", (-8.5, TOP - 1, -1), (17, 2, 3), band)
    for side, s in (("l", 1), ("r", -1)):
        x = 4 if s > 0 else -6
        b.cube(f"antler_{side}_beam", (x, TOP, -0.5), (2, 9, 2), antler, rotation=(0, 0, -18 * s), origin=(x + 1, TOP, 0))
        b.cube(f"antler_{side}_tine_a", (x + (2 if s > 0 else -3), TOP + 4, -0.5), (3, 1, 2), antler, rotation=(0, 0, 20 * s),
               origin=(x + 1, TOP + 4, 0))
        b.cube(f"antler_{side}_tine_b", (x + 3 * s, TOP + 7, -0.5), (2, 5, 2), antler, rotation=(0, 0, -40 * s), origin=(x + 1 + 3 * s, TOP + 7, 0))
        b.cube(f"antler_{side}_tine_c", (x - 1 * s, TOP + 8, -0.5), (2, 4, 2), antler, rotation=(0, 0, 10 * s), origin=(x + 1 - 1 * s, TOP + 8, 0))

    # New Year: a striped party hat, tipped a little, with a gold tassel
    b = m.bone("party_hat", (0, TOP, 0))
    tilt = dict(rotation=(0, 0, -12), origin=(0, TOP, 0))
    b.cube("party_0", (-5, TOP, -5), (10, 4, 10), cone_blue, detail=stripes("f7d23a"), **tilt)
    b.cube("party_1", (-4, TOP + 4, -4), (8, 4, 8), cone_blue, detail=stripes("f7d23a"), **tilt)
    b.cube("party_2", (-3, TOP + 8, -3), (6, 4, 6), cone_blue, detail=stripes("f7d23a"), **tilt)
    b.cube("party_3", (-2, TOP + 12, -2), (4, 3, 4), cone_blue, detail=stripes("f7d23a"), **tilt)
    b.cube("party_4", (-1, TOP + 15, -1), (2, 2, 2), cone_blue, **tilt)
    b.cube("party_tassel", (-2, TOP + 17, -2), (4, 3, 4), gold, **tilt)

    # Valentine's Day: a pink headband with two hearts bobbing on springs
    b = m.bone("heart_band", (0, TOP, 0))
    b.cube("heart_band_top", (-8.5, TOP - 1, -1), (17, 2, 3), pink)
    b.cube("heart_band_l", (7.5, TOP - 6, -1), (2, 6, 3), pink)
    b.cube("heart_band_r", (-9.5, TOP - 6, -1), (2, 6, 3), pink)
    for side, x in (("l", 3.5), ("r", -4.5)):
        b.cube(f"heart_spring_{side}", (x, TOP + 1, 0), (1, 6, 1), stick, rotation=(0, 0, -14 if x > 0 else 14), origin=(x + 0.5, TOP + 1, 0.5))
        hx = x + (1.0 if x > 0 else -1.0) - 3
        b.cube(f"heart_{side}", (hx, TOP + 6, 0), (7, 6, 1), heart_mat, detail=heart("ff5a7a", "a8102a"))

    # St Patrick's Day: a green top hat with a buckle
    b = m.bone("top_hat", (0, TOP, 0))
    b.cube("top_brim", (-8, TOP, -8), (16, 1, 16), green)
    b.cube("top_crown", (-5, TOP + 1, -5), (10, 10, 10), green)
    b.cube("top_band", (-5, TOP + 1, -5), (10, 2, 10), black, inflate=0.25)
    b.cube("top_buckle", (-2, TOP + 0.5, -5.8), (4, 3, 1), gold)

    # April Fools' Day: a propeller beanie (the propeller turns)
    b = m.bone("propeller_cap", (0, TOP, 0))
    b.cube("beanie", (-7, TOP - 1, -7), (14, 4, 14), beanie, detail=quarters)
    b.cube("beanie_visor", (-5, TOP - 1, -11), (10, 1, 4), visor)
    b.cube("propeller_stem", (-0.5, TOP + 3, -0.5), (1, 2, 1), gold)
    p = b.bone("propeller", (0, TOP + 5, 0))
    p.cube("propeller_hub", (-1, TOP + 5, -1), (2, 1, 2), gold)
    p.cube("propeller_blade_a", (-8, TOP + 5, -1.5), (7, 1, 3), blade, rotation=(10, 0, 0), origin=(-1, TOP + 5.5, 0))
    p.cube("propeller_blade_b", (1, TOP + 5, -1.5), (7, 1, 3), blade, rotation=(-10, 0, 0), origin=(1, TOP + 5.5, 0))

    # Easter: bunny ears, one flopped over
    b = m.bone("bunny_ears", (0, TOP, 0))
    b.cube("bunny_band", (-8.5, TOP - 1, -1), (17, 2, 3), material("bunny_band", "flat", base="f2a3b6"))
    b.cube("bunny_ear_l", (2, TOP, -0.5), (4, 12, 2), bunny, detail=inner_ear, rotation=(0, 0, -10), origin=(4, TOP, 0.5))
    b.cube("bunny_ear_r_low", (-6, TOP, -0.5), (4, 6, 2), bunny, detail=inner_ear, rotation=(0, 0, 12), origin=(-4, TOP, 0.5))
    b.cube("bunny_ear_r_tip", (-6, TOP + 6, -0.5), (4, 6, 2), bunny, detail=inner_ear, rotation=(0, 0, 70), origin=(-4, TOP + 6, 0.5))

    # Halloween: a witch's hat, its point bent back
    b = m.bone("witch_hat", (0, TOP, 0))
    b.cube("witch_brim", (-11, TOP, -11), (22, 1, 22), witch)
    b.cube("witch_0", (-6, TOP + 1, -6), (12, 4, 12), witch)
    b.cube("witch_band", (-6, TOP + 1, -6), (12, 2, 12), witch_band, inflate=0.25)
    b.cube("witch_buckle", (-1.5, TOP + 0.5, -6.8), (3, 3, 1), gold)
    b.cube("witch_1", (-5, TOP + 5, -4.5), (10, 4, 10), witch)
    b.cube("witch_2", (-4, TOP + 9, -2.5), (8, 4, 8), witch)
    b.cube("witch_3", (-3, TOP + 13, -0.5), (6, 3, 6), witch)
    b.cube("witch_4", (-2, TOP + 15, 2), (4, 3, 4), witch)
    b.cube("witch_5", (-1, TOP + 16, 5), (2, 2, 3), witch)

    # Halloween: a jack-o'-lantern over the whole head (fitted to each head's own size, not just its width)
    b = m.bone("pumpkin", (0, TOP, 0))
    b.cube("pumpkin_shell", (-9, TOP - 17, -9), (18, 18, 18), pumpkin, detail=jack_face)
    b.cube("pumpkin_stem", (-1.5, TOP + 1, -1.5), (3, 3, 3), stem)

    assert tuple(r.name for r in m.roots) == ACCESSORIES
    return m


if __name__ == "__main__":
    build().write()
