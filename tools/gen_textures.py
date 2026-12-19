#!/usr/bin/env python3
"""Generates Hellcraft's textures (Minecraft 26.3 resource pack) from the pixel art below.

Run from the repo root:  python3 tools/gen_textures.py

Item icons are 16x16 character grids ('.' is transparent). Lucifer's two forms use 32x32 "swatch"
atlases: a 4x4 grid of 8x8 cells, one material each, which tools/gen_models.py maps onto the cuboids
of his models. No image library is needed; PNGs are written directly.
"""
import os
import random
import math
import struct
import zlib

OUT = os.path.join(os.path.dirname(__file__), "..", "versions", "26.4", "src", "main", "resources", "assets", "hellcraft",
                   "textures")


def png(path, pixels):
    """pixels: rows of (r, g, b, a) tuples."""
    h, w = len(pixels), len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *p) for p in row) for row in pixels)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def hexc(s, a=255):
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def art(name, palette, rows):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), name
    pixels = [[(0, 0, 0, 0) if c == "." else hexc(palette[c]) for c in row] for row in rows]
    png(os.path.join(OUT, "item", name + ".png"), pixels)


# ------------------------------------------------------------------------------------ item icons
# Hand-drawn 16x16 icons, lit from the upper left, with dark coloured outlines (vanilla style).

# the Blood Heart: an anatomical heart lit from the upper left: the vena cava (blue) and the aortic arch with its
# branches (pink) above, the pulmonary trunk (purple) rising in front, the coronary groove and its fat down to the apex
art("blood_heart", {"o": "2a0508", "1": "5a0a14", "2": "7e1220", "3": "a31c2a", "4": "c62e38", "5": "e0504f", "6": "f39a86",
                    "A": "8e2038", "a": "c44660", "b": "e47a8e", "c": "fbbcc4", "v": "3e3290", "w": "6a5cc0", "x": "a69ae6",
                    "g": "46060f", "f": "e0bc64", "F": "a8802c", "p": "5e1a46", "q": "8a3468", "r": "b45c94"}, [
    "..ooo..o.o.o....",
    ".oxwvoobobobo...",
    ".oxwvocbbbbbbo..",
    ".oxwvobaoooabAo.",
    ".oxwvoaoqrqoaAo.",
    ".oxwvoaoqrqpoAo.",
    ".oxwvoAopqqpoAo.",
    ".o554444pqqp432o",
    "o55554444pp4332o",
    "o56654444gf4332o",
    "o5654443g333221o",
    "o4544433gf32211o",
    ".o44433gF32211o.",
    "..o4333g32211o..",
    "...o433g21o.....",
    "....oooooo......",
])

# Blood Fragments: clotted blood crystals, one big faceted shard and two small ones
art("blood_fragment", {"o": "2a0508", "1": "4e0810", "2": "7a0f1a", "3": "a8182a", "4": "d0303e", "5": "f06a6a", "6": "ffc4bc"}, [
    "................",
    ".........oo.....",
    "........o54o....",
    ".......o5643o...",
    ".......o5433o...",
    "......o54332o...",
    "......o543321o..",
    ".oo...o4332211o.",
    "o54o..o43321o...",
    "o432o..o321o....",
    ".o21o..o221o.oo.",
    "..oo....o1o.o54o",
    "........oo..o431",
    "............o21o",
    ".............oo.",
    "................",
])

# Lucifer's Bane: a black star-shard of the Morning Star, a coal of hellfire at its heart
art("lucifers_bane", {"o": "07030c", "1": "1e1028", "2": "34203f", "3": "553866", "4": "7e5a94",
                      "R": "8a0a0a", "r": "e02a1a", "y": "ffb040", "w": "fff0c0"}, [
    ".......o........",
    "......o4o.......",
    "......o3o.......",
    "..o...o32o...o..",
    "...o.o3322o.o...",
    "...o4o3RR2o3o...",
    "....o3RrrR2o....",
    "oo4332rywr211oo.",
    ".oo332rrr2211oo.",
    "....o2RrR21o....",
    "...o3o21R21o1o..",
    "...o.o2211o.o...",
    "..o...o21o...o..",
    "......o21o......",
    "......o1o.......",
    ".......o........",
])

# the Vigil Candle: bone-white wax, dripping blood, on an iron dish, burning with soul fire
art("vigil_candle", {"o": "140c0a", "c": "e8ffff", "F": "8ff0ff", "f": "3cc4e4", "b": "1a6a8a", "W": "f6efe0", "w": "d8ccb0",
                     "d": "a8987a", "k": "2a2420", "I": "3c3c48", "i": "70707e", "j": "a0a0ae", "R": "8c0000"}, [
    ".......o........",
    "......obo.......",
    "......ofo.......",
    ".....ofFfo......",
    ".....ofcFo......",
    "......ofo.......",
    "......oko.......",
    ".....oWWwo......",
    ".....oWwwdo.....",
    ".....oWRwdo.....",
    "....oWWwwdo.....",
    ".....oWwwdo.....",
    "...ooWwwddoo....",
    "..ojjiiiiiiIo...",
    "...oIIIIIIIo....",
    "....ooooooo.....",
])

# the Soul Anchor: a soul bound in an iron anchor, glowing blue
art("soul_anchor", {"o": "0a0a12", "I": "3e3e4c", "i": "6a6a7a", "j": "a4a4b4", "S": "1a7aa0", "s": "3cc4e4", "c": "8ff0ff", "w": "e8ffff"}, [
    "......oooo......",
    ".....ojiiIo.....",
    ".....oio.Io.....",
    ".....ojiiIo.....",
    "..oooooiIooooo..",
    "..ojjjjiIiiiIo..",
    "..oooooiIooooo..",
    "......ojIo......",
    ".....oscsso.....",
    "....oscwcsSo....",
    "....osccssSo....",
    ".o...oSssSo...o.",
    "oio...oiIo...oIo",
    "ojio..oiIo..oiIo",
    ".ojiiiijiIiiiIo.",
    "..oooooooooooo..",
])

# the Blood Vial (3.7): a stoppered glass vial of dark blood, a highlight down its left side
art("blood_vial", {"o": "1a0c10", "k": "5a3a22", "K": "8a6038", "g": "b8d0d8", "G": "e8f6fa", "R": "4a0008", "r": "8c0010", "s": "c81828", "S": "f04050"}, [
    "................",
    "......oooo......",
    "......oKko......",
    "......oKko......",
    ".....oooooo.....",
    "......ogGo......",
    "......ogGo......",
    ".....ogGgoo.....",
    "....ogGrrrRo....",
    "...oGSsrrrrRo...",
    "...oGsrrrrrRo...",
    "...oGsrrrrRRo...",
    "...ogrrrrRRRo...",
    "....orrRRRRo....",
    ".....oooooo.....",
    "................",
])

# the Pilgrim's Shell: a scallop, the pilgrim's badge, ribbed and sun-bleached, lit from the upper left, a red cross at its hinge
art("pilgrim_shell", {"o": "4a2a10", "1": "8a5a28", "2": "b8843c", "3": "d8aa60", "4": "f0d090", "5": "fff0c8", "r": "8a1010", "R": "d83030"}, [
    "................",
    "......oooo......",
    "...ooo4455ooo...",
    "..o5554355332o..",
    ".o445543553344o.",
    "o44455335532444o",
    "o54445335524442o",
    "o55445535324422o",
    "o55533535244221o",
    ".oo55353R2422oo.",
    "...oo53RRR2oo...",
    ".....o54R2o.....",
    ".....o22r22o....",
    "....o222o222o...",
    ".....ooo.ooo....",
    "................",
])

# the Halo: a ring of light seen from a little above, with a glint either side
art("halo", {"o": "6a4208", "G": "b8841c", "g": "f0c040", "y": "ffe68a", "w": "fffbe8"}, [
    "................",
    "................",
    "...w............",
    "..wyw......w....",
    "...w.oooooo.....",
    "...ooyyyyyyoo...",
    "..oyygggggggGo..",
    ".oygGo....oGgGo.",
    ".oygo......oGGo.",
    ".oygGo....oGgGo.",
    "..oGggggggggGo..",
    "...ooGGGGGGoo...",
    ".....oooooo.w...",
    "...........wyw..",
    "............w...",
    "................",
])

# the Seraph Wings: two white wings, their primaries layered, clasped in gold
_WING = [
    "........",
    "........",
    ".oo.....",
    "oWWoo...",
    "oWWWWoo.",
    "owWWWWWo",
    "owwWWWWg",
    ".owwwWWg",
    ".oswwwWo",
    "..osswso",
    "..owoswo",
    "...owoso",
    "....o.oo",
    "........",
    "........",
    "........",
]
art("seraph_wings", {"o": "5a6078", "W": "ffffff", "w": "dfe6f2", "s": "a8b4cc", "g": "ffd24a"}, [r + r[::-1] for r in _WING])

# Beatrice's Rose: a pink rose, its heart deep crimson, on a thorned stem
art("beatrices_rose", {"o": "3a0a1a", "P": "ff8ab8", "p": "ffc6dc", "R": "d0406e", "r": "9a1f4a", "d": "c05080",
                       "S": "3a7a2a", "L": "5aa040", "l": "8ad060"}, [
    "................",
    ".....oooooo.....",
    "....oPPpPPPo....",
    "...oPpppPPPPo...",
    "...oPpRRpPPdo...",
    "...oPRprRpPdo...",
    "...oPpRRpPddo...",
    "....oPPPPddo....",
    ".....oodddo.....",
    "....oLo.So......",
    "...oLlLoSo......",
    "....ooLSSo......",
    ".......So.......",
    ".......oSo......",
    "........So......",
    "........o.......",
])

# the Keys of Peter: the angel's two keys at Purgatory's gate, gold and silver, crossed, their bows below and their bits
# above; drawn as two diagonal keys over each other, each outlined, lit from the upper left
def keys_of_peter():
    grid = [["."] * 16 for _ in range(16)]

    def put(r, c, ch):
        if 0 <= r < 16 and 0 <= c < 16:
            grid[r][c] = ch

    def key(flip, light, mid, dark):
        col = (lambda c: 15 - c) if flip else (lambda c: c)
        # the shaft, from the bit (upper) down to the bow
        for r in range(2, 11):
            put(r, col(r), mid)
            put(r, col(r + 1), dark)
        # the bit: two teeth off the top of the shaft
        put(2, col(4), mid)
        put(3, col(5), dark)
        put(4, col(2), light)
        put(5, col(3), mid)
        # the bow: a ring round (12, 12)
        for r, c, ch in ((10, 11, light), (10, 12, light), (10, 13, mid), (11, 10, light), (11, 14, mid), (12, 10, mid),
                         (12, 14, dark), (13, 10, mid), (13, 14, dark), (14, 11, dark), (14, 12, dark), (14, 13, dark)):
            put(r, col(c), ch)

    key(True, "l", "s", "S")
    key(False, "y", "g", "G")
    # dark outline round everything drawn
    out = [row[:] for row in grid]
    for r in range(16):
        for c in range(16):
            if grid[r][c] == ".":
                if any(0 <= r + dr < 16 and 0 <= c + dc < 16 and grid[r + dr][c + dc] != "." for dr, dc in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    out[r][c] = "o"
    return ["".join(row) for row in out]


art("keys_of_peter", {"o": "2e2410", "G": "8a6418", "g": "d0a634", "y": "fbe27a", "S": "5c6474", "s": "a8b0c0", "l": "eef2f8"},
    keys_of_peter())


# Ariadne's Thread: a ball of red wool wound round and round, a loose end trailing off to the lower right
def ariadnes_thread():
    import math
    rows = []
    for r in range(16):
        row = ""
        for c in range(16):
            dx, dy = c - 6.5, r - 6.5
            d = math.hypot(dx, dy)
            if d < 5.6:
                # the winding: bands across the ball, lighter towards the upper left
                band = int((dx * 0.8 + dy * 1.3) * 0.9 + 20) % 3
                lit = (-dx - dy) / 8.0
                row += "5" if lit > 0.55 and band == 0 else "4" if lit > 0.1 + band * 0.1 else "3" if band != 2 else "2"
            elif d < 6.5:
                row += "o"
            else:
                row += "."
        rows.append(row)
    # the loose end
    for r, c in ((11, 11), (12, 12), (12, 13), (13, 14), (14, 14), (15, 13)):
        rows[r] = rows[r][:c] + "3" + rows[r][c + 1:]
    return rows


art("ariadnes_thread", {"o": "3a0a0a", "2": "7a1414", "3": "b02424", "4": "d84040", "5": "f88a7a"}, ariadnes_thread())


STEEL = {"o": "1a0e10", "W": "f4f4f8", "w": "c4c6d0", "s": "7c7e8e", "R": "a01818", "r": "e03a3a",
         "G": "7a5a1c", "g": "d4a93c", "y": "f5d77a", "H": "3a1e10", "h": "7a4424", "i": "8a8c9a",
         "B": "ece2cc", "b": "bdae8e", "d": "857458"}

# the Bloodletter: a steel blade with a blood-filled fuller, a gold guard and a ruby pommel
art("bloodletter", STEEL, [
    ".............ooo",
    "............oWWo",
    "...........oWrso",
    "..........oWRso.",
    ".........oWRso..",
    "........oWRso...",
    "..oo...oWRso....",
    "..ogo.oWRso.....",
    "...oyoWRso......",
    "...ogyWso.......",
    "....oggo........",
    "...ohogGo.......",
    "..oho..oGo......",
    ".oho....oo......",
    "orro............",
    ".oo.............",
])

# the Reaper of Minos: a bone scythe blade on a dark shaft, bloodied at the tip
art("reaper_of_minos", STEEL, [
    ".....ooooooo....",
    "...ooBBBBBBBoo..",
    "..oBBbbbbbbbbho.",
    ".oBbbddooooohHo.",
    ".oRdoo....ohHo..",
    "ooRo.....ohHo...",
    "oro.....ohHo....",
    ".o.....ohHo.....",
    "......ohHo......",
    ".....ohHo.......",
    "....ohHo........",
    "...ohHo.........",
    "..ohHo..........",
    ".ohHo...........",
    "oiHo............",
    "ooo.............",
])

# the Tithe Axe: a broad bearded head of dark steel with a bright honed edge and a fuller, blood down the lower edge
# and dripping from the beard, a gold collar, a leather-wrapped grip and a gold pommel
art("tithe_axe", dict(STEEL, S="5a5c6c", k="2a1610", K="6e4630"), [
    "..ooooooo...ohHo",
    ".oWwwsssSSSohHo.",
    "oWwwssssSSohHo..",
    "oWwsSssSSohHo...",
    "oWrsSsSSohHo....",
    "orRsSsoogGo.....",
    "oRrsSoohHo......",
    "oRRsoohHo.......",
    ".oRoohHo........",
    "..oohHo.........",
    ".rohHo..........",
    ".oKko...........",
    "oKko............",
    "gGo.............",
    "oo..............",
    "................",
])

# the Blood Pickaxe: a crimson-steel head bound to its haft with bone
art("blood_pickaxe", {"o": "1a0508", "2": "7a1018", "3": "a81c26", "r": "d0343c", "5": "f07068",
                      "H": "3a1e10", "h": "7a4424", "B": "e2d8c4"}, [
    "................",
    "................",
    "....oooooo......",
    "...o5rrrr3o.....",
    "....oo2233ro....",
    "......oBo23ro...",
    ".....ohBo.o23o..",
    "....ohHo...o3ro.",
    "...ohHo....o23o.",
    "..ohHo......o2o.",
    ".ohHo........o..",
    "ohHo............",
    "oHo.............",
    "oo..............",
    "................",
    "................",
])

ARMOUR = {"o": "1a0505", "1": "4a0808", "2": "7a0e12", "3": "a81a22", "4": "d0343a", "5": "f07068", "B": "e2d8c4", "b": "a8997c",
          "e": "ff5a3a", "k": "0e0202"}

# a crimson helm with a bone crest and brow, a skull's visor with burning eye slits, and cheek guards
art("blood_helmet", ARMOUR, [
    "................",
    ".......oo.......",
    "....ooobBooo....",
    "...o554bB4433o..",
    "..o5444bB43322o.",
    "..o44BBBBBBb21o.",
    "..o43okeekok21o.",
    "..o43o2kk2ob21o.",
    "..o43o....o321o.",
    "..oBbo....obb1o.",
    "...oo......ooo..",
    "................",
    "................",
    "................",
    "................",
    "................",
])

# ribs of bone over crimson plate, a spine down the middle, the shoulders lit from the left
art("blood_chestplate", ARMOUR, [
    "................",
    "..ooo......ooo..",
    ".o554o....o432o.",
    ".o5444oooo4322o.",
    ".o4443BbbB3322o.",
    ".oo43bBBBBb32oo.",
    "...o43b33b321o..",
    "...o4bBBBBb21o..",
    "...o43b33b321o..",
    "...o4bBBBBb21o..",
    "...o433bb3221o..",
    "...o43333b221o..",
    "...o32222b211o..",
    "...oooooooooo...",
    "................",
    "................",
])

# a belt of bone, crimson plate down each leg, bone guards over the knees
art("blood_leggings", ARMOUR, [
    "................",
    "...oooooooooo...",
    "...oBBBbBBbbo...",
    "...o54443322o...",
    "...o4433o321o...",
    "...o443oo321o...",
    "...o443oo321o...",
    "...oBBboobBbo...",
    "...obBboobbbo...",
    "...o433oo321o...",
    "...o433oo221o...",
    "...o332oo221o...",
    "...o322oo211o...",
    "...oooo..oooo...",
    "................",
    "................",
])

# greaves with bone cuffs and toe caps
art("blood_boots", ARMOUR, [
    "................",
    "................",
    "................",
    "................",
    "................",
    "..oooo....oooo..",
    "..oBBo....obbo..",
    "..o54o....o42o..",
    "..o43o....o32o..",
    "..o43o....o321o.",
    ".o543o....o3221o",
    "o54432o..o43221o",
    "oBBbbbo..oBbbb1o",
    "ooooooo..oooooo.",
    "................",
    "................",
])


# The blood armour as worn, painted face by face on Minecraft's 64x32 armour layers (layer 1: helmet, chestplate,
# boots; layer 2: leggings). Each body part has its own design: a skull-visored helm with a bone crest, a ribcage of
# bone over the breastplate and a spine down the back, pauldrons and vambraces, a belted waist with knee guards, and
# greaves with bone cuffs and toe caps. The infernal (reinforced) armour from the Hellforge is the same design in
# blackened steel with brass trim and molten cracks, so the two are told apart at a glance.
ARMOUR_KINDS = {
    "blood": {"plate": "8a1418", "lit": "c83238", "dark": "4c080c", "edge": "260406",
              "trim": "e2d8c4", "trim_d": "a8997c", "trim_k": "6e6250", "eye": "ff5a3a", "eye_d": "a01a10",
              "vein": None},
    "infernal_blood": {"plate": "2c2828", "lit": "5c5450", "dark": "161212", "edge": "080606",
                       "trim": "e0a83c", "trim_d": "a8741e", "trim_k": "5e3c10", "eye": "ffd860", "eye_d": "e07818",
                       "vein": ("ffc040", "ff7018", "a8300a")},
}


def armour_worn(kind):
    k = {n: (hexc(v) if isinstance(v, str) else v) for n, v in ARMOUR_KINDS[kind].items()}
    veins = [hexc(v) for v in k["vein"]] if k["vein"] else None
    vr = random.Random("veins-" + kind)

    def canvas():
        return [[(0, 0, 0, 0)] * 64 for _ in range(32)]

    def plate(px, x0, y0, w, h, rows=None, seed=0, ridge=None):
        """A metal face: lit from above, darker below, a dark rim round the edge, a faint grain; rows limits it."""
        g = random.Random("%s-%d-%d-%d" % (kind, x0, y0, seed))
        for v in range(h):
            if rows and not (rows[0] <= v <= rows[1]):
                continue
            for u in range(w):
                t = v / max(1, h - 1)
                f = 1.18 - 0.36 * t + (g.random() - 0.5) * 0.10
                c = shade(k["plate"], f)
                if v == (rows[0] if rows else 0):
                    c = shade(k["lit"], 0.92 + (g.random() - 0.5) * 0.08)
                elif u == 0 or u == w - 1:
                    c = shade(c, 0.86)                       # a soft shadow where the face turns the corner
                if v == (rows[1] if rows else h - 1):
                    c = k["edge"]
                if ridge is not None and u == ridge:
                    c = shade(k["lit"], 0.95)
                px[y0 + v][x0 + u] = c

    def put(px, x, y, c):
        if 0 <= x < 64 and 0 <= y < 32:
            px[y][x] = c

    def trim_row(px, x0, y, w, studs=True):
        for u in range(w):
            put(px, x0 + u, y, k["trim"] if (u % 3 or not studs) else k["trim_d"])
        put(px, x0, y, k["trim_d"])
        put(px, x0 + w - 1, y, k["trim_k"])

    def crack(px, x0, y0, w, h, n, rows=None):
        """Infernal plates only: molten cracks wandering down the face, bright at the heart, cooling at the ends."""
        if not veins:
            return
        lo, hi = rows if rows else (0, h - 1)
        for _ in range(n):
            u = vr.randrange(1, max(2, w - 1))
            v = vr.randrange(lo, max(lo + 1, hi))
            length = vr.randrange(3, 7)
            for i in range(length):
                if not (lo <= v <= hi and 0 < u < w - 1):
                    break
                put(px, x0 + u, y0 + v, veins[0] if i in (1, 2) else veins[1] if i < length - 1 else veins[2])
                v += 1
                u += vr.choice((-1, 0, 0, 1))

    # ------------------------------------------------------------------ layer 1: helmet, chestplate, boots
    px = canvas()
    # the helmet: top (8,0), bottom (16,0), right (0,8), front (8,8), left (16,8), back (24,8)
    plate(px, 8, 0, 8, 8, seed=1)
    for v in range(8):                                        # the crest from brow to nape
        put(px, 11, v, k["trim"]); put(px, 12, v, k["trim_d"])
    plate(px, 16, 0, 8, 8, seed=2)
    for x0, side in ((0, "right"), (16, "left")):
        plate(px, x0, 8, 8, 8, seed=3 + x0)
        front = 7 if side == "right" else 0                  # the face end of a side
        for v in range(4, 8):                                 # a cheek guard toward the face
            for du in range(3):
                u = front - du if side == "right" else front + du
                put(px, x0 + u, 8 + v, shade(k["lit"], 0.85 if du else 1.0))
        put(px, x0 + (front - 3 if side == "right" else front + 3), 8 + 5, k["trim"])     # a rivet
        trim_row(px, x0, 8 + 2, 8, studs=False)               # the brow band runs round
        crack(px, x0, 8, 8, 8, 1, rows=(3, 7))
    # the face: brow band, burning eye slits, a nasal guard, teeth along the jaw
    plate(px, 8, 8, 8, 8, seed=9)
    trim_row(px, 8, 10, 8)
    for u in (1, 2, 5, 6):
        put(px, 8 + u, 11, k["edge"])
        put(px, 8 + u, 12, k["eye"] if u in (2, 5) else k["eye_d"])
    for v in range(10, 15):
        put(px, 11, 8 + v - 8 + 0, k["trim"]); put(px, 12, 8 + v - 8 + 0, k["trim_d"])
    for u in (1, 2, 5, 6):
        put(px, 8 + u, 14, k["trim"] if u % 2 else k["trim_d"])
    put(px, 8 + 3, 14, k["edge"]); put(px, 8 + 4, 14, k["edge"])
    # the back: a layered neck guard
    plate(px, 24, 8, 8, 8, seed=10)
    trim_row(px, 24, 10, 8, studs=False)
    for v in (12, 14):
        for u in range(8):
            put(px, 24 + u, 8 + v - 8, shade(k["lit"], 0.9))
            put(px, 24 + u, 8 + v - 7, shade(k["dark"], 1.0))
    crack(px, 24, 8, 8, 8, 2, rows=(4, 7))

    # the chestplate: body top (20,16), bottom (28,16), right (16,20), front (20,20), left (28,20), back (32,20)
    plate(px, 20, 16, 8, 4, seed=11)
    plate(px, 28, 16, 8, 4, seed=12)
    for x0 in (16, 28):
        plate(px, x0, 20, 4, 12, seed=13 + x0)
        trim_row(px, x0, 20, 4, studs=False)
        crack(px, x0, 20, 4, 12, 1)
    plate(px, 20, 20, 8, 12, seed=14)
    trim_row(px, 20, 20, 8)                                   # the collar
    if not veins:
        # a ribcage of bone: the sternum, and three pairs of ribs curving down from it
        for v in range(1, 9):
            put(px, 23, 20 + v, k["trim"]); put(px, 24, 20 + v, k["trim_d"])
        for i, v in enumerate((2, 4, 6)):
            for u in range(1, 3):
                put(px, 20 + 3 - u, 20 + v + (u == 2), k["trim"])
                put(px, 20 + 4 + u, 20 + v + (u == 2), k["trim_d"])
            put(px, 20 + 0, 20 + v + 2, k["trim_k"]); put(px, 20 + 7, 20 + v + 2, k["trim_k"])
    else:
        # brass ribs on black, a molten heart and cracks spreading from it
        for v in range(1, 9):
            put(px, 23, 20 + v, k["trim_d"]); put(px, 24, 20 + v, k["trim_k"])
        for v in (2, 4, 6):
            for u in (1, 2, 5, 6):
                put(px, 20 + u, 20 + v + (u in (1, 6)), k["trim_d"] if u < 4 else k["trim_k"])
        put(px, 23, 24, veins[0]); put(px, 24, 24, veins[0]); put(px, 23, 25, veins[1]); put(px, 24, 23, veins[1])
        crack(px, 20, 20, 8, 12, 3, rows=(2, 10))
    trim_row(px, 20, 30, 8, studs=False)                      # the lower rim
    plate(px, 32, 20, 8, 12, seed=15)
    trim_row(px, 32, 20, 8)
    for v in range(1, 11):                                    # the spine, vertebra by vertebra
        put(px, 35, 20 + v, k["trim"] if v % 2 else k["trim_k"]); put(px, 36, 20 + v, k["trim_d"] if v % 2 else k["trim_k"])
    for v in (3, 4):                                          # shoulder blades
        for u in (1, 2, 5, 6):
            put(px, 32 + u, 20 + v, shade(k["lit"], 0.9))
    crack(px, 32, 20, 8, 12, 2, rows=(2, 10))
    # the arms: top (44,16), bottom (48,16), right (40,20), front (44,20), left (48,20), back (52,20)
    plate(px, 44, 16, 4, 4, seed=16)
    put(px, 45, 17, k["trim"]); put(px, 46, 18, k["trim_d"])  # a stud on the pauldron
    plate(px, 48, 16, 4, 4, seed=17)
    for i, x0 in enumerate((40, 44, 48, 52)):
        plate(px, x0, 20, 4, 5, seed=18 + i)                  # the pauldron, the big plate on the shoulder
        trim_row(px, x0, 24, 4, studs=False)
        for v in range(5, 8):                                 # mail between pauldron and vambrace
            for u in range(4):
                put(px, x0 + u, 20 + v, shade(k["dark"], 1.15 if (u + v) % 2 else 0.85))
        plate(px, x0, 28, 4, 4, seed=22 + i)                  # the vambrace
        trim_row(px, x0, 28, 4, studs=False)
        crack(px, x0, 20, 4, 5, 1)
    # the boots, the lower half of the legs: top (4,16), bottom (8,16), right (0,20), front (4,20), left (8,20), back (12,20)
    plate(px, 8, 16, 4, 4, seed=26)
    for i, x0 in enumerate((0, 4, 8, 12)):
        plate(px, x0, 20, 4, 12, rows=(6, 11), seed=27 + i)
        trim_row(px, x0, 26, 4, studs=False)                  # the cuff
        crack(px, x0, 20, 4, 12, 1, rows=(7, 10))
    for u in range(4):                                        # the toe cap
        put(px, 4 + u, 31, k["trim"] if u in (1, 2) else k["trim_d"])
        put(px, 4 + u, 30, k["trim_d"] if u in (1, 2) else shade(k["plate"], 1.0))
    png(os.path.join(OUT, "entity", "equipment", "humanoid", kind + ".png"), px)

    # ------------------------------------------------------------------ layer 2: leggings
    px = canvas()
    # the waist: the lower part of the body box, a belt with a buckle in front
    for x0, w in ((16, 4), (20, 8), (28, 4), (32, 8)):
        plate(px, x0, 20, w, 12, rows=(7, 11), seed=40 + x0)
        trim_row(px, x0, 27, w, studs=False)
    for v in (27, 28):                                        # the buckle
        put(px, 23, v, k["trim_k"]); put(px, 24, v, k["trim_k"])
    put(px, 23, 28, k["eye"] if veins else k["trim"]); put(px, 24, 28, k["eye_d"] if veins else k["trim_d"])
    # the legs: thigh plates, knee guards on the front, the shin above the boot
    for i, x0 in enumerate((0, 4, 8, 12)):
        plate(px, x0, 20, 4, 12, rows=(0, 9), seed=50 + i)
        crack(px, x0, 20, 4, 12, 1, rows=(1, 8))
    for u in range(4):
        put(px, 4 + u, 25, k["trim"]); put(px, 4 + u, 26, k["trim_d"] if u in (1, 2) else k["trim_k"])   # the knee guard
    for x0 in (0, 8, 12):
        for u in range(4):
            put(px, x0 + u, 25, shade(k["lit"], 0.9))
    plate(px, 4, 16, 4, 4, seed=60)
    png(os.path.join(OUT, "entity", "equipment", "humanoid_leggings", kind + ".png"), px)


# ---------------------------------------------------------------------- Lucifer swatch atlases
# cell index = row * 4 + column; each cell is 8x8 pixels (4x4 model UV units)

rng = random.Random(6660)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def bevel(cell, light=1.12, dark=0.8):
    """Each cell covers a whole face of a cuboid: a lit top edge and a shadowed bottom edge give it volume."""
    for x in range(8):
        cell[0][x] = shade(cell[0][x], light)
        cell[7][x] = shade(cell[7][x], dark)
    for y in range(1, 7):
        cell[y][7] = shade(cell[y][7], 0.9)
    return cell


def noise_cell(base, spread=0.18):
    """A material with grain: 2x2 clusters of light and shade over a fine noise, not per-pixel static."""
    blobs = [[1.0 + (rng.random() - 0.5) * spread for _ in range(4)] for _ in range(4)]
    cell = [[shade(base, blobs[y // 2][x // 2] + (rng.random() - 0.5) * spread * 0.35) for x in range(8)] for y in range(8)]
    return bevel(cell)


def stripes_cell(dark, light):
    """Layered feathers, scales or fur: offset rows of strands, each lit at its root and dark at its tip."""
    cell = []
    for y in range(8):
        row = []
        for x in range(8):
            k = (x + (y // 2) * 2) % 4
            c = light if k == 0 else dark
            f = 1.15 if (y % 2 == 0 and k == 0) else (0.85 if y % 2 else 1.0)
            row.append(shade(c, f * (1.0 + (rng.random() - 0.5) * 0.08)))
        cell.append(row)
    return bevel(cell, 1.08, 0.82)


def gradient_cell(top, bottom):
    """Horn, bone, gold and ice: a smooth ramp, dithered where one band meets the next."""
    out = []
    for y in range(8):
        row = []
        for x in range(8):
            t = (y + (0.5 if (x + y) % 2 else 0.0)) / 7.5
            t = max(0.0, min(1.0, t))
            c = tuple(int(top[i] * (1 - t) + bottom[i] * t) for i in range(3)) + (255,)
            row.append(shade(c, 1.0 + (rng.random() - 0.5) * 0.05))
        out.append(row)
    for x in range(8):
        out[0][x] = shade(out[0][x], 1.1)
    return out


def face_cell(skin, eye, mouth=None, tears=False):
    """A face: a heavy brow, sunken sockets with a burning eye and a glint, a shaded nose and a mouth."""
    cell = noise_cell(skin, 0.08)
    brow, socket = shade(skin, 0.55), shade(skin, 0.35)
    for x in range(1, 7):
        cell[2][x] = brow if x not in (3, 4) else shade(skin, 0.75)
    for x in (1, 2, 5, 6):
        cell[3][x] = socket
    cell[3][2] = cell[3][5] = eye                               # the eyes, looking forward
    cell[3][1] = cell[3][6] = shade(eye, 0.6)
    cell[4][3] = cell[4][4] = shade(skin, 1.12)                 # the bridge of the nose, lit
    cell[5][3] = cell[5][4] = shade(skin, 0.7)                  # its shadow
    if mouth:
        for x in range(2, 6):
            cell[6][x] = mouth
        cell[6][1] = cell[6][6] = shade(skin, 0.7)
    if tears:
        for y in (4, 5, 6):
            cell[y][1] = cell[y][6] = hexc("8a0000") if y < 6 else hexc("5a0000")
    return cell


def atlas(name, cells):
    pixels = [[(0, 0, 0, 0)] * 32 for _ in range(32)]
    for i, cell in enumerate(cells):
        if cell is None:
            continue
        cx, cy = (i % 4) * 8, (i // 4) * 8
        for y in range(8):
            for x in range(8):
                pixels[cy + y][cx + x] = cell[y][x]
    png(os.path.join(OUT, "item", "boss", name + ".png"), pixels)


SKIN = hexc("7a0c10")
atlas("lucifer_morning_star", [
    noise_cell(SKIN),                                        # 0 skin
    noise_cell(shade(SKIN, 0.6)),                            # 1 skin in shadow
    stripes_cell(hexc("0d0a10"), hexc("2a1d38")),            # 2 black feathers
    stripes_cell(hexc("1a1222"), hexc("4a2d63")),            # 3 feather tips (violet sheen)
    gradient_cell(hexc("e8dcc0"), hexc("6b5d45")),           # 4 horn
    noise_cell(hexc("2a1f14"), 0.1),                         # 5 horn tip
    gradient_cell(hexc("ffe27a"), hexc("b8861c")),           # 6 gold halo
    face_cell(SKIN, hexc("ffd23a"), hexc("2a0000")),         # 7 face: burning eyes
    gradient_cell(hexc("e6e6ee"), hexc("8a8a96")),           # 8 blade
    noise_cell(hexc("b51818"), 0.2),                         # 9 blade edge (blood)
    noise_cell(hexc("241612"), 0.15),                        # 10 hilt / belt
    stripes_cell(hexc("120a0a"), hexc("2b1515")),            # 11 loincloth
    noise_cell(hexc("f0a020"), 0.3),                         # 12 ember
    None, None, None,
])

atlas("lucifer_emperor", [
    face_cell(hexc("8e0e0e"), hexc("ffe060"), hexc("300000"), tears=True),   # 0 red face (hatred)
    face_cell(hexc("c9b56a"), hexc("fff4c0"), hexc("4a3a10"), tears=True),   # 1 pale yellow face (impotence)
    face_cell(hexc("141014"), hexc("ff3020"), hexc("000000"), tears=True),   # 2 black face (ignorance)
    noise_cell(hexc("6a0a0e")),                                              # 3 body skin
    noise_cell(hexc("5a1822"), 0.16),                                        # 4 bat wing membrane
    gradient_cell(hexc("c8b8a0"), hexc("5a4a3a")),                           # 5 wing bone
    gradient_cell(hexc("dff4ff"), hexc("8fc4e8")),                           # 6 ice
    noise_cell(hexc("5f8fb8"), 0.1),                                         # 7 deep ice
    gradient_cell(hexc("e8dcc0"), hexc("6b5d45")),                           # 8 horn
    gradient_cell(hexc("ffe27a"), hexc("8a6012")),                           # 9 tarnished crown
    noise_cell(hexc("300808"), 0.1),                                         # 10 hair / shadow
    noise_cell(hexc("b01010"), 0.25),                                        # 11 blood
    None, None, None, None,
])

# the blood armour as worn (layer 1: helmet, chestplate and boots; layer 2: leggings)
for armour_kind in ARMOUR_KINDS:
    armour_worn(armour_kind)

# the infernal (reinforced) armour's icons: the blood armour's, recoloured in blackened steel and brass with burning eyes
INFERNAL_RECOLOUR = {"1a0505": "080606", "4a0808": "1c1818", "7a0e12": "34302e", "a81a22": "4e4844", "d0343a": "6e6660",
                     "f07068": "948a82", "e2d8c4": "e0a83c", "a8997c": "a8741e", "ff5a3a": "ffd860", "0e0202": "050303"}


def recolour_icon(name, mapping):
    from PIL import Image
    src = Image.open(os.path.join(OUT, "item", name + ".png")).convert("RGBA")
    table = {hexc(a)[:3]: hexc(b)[:3] for a, b in mapping.items()}
    pixels = [[(0, 0, 0, 0)] * src.width for _ in range(src.height)]
    for y in range(src.height):
        for x in range(src.width):
            r, g, b, al = src.getpixel((x, y))
            if al:
                pixels[y][x] = table.get((r, g, b), (r, g, b)) + (al,)
    png(os.path.join(OUT, "item", "infernal_" + name + ".png"), pixels)


for piece in ("blood_helmet", "blood_chestplate", "blood_leggings", "blood_boots"):
    recolour_icon(piece, INFERNAL_RECOLOUR)
# the old armour painter drew from the shared rng; draw as many numbers so the textures painted after it stay as they were
for x0, y0, x1, y1 in [(0, 0, 32, 16), (16, 16, 40, 32), (40, 16, 56, 32), (0, 16, 16, 32), (16, 16, 40, 32), (0, 16, 16, 32)]:
    for _ in range(((x1 - x0) // 2 + 1) * ((y1 - y0) // 2 + 1) + (x1 - x0) * (y1 - y0)):
        rng.random()


def halo_layer():
    """The Halo as worn (64x32 humanoid layer, helmet only): a ring of light lying on the crown of the head
    (the top face, 8..16 x 0..8) and a gold circlet round the brow (the top two rows of the four sides)."""
    pixels = [[(0, 0, 0, 0)] * 64 for _ in range(32)]
    light, gold, deep, glint = hexc("ffe68a"), hexc("f0c040"), hexc("a8761a"), hexc("fffbe8")
    for y in range(8):
        for x in range(8):
            d = math.hypot(x - 3.5, y - 3.5)
            if 2.2 <= d <= 3.75:
                # lit from the upper left, like the icons
                pixels[y][8 + x] = light if x + y < 6 else gold if x + y < 10 else deep
    for x in range(32):
        pixels[8][x] = light if x % 4 else glint
        pixels[9][x] = gold
    for x in (11, 12):
        pixels[9][x] = glint                                        # a jewel of light at the front
    pixels[8][11] = pixels[8][12] = glint
    png(os.path.join(OUT, "entity", "equipment", "humanoid", "halo.png"), pixels)


def seraph_wings_layer():
    """The Seraph Wings as worn (64x32 wings layer: each wing is one 10x20x2 box at 22, 0): white primaries in
    overlapping rows, each feather lit on its left and shadowed on its right, ragged at the tips, and a gold
    band along the shoulder."""
    rng_w = random.Random(7)
    pixels = [[(0, 0, 0, 0)] * 64 for _ in range(32)]
    white, pale, shadow, edge, gold = hexc("ffffff"), hexc("e4eaf4"), hexc("aab6cc"), hexc("6a7088"), hexc("ffd24a")
    # the long faces (front 24..34, back 36..46) and the thin sides and ends
    for x0, w in ((24, 10), (36, 10), (22, 2), (34, 2)):
        tips = [16 + rng_w.randint(0, 3) + (2 if (i % 2) else 0) for i in range(w)]
        for x in range(x0, x0 + w):
            i = x - x0
            tip = min(21, tips[i] + (i * 2 // w if x0 >= 24 else 0))
            for y in range(2, 2 + tip):
                row = (y - 2) % 6
                if row == 5:
                    c = edge if i % 2 else shadow                   # where a row of feathers overlaps the next
                elif i % 2 == 0:
                    c = white if row < 3 else pale
                else:
                    c = pale if row < 2 else shadow
                pixels[y][x] = c
            pixels[2][x] = gold
            pixels[3][x] = gold if i % 3 else hexc("c89a2a")
            pixels[2 + tip - 1][x] = edge                           # the feather's tip
    for x in range(24, 34):
        pixels[0][x] = pixels[1][x] = gold                         # the top end, at the shoulder
    for x in range(34, 44):
        pixels[0][x] = pixels[1][x] = shadow if x % 2 else edge   # the bottom end, the feathers' tips
    png(os.path.join(OUT, "entity", "equipment", "wings", "seraph_wings.png"), pixels)


# Paradiso's relics as worn
halo_layer()
seraph_wings_layer()

# ---------------------------------------------------------------------- the circle guardians


def pattern_cell(base, colours):
    """Geryon's painted hide: knots and little circles (Inferno XVII)."""
    cell = noise_cell(base, 0.12)
    for (cx, cy), col in zip(((1, 1), (5, 2), (2, 5), (6, 6)), colours):
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            cell[cy + dy][cx + dx] = col
        cell[cy][cx] = shade(col, 1.4)
    return cell


def fanged_face(skin, eye):
    """A beast's face: burning eyes and a row of fangs."""
    cell = face_cell(skin, eye)
    for x in range(1, 7):
        cell[6][x] = hexc("e8e0d0") if x % 2 else hexc("300000")
    cell[7][2] = cell[7][5] = hexc("e8e0d0")
    return cell


atlas("guardian_minos", [
    noise_cell(hexc("6b7a5a")),                                  # 0 skin
    noise_cell(hexc("3e4a34")),                                  # 1 skin in shadow
    stripes_cell(hexc("2a1238"), hexc("4a2266")),                # 2 judge's robe
    gradient_cell(hexc("ffe27a"), hexc("a0741c")),               # 3 gold trim and crown
    stripes_cell(hexc("1f4a1c"), hexc("3f7a34")),                # 4 tail scales
    noise_cell(hexc("c8c090"), 0.1),                             # 5 tail belly
    face_cell(hexc("6b7a5a"), hexc("ffe040"), hexc("200000")),   # 6 face: the judge
    noise_cell(hexc("9a9a9a"), 0.2),                             # 7 beard
    gradient_cell(hexc("e8dcc0"), hexc("6b5d45")),               # 8 horn
    None, None, None, None, None, None, None,
])

atlas("guardian_cerberus", [
    noise_cell(hexc("1c1410"), 0.25),                            # 0 fur
    noise_cell(hexc("0c0806"), 0.2),                             # 1 dark fur
    fanged_face(hexc("1c1410"), hexc("ff2010")),                 # 2 face
    noise_cell(hexc("8a0a0a"), 0.2),                             # 3 maw
    noise_cell(hexc("5a5a64"), 0.15),                            # 4 iron collar
    noise_cell(hexc("2a2020"), 0.1),                             # 5 claws
    noise_cell(hexc("4a5a1a"), 0.3),                             # 6 filth
    gradient_cell(hexc("e8e0d0"), hexc("a09880")),               # 7 fangs
    None, None, None, None, None, None, None, None,
])

atlas("guardian_plutus", [
    noise_cell(hexc("5a4a3a"), 0.2),                             # 0 wolf fur
    noise_cell(hexc("342a20"), 0.2),                             # 1 dark fur
    fanged_face(hexc("5a4a3a"), hexc("ffd23a")),                 # 2 face
    gradient_cell(hexc("ffe27a"), hexc("b8861c")),               # 3 gold
    noise_cell(hexc("8a6a1a"), 0.3),                             # 4 tarnished gold
    noise_cell(hexc("9a8a70"), 0.15),                            # 5 bloated belly
    stripes_cell(hexc("4a0814"), hexc("7a1024")),                # 6 velvet
    None, None, None, None, None, None, None, None, None,
])

atlas("guardian_minotaur", [
    noise_cell(hexc("5a3a20"), 0.2),                             # 0 hide
    noise_cell(hexc("342010"), 0.2),                             # 1 dark hide
    face_cell(hexc("342010"), hexc("ff3020"), hexc("100800")),   # 2 bull face
    gradient_cell(hexc("e8dcc0"), hexc("6b5d45")),               # 3 horn
    noise_cell(hexc("2a1f14"), 0.1),                             # 4 horn tip, hooves
    stripes_cell(hexc("2a1a10"), hexc("4a3020")),                # 5 leather
    gradient_cell(hexc("ffe27a"), hexc("a0741c")),               # 6 nose ring
    noise_cell(hexc("6a3020"), 0.2),                             # 7 chest
    None, None, None, None, None, None, None, None,
])

atlas("guardian_geryon", [
    face_cell(hexc("e0b090"), hexc("3a6aa0"), hexc("8a4a40")),   # 0 the face of a just man
    noise_cell(hexc("5a3a1a"), 0.2),                             # 1 hair
    pattern_cell(hexc("2a5a4a"), [hexc("c83a2a"), hexc("e8c040"), hexc("40a0c0"), hexc("e8e0d0")]),  # 2 painted hide
    noise_cell(hexc("c8b890"), 0.1),                             # 3 belly
    noise_cell(hexc("6a4a2a"), 0.3),                             # 4 hairy paws
    noise_cell(hexc("1a1010"), 0.1),                             # 5 claws
    stripes_cell(hexc("1a0f1a"), hexc("3a2a3a")),                # 6 carapace
    gradient_cell(hexc("c02020"), hexc("200000")),               # 7 stinger
    None, None, None, None, None, None, None, None,
])

atlas("guardian_vulcan", [
    noise_cell(hexc("1c1512"), 0.15),                            # 0 soot-black skin
    stripes_cell(hexc("1c1512"), hexc("ff6a1a")),                # 1 ember-veined arms
    face_cell(hexc("241a16"), hexc("ffb020"), hexc("100804")),   # 2 face, eyes of fire
    stripes_cell(hexc("3a2412"), hexc("5a3a1e")),                # 3 leather apron
    gradient_cell(hexc("ffd040"), hexc("c02010")),               # 4 beard of sparks
    noise_cell(hexc("3a3a40"), 0.2),                             # 5 iron
    noise_cell(hexc("4a2a14"), 0.2),                             # 6 hammer handle
    gradient_cell(hexc("fff0a0"), hexc("ff4000")),               # 7 the forge-heart
    None, None, None, None, None, None, None, None,
])

# ------------------------------------------------------------------------------------ the Blood Heart HUD
# 9x9 sprites the client draws over the vanilla health bar (BloodHud swaps minecraft:hud/heart/<name> for
# hellcraft:hud/heart/<name>). "O" is the container's rim, "i" its hollow; the fill sprites paint the inside and a
# drop of blood that has run off the point.

HEART = [
    ".OO...OO.",
    "OiiO.OiiO",
    "OiiiOiiiO",
    "OiiiiiiiO",
    ".OiiiiiO.",
    "..OiiiO..",
    "...OiO...",
    "....O....",
    ".........",
]
# light from the upper left, dark blood pooling low and right
FILL_SHADE = [
    ".........",
    ".hh...ll.",
    ".hll.llm.",
    ".lllmmmd.",
    "..lmmmd..",
    "...mdd...",
    "....d....",
    ".........",
    "....q....",   # the drop that has run off the point
]
HUD = os.path.join(os.path.dirname(__file__), "..", "versions", "26.4", "src", "main", "resources", "assets", "hellcraft",
                   "textures", "gui", "sprites", "hud", "heart")


def heart_sprite(path, colours, half=False, rim=None, crown=None):
    """colours: shade letter -> hex for the fill, or None for a container (rim/hollow from `rim`)."""
    pixels = []
    for y in range(9):
        row = []
        for x in range(9):
            c = (0, 0, 0, 0)
            if rim is not None:
                cell = HEART[y][x]
                if cell == "O":
                    c = hexc(rim[0])
                elif cell == "i":
                    c = hexc(rim[1])
                if crown and y == 0 and x == 4:
                    c = hexc(crown)
            else:
                cell = FILL_SHADE[y][x]
                if cell != "." and not (half and x > 4):
                    c = hexc(colours[cell])
            row.append(c)
        pixels.append(row)
    png(path, pixels)


BLEED = {"h": "ff5a5a", "l": "c8141e", "m": "9a0a14", "d": "5c040c", "q": "7a0610"}
BLEED_FLASH = {"h": "ffd0d0", "l": "ff7a7a", "m": "e04a4a", "d": "a02a2a", "q": "c04040"}
DAMNED = {"h": "ff8a2a", "l": "7a0a0a", "m": "4a0406", "d": "240204", "q": "3a0204"}          # hardcore: ember-lit black blood
DAMNED_FLASH = {"h": "ffd09a", "l": "c04a3a", "m": "8a2a2a", "d": "5a1a1a", "q": "6a2020"}
for name, shade in (("full", BLEED), ("full_blinking", BLEED_FLASH), ("hardcore_full", DAMNED), ("hardcore_full_blinking", DAMNED_FLASH)):
    heart_sprite(os.path.join(HUD, name + ".png"), shade)
    heart_sprite(os.path.join(HUD, name.replace("full", "half") + ".png"), shade, half=True)
heart_sprite(os.path.join(HUD, "container.png"), None, rim=("1a0306", "2e0a0e"))
heart_sprite(os.path.join(HUD, "container_blinking.png"), None, rim=("e8c8c8", "2e0a0e"))
heart_sprite(os.path.join(HUD, "container_hardcore.png"), None, rim=("0c0102", "1e0406"), crown="d8d0c0")
heart_sprite(os.path.join(HUD, "container_hardcore_blinking.png"), None, rim=("e8c8c8", "1e0406"), crown="ffffff")

# The Seven P's: each rank re-rims the containers (hud/heart/rank_<n>), bronze on the first terrace to white on the
# last (the colours match Prestige.Terrace); the purified wear a point of light on top.
RANK_RIMS = ["8c5a2b", "a8743a", "c0913f", "d4af37", "e8c75a", "f4e08a", "ffffff"]
for rank, rim in enumerate(RANK_RIMS, start=1):
    crown = "fffbe0" if rank == 7 else None
    base = os.path.join(HUD, "rank_%d" % rank)
    heart_sprite(os.path.join(base, "container.png"), None, rim=(rim, "2e0a0e"), crown=crown)
    heart_sprite(os.path.join(base, "container_blinking.png"), None, rim=("ffffff", "2e0a0e"), crown=crown)
    heart_sprite(os.path.join(base, "container_hardcore.png"), None, rim=(rim, "1e0406"), crown=crown or "d8d0c0")
    heart_sprite(os.path.join(base, "container_hardcore_blinking.png"), None, rim=("ffffff", "1e0406"), crown=crown or "ffffff")

# ------------------------------------------------------------------------------------ blocks
# The Slag Sea's cooling crust (block/slag_crust_<stage>): dark plates of cooled slag with seams between them that
# widen and glow as it cracks (stages 1-3), then molten slag (stage 4). The plates are a Voronoi pattern that wraps,
# so the texture tiles.

def slag_crust_textures():
    import random
    rnd = random.Random(1234)
    seeds = [(rnd.uniform(0, 16), rnd.uniform(0, 16)) for _ in range(7)]

    def nearest_two(x, y):
        ds = []
        for sx, sy in seeds:
            for ox in (-16, 0, 16):
                for oy in (-16, 0, 16):
                    ds.append(math.hypot(x + 0.5 - sx - ox, y + 0.5 - sy - oy))
        ds.sort()
        return ds[0], ds[1]

    grain = [[rnd.random() for _ in range(16)] for _ in range(16)]
    seam_width = [0.55, 0.9, 1.3, 1.8]
    seam_colour = [("4a1408", "6a2010"), ("8a2a0a", "c0400c"), ("d05010", "ff7a18"), ("ff8a20", "ffd040")]
    plate_colour = [("1e1614", "2e2420", "3a2c26"), ("241816", "34261f", "40302a"), ("2c1a14", "3e281e", "4c3226"),
                    ("3a1e12", "50301c", "603a22")]
    for stage in range(4):
        pixels = []
        for y in range(16):
            row = []
            for x in range(16):
                d1, d2 = nearest_two(x, y)
                g = grain[y][x]
                if d2 - d1 < seam_width[stage]:
                    hot = 1.0 - (d2 - d1) / seam_width[stage]
                    c = hexc(seam_colour[stage][1] if hot > 0.5 else seam_colour[stage][0])
                else:
                    shade_i = 0 if g < 0.35 else 1 if g < 0.8 else 2
                    # the plates' raised middles are a touch lighter
                    if d1 < 1.2 and shade_i < 2:
                        shade_i += 1
                    c = hexc(plate_colour[stage][shade_i])
                row.append(c)
            pixels.append(row)
        png(os.path.join(OUT, "block", "slag_crust_%d.png" % stage), pixels)
    # molten: swirls of orange and yellow with a few dark rafts of crust
    pixels = []
    for y in range(16):
        row = []
        for x in range(16):
            d1, d2 = nearest_two(x, y)
            v = math.sin((x + 2 * math.sin(y * 0.7)) * 0.8) + math.cos((y + 2 * math.sin(x * 0.6)) * 0.7) + grain[y][x] * 0.6
            if d1 < 0.9 and grain[y][x] > 0.75:
                c = hexc("3a2216")
            elif v > 1.2:
                c = hexc("ffe060")
            elif v > 0.3:
                c = hexc("ffa020")
            elif v > -0.6:
                c = hexc("f06a10")
            else:
                c = hexc("c03a08")
            row.append(c)
        pixels.append(row)
    png(os.path.join(OUT, "block", "slag_crust_4.png"), pixels)


slag_crust_textures()


# The Wood of the Suicides' thorns (block/thorns_<k>, a cross model): crooked black stems that fork as they climb,
# each spined with thorns, a few tips wet with blood; the rest transparent. Two tangles, so the undergrowth varies.

def thorns_textures():
    import random
    dark, mid, light, thorn, blood, wet = (hexc(c) for c in ("1a100c", "3a2820", "5e4636", "a89880", "7a0e14", "d02c34"))
    for k in range(2):
        rnd = random.Random(77 + k)
        grid = [[None] * 16 for _ in range(16)]

        def put(x, y, c, over=False):
            if 0 <= x < 16 and 0 <= y < 16 and (over or grid[y][x] is None):
                grid[y][x] = c

        def stem(x, y, length, lean, depth=0):
            fx = float(x)
            for i in range(length):
                yy = y - i
                xx = int(round(fx))
                put(xx, yy, (light if i % 4 == 1 else mid) if depth == 0 else mid, True)
                if i < 3 and depth == 0:
                    put(xx + 1, yy, dark)  # the woody base is thicker
                if i > 1 and rnd.random() < 0.45:  # a thorn, pointing out and up
                    side = rnd.choice((-1, 1))
                    put(xx + side, yy - 1, thorn)
                if depth < 2 and i > 2 and length - i > 3 and rnd.random() < 0.22:  # a fork
                    stem(xx, yy - 1, max(3, (length - i) // 2 + rnd.randint(0, 2)), rnd.choice((-0.6, 0.6)), depth + 1)
                fx += lean + rnd.uniform(-0.45, 0.45)
                fx = min(15.0, max(0.0, fx))
            tip_x = int(round(fx))
            tip_y = y - length
            if rnd.random() < 0.3:
                put(tip_x, tip_y, wet, True)
                put(tip_x, tip_y + 1, blood, True)
            else:
                put(tip_x, tip_y, thorn, True)

        for base_x, length, lean in ((2, 13, 0.35), (7, 15, -0.15), (13, 12, -0.4), (5, 9, 0.5), (10, 11, 0.2), (15, 7, -0.6)):
            stem(base_x + rnd.randint(-1, 1), 15, length + rnd.randint(-1, 1), lean)
        pixels = [[c if c is not None else (0, 0, 0, 0) for c in row] for row in grid]
        png(os.path.join(OUT, "block", "thorns_%d.png" % k), pixels)


thorns_textures()


# ------------------------------------------------------------------------------------ Blood Ore (3.7)
# block/blood_ore and block/deepslate_blood_ore: the rock (stone's speckled grey, or deepslate's dark streaks) with
# five clusters of crystallised blood: a near-black rim, deep red, bright red and a pale glint on top.

def blood_ore_textures():
    rnd = random.Random(7731)

    def rock(deep):
        if deep:
            shades = ["3a3a3e", "45454a", "505055", "5c5c62"]
            band = [rnd.uniform(-0.6, 0.6) for _ in range(16)]
            return [[hexc(shades[max(0, min(3, int((rnd.random() * 0.7 + 0.15 + band[y] * 0.5) * 4)))]) for x in range(16)]
                    for y in range(16)]
        shades = ["6a6a6a", "767676", "7f7f7f", "8b8b8b", "959595"]
        return [[hexc(shades[min(4, int(rnd.random() ** 1.3 * 5))]) for x in range(16)] for y in range(16)]

    # each cluster: (left, top, shape rows), "o" rim, "r" deep red, "R" bright, "w" glint
    clusters = [
        (1, 1, [" oo ", "oRro", "orro", " oo "]),
        (9, 2, [" ooo", "oRwr", "orro", " oo "]),
        (3, 8, ["oo  ", "oRo ", "orro", " oo "]),
        (10, 9, [" oo ", "oRRo", "owro", "orr ", " oo "]),
        (6, 5, [" o ", "oRo", " o "]),
    ]
    colour = {"o": "3a050a", "r": "8e0c16", "R": "d01c28", "w": "ff8a8a"}
    for name, deep in (("blood_ore", False), ("deepslate_blood_ore", True)):
        pixels = rock(deep)
        for left, top, rows in clusters:
            for dy, row in enumerate(rows):
                for dx, ch in enumerate(row):
                    if ch != " ":
                        pixels[(top + dy) % 16][(left + dx) % 16] = hexc(colour[ch])
        png(os.path.join(OUT, "block", name + ".png"), pixels)


blood_ore_textures()


# ------------------------------------------------------------------------------------ Hoarded gold (terrain redesign)
# Greed's heaps are the game's own gold and raw gold blocks with faint cracks drawn over them, and the cracks run on from
# block to block: client/render/block/HoardCracks picks, for every face, the tile whose ports (the middle of each edge)
# match the edges a crack crosses there (each edge of the world's block grid is cracked or not by a hash of where it
# is), turned and mirrored at random. So every port on a tile sits at the middle of an edge, two pixels wide, and
# these are the tiles: block/hoard_crack_<ports>_<variant>, ports from L (left), T (top), R (right), B (bottom).
HOARD_TILES = ("none", "L", "LT", "LR", "LTR", "LTRB")


def hoard_crack_textures():
    core, deep, lip = (74, 46, 12, 175), (96, 30, 16, 160), (255, 236, 170, 45)
    ports = {"L": (0.0, 7.5), "T": (7.5, 0.0), "R": (15.0, 7.5), "B": (7.5, 15.0)}
    inward = {"L": (1, 0), "T": (0, 1), "R": (-1, 0), "B": (0, -1)}
    for tile in HOARD_TILES:
        for variant in range(2):
            rnd = random.Random("hoard:%s:%d" % (tile, variant))
            pixels = [[(0, 0, 0, 0) for _ in range(16)] for _ in range(16)]
            cracked = set()

            def curve(x0, y0, x1, y1, bend, fade):
                # a quadratic curve bowed to one side, sampled finely; a kink now and then; thinning out at a dead end
                mx, my = (x0 + x1) / 2, (y0 + y1) / 2
                dx, dy = x1 - x0, y1 - y0
                n = max(1e-6, math.hypot(dx, dy))
                cx, cy = mx - dy / n * bend, my + dx / n * bend
                kink = 0.0
                for k in range(80):
                    t = k / 79
                    if rnd.random() < 0.04:
                        kink = rnd.choice((-0.6, 0.6))
                    x = (1 - t) ** 2 * x0 + 2 * (1 - t) * t * cx + t * t * x1 + kink * (dy / n) * (0.2 < t < 0.8)
                    y = (1 - t) ** 2 * y0 + 2 * (1 - t) * t * cy + t * t * y1 - kink * (dx / n) * (0.2 < t < 0.8)
                    ix, iy = min(15, max(0, int(x))), min(15, max(0, int(y)))
                    if fade and t > 0.85 and rnd.random() < 0.6:
                        continue
                    cracked.add((ix, iy))

            if tile == "none":
                if variant == 1:
                    x, y = rnd.uniform(4, 8), rnd.uniform(4, 8)
                    curve(x, y, x + rnd.uniform(3, 5), y + rnd.uniform(-3, 3), rnd.uniform(-2, 2), True)
            elif len(tile) == 1:
                # a crack in from one edge, bending as it goes and dying away well inside
                px, py = ports[tile]
                ix, iy = inward[tile]
                side = rnd.choice((-1, 1))
                ex = px + ix * rnd.uniform(8, 12) + iy * side * rnd.uniform(2, 5)
                ey = py + iy * rnd.uniform(8, 12) + ix * side * rnd.uniform(2, 5)
                curve(px, py, ex, ey, side * rnd.uniform(1.5, 3.5), True)
            else:
                # every port's crack runs to one meeting point, somewhere off the middle
                jx, jy = rnd.uniform(4, 11), rnd.uniform(4, 11)
                for p in tile:
                    px, py = ports[p]
                    curve(px, py, jx, jy, rnd.uniform(-3.5, 3.5), False)
            for p in tile if tile != "none" else ():
                # the mouth: both middle pixels of the edge, so a neighbour's crack meets it whichever way it's turned
                px, py = ports[p]
                for m in (7, 8):
                    cracked.add((int(px), m) if p in "LR" else (m, int(py)))
            for x, y in cracked:
                pixels[y][x] = deep if rnd.random() < 0.12 else core
            for x, y in cracked:
                if (x - 1, y - 1) not in cracked and x > 0 and y > 0 and pixels[y - 1][x - 1][3] == 0:
                    pixels[y - 1][x - 1] = lip
            png(os.path.join(OUT, "block", "hoard_crack_%s_%d.png" % (tile.lower(), variant)), pixels)


hoard_crack_textures()


# The 3.7 blocks with uses (HellBlocks, block/BlockUses): the Vigil Brazier's iron bowl and its coals (dead, and burning
# with soul fire), the Brimstone Vent's blackstone with its sulphur-crusted mouth, Malebolge's Snare (a net of dark red
# cord, the rest transparent) and the Bell of Judgement's bronze with a band of blood.
def use_block_textures():
    rnd = random.Random(3707)

    def noise_fill(shades, power=1.0):
        return [[hexc(shades[min(len(shades) - 1, int(rnd.random() ** power * len(shades)))]) for x in range(16)] for y in range(16)]

    # the brazier's side: dark iron plates, riveted, a lighter rim along the top
    side = noise_fill(["2c2c30", "34343a", "3c3c42"], 1.2)
    for x in range(16):
        side[0][x] = hexc("6a6a72")
        side[1][x] = hexc("4a4a52")
        side[15][x] = hexc("1c1c20")
    for x in (2, 7, 13):
        for y in range(2, 15):
            side[y][x] = hexc("222226")
    for x, y in ((4, 4), (10, 4), (4, 11), (10, 11)):
        side[y][x] = hexc("7a7a84")
        side[y + 1][x] = hexc("1c1c20")
    png(os.path.join(OUT, "block", "vigil_brazier_side.png"), side)
    # its coals: cold and grey, or alight with blue soul fire
    for name, glow in (("vigil_brazier_top", False), ("vigil_brazier_top_lit", True)):
        top = noise_fill(["141416", "1e1e22", "28282c"], 1.0)
        for y in range(16):
            for x in range(16):
                if x in (0, 15) or y in (0, 15):
                    top[y][x] = hexc("5a5a62")
                elif rnd.random() < (0.22 if glow else 0.08):
                    top[y][x] = hexc(rnd.choice(["3ad8e8", "72f0ff", "1aa6c0"]) if glow else rnd.choice(["3a3a3e", "4a4a50"]))
        png(os.path.join(OUT, "block", name + ".png"), top)

    # the vent: blackstone, its mouth a glowing slot crusted with sulphur
    vside = noise_fill(["1a171c", "221e25", "2a252e", "332d38"], 1.3)
    for _ in range(9):
        x, y = rnd.randrange(16), rnd.randrange(16)
        for k in range(rnd.randint(2, 4)):
            vside[(y + k) % 16][(x + (k // 2)) % 16] = hexc(rnd.choice(["b8a020", "d8c040", "8a7a18"]))
    png(os.path.join(OUT, "block", "brimstone_vent_side.png"), vside)
    vtop = noise_fill(["1a171c", "221e25", "2a252e", "332d38"], 1.3)
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if d < 2.2:
                vtop[y][x] = hexc("ffd040" if d < 1.2 else "f08a1a")
            elif d < 3.4:
                vtop[y][x] = hexc("3a0e08")
            elif d < 5.2 and rnd.random() < 0.6:
                vtop[y][x] = hexc(rnd.choice(["c8b030", "e0cc50", "9a8820"]))
    png(os.path.join(OUT, "block", "brimstone_vent_top.png"), vtop)

    # the snare: a diamond net of cord, knotted where the cords cross
    net = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                net[y][x] = hexc(rnd.choice(["5a0c10", "6e1218", "48080c"]))
            if (x + y) % 6 == 0 and (x - y) % 6 == 0:
                net[y][x] = hexc("2a0406")
    png(os.path.join(OUT, "block", "snare.png"), net)

    # the bell: bronze, lit from the left, a band of blood round its waist
    bell = []
    for y in range(16):
        row = []
        for x in range(16):
            shade = ["5a3a10", "7a5418", "9a7020", "b88a30", "d0a848", "e8c868", "b88a30", "8a6018"][min(7, x // 2)]
            c = hexc(shade)
            if 6 <= y <= 8:
                c = hexc(["5a0a0e", "7a1016", "9a1a20"][min(2, max(0, (x - 2) // 5))])
            if y in (0, 15):
                c = hexc("4a300c")
            row.append(c)
        bell.append(row)
    png(os.path.join(OUT, "block", "judgement_bell.png"), bell)


use_block_textures()

# The title screen's logo (gui/title/hellcraft.png, drawn by client/title/HellTitle in place of vanilla's logo): HELLCRAFT
# in heavy letters cut as with a broad nib (tops rising to the left), chiselled from blackened stone with lava in its
# cracks, the heat rising toward the feet; a short obsidian extrusion below, molten drips from it, a black cut round it
# all (hellcraft.png), and flames rising behind the letters (hellcraft_flames.png: LOGO_FRAMES frames stacked downward,
# looping; HellTitle.LOGO_FRAMES must match). Two texels to a GUI pixel: each is 512x128 a frame and is drawn 256x64.

LOGO_FRAMES = 16


def title_logo():
    import numpy as np
    from PIL import Image, ImageDraw

    K = 2                      # texels per GUI pixel
    W, H = 256 * K, 64 * K     # one frame
    SS = 4                     # supersampling of the letter shapes
    S = 7.0                    # stroke, GUI px
    SX, SY = 1.08, 1.1         # the glyphs are drawn in a 30-high box, then stretched
    GAP, TOP, DEPTH = 3.5, 16.0, 4
    WORD = "HELLCRAFT"

    def stem(x0, x1, y0=0.0, y1=30.0, nib=2.0):
        return [(x0, y0 - nib), (x1, y0), (x1, y1 + nib * 0.5), (x0, y1 - nib * 0.5)]

    def rect(x0, y0, x1, y1):
        return [(x0, y0), (x1, y0), (x1, y1), (x0, y1)]

    def arm(x1, y0, y1, rise=1.0):
        """A horizontal stroke out of the stem, its end lifted like the stems' tops."""
        return [(S - 1, y0), (x1, y0 - rise), (x1, y1 - rise), (S - 1, y1)]

    # each glyph: width, polygons unioned, polygons cut out
    glyphs = {
        "H": (23, [stem(0, S), stem(23 - S, 23), rect(S - 1, 12, 23 - S + 1, 18)], []),
        "E": (21, [stem(0, S), arm(21, 0, 7, 2), arm(17, 12, 18), [(S - 1, 23), (21, 22), (21, 31.5), (S - 1, 30)]], []),
        "L": (20, [stem(0, S), [(S - 1, 23), (20, 22), (20, 31.5), (S - 1, 30)]], []),
        "C": (21, [[(6, -1), (21, -2.5), (21, 6), (S + 1, 7), (S, 8), (S, 22), (S + 1, 23), (21, 23), (21, 31.5), (6, 31),
                    (0, 25), (0, 5)]], []),
        "R": (22, [stem(0, S), [(S - 1, 0), (16, -1), (22, 4), (22, 13), (17.5, 17.5), (22, 30.5), (14.5, 31.5), (11, 19),
                                (S - 1, 19)]],
              [[(S, 6.5), (14, 6.5), (15, 8), (15, 11), (14, 12.5), (S, 12.5)]]),
        "A": (23, [[(5, -0.5), (18, -2.5), (23, 4), (23, 30.5), (23 - S, 31.5), (23 - S, 21), (S, 21), (S, 31), (0, 30),
                    (0, 6)]],
              [[(S, 7.5), (S + 1, 6.5), (23 - S - 1, 6.5), (23 - S, 7.5), (23 - S, 14.5), (S, 14.5)]]),
        "F": (20, [stem(0, S), arm(20, 0, 7, 2), arm(16, 12, 18)], []),
        "T": (23, [[(0, -0.5), (23, -3), (23, 6), (0, 7.5)], stem(8, 8 + S, 6, 30, 0)], []),
    }

    def rgb(s):
        return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], np.float32)

    def lerp(a, b, t):
        t = np.clip(t, 0, 1)[..., None]
        return a * (1 - t) + b * t

    def shift(a, dx, dy):
        out = np.zeros_like(a)
        h, w = a.shape
        out[max(0, dy):min(h, h + dy), max(0, dx):min(w, w + dx)] = a[max(0, -dy):min(h, h - dy), max(0, -dx):min(w, w - dx)]
        return out

    def blur(a, r):
        out = a.astype(np.float32)
        for axis in (0, 1):
            out = sum(np.roll(out, k, axis=axis) for k in range(-r, r + 1)) / (2 * r + 1)
        return out

    def value_noise(w, h, cell, seed, period_y=None):
        """Smooth value noise; repeats every period_y rows (a multiple of cell) if given."""
        rng = np.random.default_rng(seed)
        gw = w // cell + 2
        gh = period_y // cell if period_y else h // cell + 2
        grid = rng.random((gh, gw)).astype(np.float32)
        ys_, xs_ = np.mgrid[0:h, 0:w].astype(np.float32)
        gx, gy = xs_ / cell, ys_ / cell
        x0, y0 = np.floor(gx).astype(int), np.floor(gy).astype(int)
        fx, fy = gx - x0, gy - y0
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)

        def g(yy, xx):
            return grid[yy % gh, np.minimum(xx, gw - 1)]
        top_ = g(y0, x0) * (1 - fx) + g(y0, x0 + 1) * fx
        bottom_ = g(y0 + 1, x0) * (1 - fx) + g(y0 + 1, x0 + 1) * fx
        return top_ * (1 - fy) + bottom_ * fy

    def fbm(w, h, cell, seed, octaves, period_y=None):
        total, amp, norm = 0, 1.0, 0
        for o in range(octaves):
            total = total + amp * value_noise(w, h, max(1, cell >> o), seed + o, period_y)
            norm += amp
            amp *= 0.5
        return total / norm

    def cracks(w, h, cell, seed):
        """Distance to the nearest boundary between Voronoi cells: 0 along the cracks."""
        rng = np.random.default_rng(seed)
        gw, gh = w // cell + 3, h // cell + 3
        pts = ((np.stack(np.mgrid[0:gh, 0:gw], -1)[..., ::-1] + rng.random((gh, gw, 2))) * cell - cell).reshape(-1, 2)
        ys_, xs_ = np.mgrid[0:h, 0:w]
        d1 = np.full((h, w), 1e9, np.float32)
        d2 = d1.copy()
        for px_, py_ in pts:
            d = np.hypot(xs_ - px_, ys_ - py_)
            d2 = np.minimum(d2, np.maximum(d1, d))
            d1 = np.minimum(d1, d)
        return d2 - d1

    # ---- the letters ----
    total = sum(glyphs[c][0] * SX for c in WORD) + GAP * (len(WORD) - 1)
    x = 128 - total / 2 - DEPTH / 2
    solid = np.zeros((H, W), bool)
    f = K * SS
    for c in WORD:
        w, polys, cuts = glyphs[c]
        big = Image.new("L", (W * SS, H * SS), 0)
        draw = ImageDraw.Draw(big)
        for fill, shapes in ((255, polys), (0, cuts)):
            for p in shapes:
                draw.polygon([((x + px * SX) * f, (TOP + py * SY) * f) for px, py in p], fill=fill)
        solid |= np.asarray(big.resize((W, H), Image.BOX)) > 127
        x += w * SX + GAP

    ys, xs = np.mgrid[0:H, 0:W]
    top, bot = TOP * K, (TOP + 30 * SY) * K
    tv = (ys - top) / (bot - top)  # 0 at the letters' tops, 1 at their feet
    base = np.zeros((H, W, 4), np.float32)

    # the extrusion: obsidian, straight down and a little right, its lower lip catching the fire
    ext = np.zeros((H, W), bool)
    ext_depth = np.zeros((H, W), np.float32)
    for d in range(DEPTH * K, 0, -1):
        m = shift(solid, d // 3, d) & ~solid
        ext |= m
        ext_depth[m] = d
    ecol = lerp(rgb("3a0a10"), rgb("120306"), ext_depth / (DEPTH * K))
    ecol[ext & ~shift(ext | solid, 0, -1)] = rgb("7a1a0c")
    ecol *= 0.8 + 0.4 * fbm(W, H, 6, 41, 3)[..., None]
    body = solid | ext

    # the black cut, two texels round everything
    grow = body.copy()
    grow = grow | shift(grow, 1, 0) | shift(grow, -1, 0) | shift(grow, 0, 1) | shift(grow, 0, -1)
    grow = grow | shift(grow, 1, 0) | shift(grow, -1, 0) | shift(grow, 0, 1) | shift(grow, 0, -1)
    outline = grow & ~body

    # a faint ember glow behind, so it stands off the panorama
    glow = blur(blur(body.astype(np.float32), 4), 4)
    base[..., :3] = lerp(rgb("ff5010"), rgb("a01008"), 1 - np.clip(glow * 2, 0, 1))
    base[..., 3] = np.clip(glow * 1.4, 0, 1) ** 1.5 * 80
    base[outline] = [8, 1, 2, 255]
    base[ext, :3] = ecol[ext]
    base[ext, 3] = 255

    # the face: a chiselled bevel from the distance inside, lit from above by the flames
    B = 3
    dist = np.zeros((H, W), np.float32)
    cur = solid.copy()
    for k in range(B + 1):
        dist[cur] += 1
        nxt = cur & shift(cur, 1, 0) & shift(cur, -1, 0) & shift(cur, 0, 1) & shift(cur, 0, -1)
        if k % 2:
            nxt &= shift(cur, 1, 1) & shift(cur, -1, -1) & shift(cur, 1, -1) & shift(cur, -1, 1)
        cur = nxt
    gy, gx = np.gradient(blur(dist, 1))
    lit = (0.45 * gx + 0.89 * gy) / (np.hypot(gx, gy) + 1e-6)  # 1 where the facet faces up and left
    bevel = solid & (dist <= B)
    flat = solid & ~bevel
    noise = fbm(W, H, 8, 7, 3)
    grain = fbm(W, H, 2, 9, 2)[..., None]

    face = lerp(rgb("2e1012"), rgb("3e1210"), tv * 1.3)
    face = np.where((tv > 0.6)[..., None], lerp(rgb("3a1010"), rgb("b8340c"), (tv - 0.6) / 0.4), face)
    face *= (0.8 + 0.35 * noise[..., None]) * (0.9 + 0.2 * grain)
    hi = lerp(rgb("5a1a0e"), rgb("ffb84a"), np.clip(lit, 0, 1) ** 1.1)
    lo = lerp(rgb("4a140c"), rgb("120305"), np.clip(-lit, 0, 1) ** 0.8)
    bev = np.where((lit >= 0)[..., None], hi, lo)
    bev = np.where(((tv > 0.7) & (lit < 0))[..., None], lerp(bev, rgb("ff7a18"), (tv - 0.7) / 0.3 * 0.8), bev)
    bev *= 0.88 + 0.24 * grain
    col = np.where(bevel[..., None], bev, face)
    rim = solid & (dist <= 1) & (lit > 0.3)
    col[rim] = np.minimum(255, col[rim] * 1.25 + 20)

    # lava in the cracks, few and dim at the top, wide and white-hot at the foot
    cr = cracks(W, H, 15, 13)
    heat = np.clip(tv * 1.1 + 0.15 * noise, 0, 1)
    lava = lerp(rgb("8a1a08"), rgb("ff7a1a"), heat * 1.6)
    lava = np.where((heat > 0.6)[..., None], lerp(rgb("ff7a1a"), rgb("ffe080"), (heat - 0.6) / 0.4), lava)
    crack = flat & (cr < 0.55 + 0.75 * tv) & (dist >= B + 1)
    col[crack] = lava[crack]
    near = flat & ~crack & (cr < 1.2 + 1.2 * tv)
    col[near] = col[near] * 0.6 + lava[near] * 0.35
    base[solid, :3] = col[solid]
    base[solid, 3] = 255

    # molten drips from the extrusion's lower lip
    rng = np.random.default_rng(666)
    drips = []
    for x in range(W):
        rows = np.where(body[:, x])[0]
        if len(rows) and ext[rows.max(), x] and rng.random() < 0.06 and (not drips or x - drips[-1][0] > 7):
            drips.append((x, rows.max(), int(rng.integers(4, 15))))
    for x, yb, length in drips:
        for k in range(1, length + 1):
            if yb + k < H:
                base[yb + k, x:x + (2 if k < length - 1 else 1), :3] = lerp(rgb("ff9a20"), rgb("a01808"), np.array(k / length))
                base[yb + k, x:x + (2 if k < length - 1 else 1), 3] = 255
        for xx in range(x - 1, x + 3):
            for yy in (yb + length, yb + length + 1):
                if 0 <= xx < W and yy < H:
                    hot = xx in (x, x + 1) and yy == yb + length
                    base[yy, xx] = list(rgb("ffcc50" if hot else "b02010")) + [255]
        for yy in range(yb + 1, min(H, yb + length + 3)):
            for xx in (x - 1, x + 2):
                if 0 <= xx < W and base[yy, xx, 3] < 255:
                    base[yy, xx] = [8, 1, 2, 255]

    # ---- the flames: drawn behind the rest, rising from the letters' tops, looping over the frames ----
    has = body.any(axis=0)
    surf = np.where(has, np.argmax(body, axis=0), H).astype(np.float32)
    surf = np.minimum(surf, np.convolve(np.pad(surf, 3, mode="edge"), np.ones(7) / 7, mode="valid") + 2)
    height = surf[None, :] - ys                      # texels above the nearest letter below
    reach = (22 + 14 * fbm(W, 1, 10, 3, 3)[0]) * np.where(has & (surf < bot), 1.0, 0.0) + 1e-3
    period = 128                                       # rows before the scrolling noise repeats
    coarse = fbm(W, period, 16, 21, 3, period_y=period)
    fine = fbm(W, period, 4, 31, 2, period_y=period)
    palette = [(0.22, "6a0a04", 150), (0.36, "b81c06", 220), (0.52, "f05a0c", 255), (0.7, "ffa020", 255),
               (0.86, "ffe070", 255)]
    frames = []
    for n in range(LOGO_FRAMES):
        step = n * period // LOGO_FRAMES
        nc = np.take_along_axis(coarse, (ys + period - step) % period, axis=0)
        nf = np.take_along_axis(fine, (ys + 2 * (period - step)) % period, axis=0)
        inten = 1.15 - np.clip(height / reach[None, :], 0, 2) * 1.25 + (nc - 0.5) * 1.1 + (nf - 0.5) * 0.5
        inten = np.where(height < 0, 0, inten + np.where(height < 3, 0.25, 0))
        fire = np.zeros((H, W, 4), np.float32)
        for threshold, c, a in palette:
            fire[inten > threshold] = list(rgb(c)) + [a]
        # sparks rising out of the flames, each back where it began after one loop
        srng = np.random.default_rng(99)
        span = int(top) + 4
        for s in range(26):
            sx, sy, speed = srng.integers(0, W), srng.integers(0, H), int(srng.integers(1, 3))
            yy = int((sy - n * speed * span / LOGO_FRAMES) % span)
            xx = int(sx + 2 * math.sin(n / LOGO_FRAMES * 2 * math.pi * speed + s))
            if 0 <= xx < W and not body[yy, xx]:
                fire[yy, xx] = [255, 210, 110, 255] if yy > top * 0.4 else [255, 120, 40, 230]
        frames.append(fire)
    title = os.path.join(OUT, "gui", "title")
    Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(title, "hellcraft.png"))
    Image.fromarray(np.concatenate(frames, 0).astype(np.uint8), "RGBA").save(os.path.join(title, "hellcraft_flames.png"))


title_logo()


def mod_icon():
    """The mod lists' icon (fabric.mod.json "icon"; Mod Menu and launchers show it): the Inferno seen from above its rim,
    nine terraces stepping down from grey Limbo through the red circles to the ice of Cocytus and Lucifer's glowing pit,
    embers rising. Drawn at 32x32 and scaled 4x, so it stays crisp at the small sizes mod lists draw it."""
    N, S = 32, 4
    px = [[(0, 0, 0, 0)] * N for _ in range(N)]
    # terrace tops (lit, shaded), outer to inner
    tops = [((118, 108, 96), (84, 76, 70)), ((128, 84, 66), (92, 58, 48)), ((116, 70, 46), (82, 48, 34)),
            ((136, 58, 38), (96, 40, 28)), ((150, 46, 28), (104, 30, 20)), ((126, 34, 26), (88, 22, 20)),
            ((168, 42, 22), (118, 28, 16)), ((110, 26, 24), (74, 16, 18)), ((150, 170, 186), (104, 120, 140))]
    cliff = [(54, 38, 36), (60, 30, 26), (52, 26, 22), (64, 24, 18), (56, 18, 16), (46, 14, 14), (60, 16, 12), (40, 10, 12)]

    def inside(x, y, cx, cy, rx, ry):
        return ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1

    # each circle's rim an ellipse, smaller and lower than the one above; the near rims hide the near walls
    levels = [(16, 15.5 + 0.95 * k, 15.2 - 1.45 * k, (15.2 - 1.45 * k) * 0.72) for k in range(9)]
    for y in range(N):
        for x in range(N):
            col = None
            for k, (lx, ly, rx, ry) in enumerate(levels):
                if not inside(x, y, lx, ly, rx, ry):
                    break
                if k == 8 or not inside(x, y, lx, ly + 0.3, rx - 1.3, ry - 0.75):  # on circle k's terrace
                    t = (y + 0.5 - ly) / ry
                    light, shade = tops[k]
                    col = shade if t > 0.35 else light
                    if t < -0.55 and k < 8:
                        col = tuple(min(255, int(v * 1.15)) for v in light)
                    if k == 8:
                        d = math.hypot(x + 0.5 - lx, (y + 0.5 - ly) / 0.6)
                        col = (255, 196, 80) if d < 1.6 else (226, 92, 34) if d < 2.6 else col
                    break
                col = cliff[k]  # in circle k's hole: its far wall, until the next terrace begins
            if col is not None:
                px[y][x] = col + (255,)
    solid = [[px[y][x][3] > 0 for x in range(N)] for y in range(N)]
    for y in range(N):
        for x in range(N):
            if not solid[y][x] and any(0 <= x + a < N and 0 <= y + b < N and solid[y + b][x + a]
                                       for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[y][x] = (20, 4, 4, 255)
    for x, y, col in ((9, 3, (255, 200, 90)), (13, 1, (244, 120, 40)), (19, 2, (255, 214, 110)), (23, 4, (244, 120, 40)),
                      (16, 0, (210, 70, 30)), (5, 7, (210, 70, 30)), (27, 6, (255, 200, 90))):
        if px[y][x][3] == 0:
            px[y][x] = col + (255,)
    png(os.path.join(OUT, "..", "icon.png"), [[px[y // S][x // S] for x in range(N * S)] for y in range(N * S)])


mod_icon()


# ------------------------------------------------------------------------------------ spawn eggs
# One egg per Hellcraft creature that can be brought out by hand (entity/SpawnEggs.java, gen_models.py SPAWN_EGGS): the vanilla
# egg's outline, its shell in the creature's colour lit from the upper left, and spots in its second colour, scattered the
# same way every run (seeded by name).

SPAWN_EGGS = {
    # name: (shell, spots, outline)
    "hoarder": ("d4a020", "6a4a10", "3a2808"),
    "lovers": ("e0a0d0", "8a2a6a", "4a1038"),
    "glutton": ("6a7a30", "3a2a10", "222a10"),
    "wrathful": ("8a1a10", "2a0a08", "2a0606"),
    "harpy": ("7a6a5a", "c8b898", "2e2620"),
    "centaur": ("8a5a30", "3a2410", "2a1808"),
    "heretic": ("c05a18", "ffd060", "4a1a06"),
    "mimic": ("8a6a3a", "3a2a1a", "2a1e10"),
    "thief": ("2a3a2a", "6aa040", "101810"),
    "malebranche": ("2a1010", "c02020", "0e0404"),
    "cyclops": ("6a6a6a", "e09030", "262626"),
}

EGG = [
    "................",
    "......####......",
    ".....######.....",
    "....########....",
    "....########....",
    "...##########...",
    "...##########...",
    "...##########...",
    "..############..",
    "..############..",
    "..############..",
    "..############..",
    "...##########...",
    "...##########...",
    "....########....",
    "......####......",
]


def spawn_egg(name, shell, spots, outline):
    import random
    rng = random.Random("egg:" + name)
    base, spot, edge = hexc(shell), hexc(spots), hexc(outline)
    inside = [[EGG[y][x] == "#" for x in range(16)] for y in range(16)]
    border = [[inside[y][x] and any(not (0 <= x + a < 16 and 0 <= y + b < 16) or not inside[y + b][x + a]
                                    for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))) for x in range(16)] for y in range(16)]
    # spots: a few blobs of one to three pixels, kept off the outline
    spotted = set()
    for _ in range(7):
        for _ in range(20):
            x, y = rng.randrange(3, 13), rng.randrange(2, 15)
            if inside[y][x] and not border[y][x] and (x, y) not in spotted:
                break
        spotted.add((x, y))
        for a, b in ((1, 0), (0, 1)):
            if rng.random() < 0.55 and inside[y + b][x + a] and not border[y + b][x + a]:
                spotted.add((x + a, y + b))
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            if not inside[y][x]:
                row.append((0, 0, 0, 0))
            elif border[y][x]:
                row.append(edge)
            else:
                # lit from the upper left: lighter there, darker toward the lower right
                light = 1.18 - 0.045 * (x - 3) - 0.03 * (y - 2)
                c = spot if (x, y) in spotted else base
                row.append(tuple(max(0, min(255, int(v * light))) for v in c[:3]) + (255,))
        px.append(row)
    # the shine
    for x, y in ((5, 3), (4, 4), (4, 5)):
        px[y][x] = tuple(min(255, int(v * 0.5 + 128)) for v in px[y][x][:3]) + (255,)
    png(os.path.join(OUT, "item", name + "_spawn_egg.png"), px)


for _egg, (_shell, _spots, _outline) in SPAWN_EGGS.items():
    spawn_egg(_egg, _shell, _spots, _outline)


# A plain white texture for Hellcraft's coloured world effects drawn through the entity layer while a shader pack is on
# (client/render/FxQuads): the layer tints its texture by each vertex's colour.
png(os.path.join(OUT, "misc", "fx_white.png"), [[(255, 255, 255, 255)] * 16 for _ in range(16)])

if __name__ == "__main__":
    print("Wrote textures to", os.path.normpath(OUT))
