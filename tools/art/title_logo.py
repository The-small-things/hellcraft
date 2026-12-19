"""The title screen's logo (client/title/HellTitle): HELLCRAFT with each letter one circle of Hell, in its own shape.

H Limbo (two columns of the Noble Castle, mist drifting past), E Lust (a reed bent by the gale, gusts for arms, hearts
blown round it), L Gluttony (bloated mud under a rain cloud), L Greed (stacks of coins, glinting), C Wrath (a black wave of
the Styx, the wrathful's hands clawing out of it), R Heresy (a burning tomb with a cross carved in it), A Violence (two
crossed swords bound by blood, drops falling), F Fraud (a two-headed serpent, tongues flicking), T Treachery (jagged ice,
icicles, snow). Two texels to a GUI pixel; FR frames of 512x128 stacked downward in three layers drawn back to front:
hellcraft_back.png (fire, bubbles), hellcraft.png (the letters; Wrath and Fraud move) and hellcraft_front.png (mist,
hearts, rain, glints, snow, the fire in the tomb, the falling blood). HellTitle.LOGO_FRAMES must equal FR.
Run by tools/gen_textures.py; deterministic.
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw


def shift(a, dx, dy, fill=False):
    out = np.full_like(a, fill)
    h, w = a.shape
    ys = slice(max(0, dy), min(h, h + dy)); yd = slice(max(0, -dy), min(h, h - dy))
    xs = slice(max(0, dx), min(w, w + dx)); xd = slice(max(0, -dx), min(w, w - dx))
    out[ys, xs] = a[yd, xd]
    return out


def inner_distance(mask, limit):
    """Chessboard-ish distance to the outside, capped at limit (octagonal by alternating erosions)."""
    d = np.zeros(mask.shape, np.float32)
    cur = mask.copy()
    for k in range(limit):
        d[cur] += 1
        n4 = cur & shift(cur, 1, 0) & shift(cur, -1, 0) & shift(cur, 0, 1) & shift(cur, 0, -1)
        if k % 2 == 1:
            n4 &= shift(cur, 1, 1) & shift(cur, -1, -1) & shift(cur, 1, -1) & shift(cur, -1, 1)
        cur = n4
    return d


def blur(a, r):
    out = a.astype(np.float32)
    for axis in (0, 1):
        acc = np.zeros_like(out)
        for k in range(-r, r + 1):
            acc += np.roll(out, k, axis=axis)
        out = acc / (2 * r + 1)
    return out


def value_noise(w, h, cell, seed, period_y=None):
    """Smooth value noise; tiles vertically every period_y pixels if given (period_y a multiple of cell)."""
    rng = np.random.default_rng(seed)
    gw = w // cell + 2
    gh = (period_y // cell) if period_y else h // cell + 2
    grid = rng.random((gh, gw)).astype(np.float32)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    gx, gy = xs / cell, ys / cell
    x0, y0 = np.floor(gx).astype(int), np.floor(gy).astype(int)
    fx, fy = gx - x0, gy - y0
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
    def g(yy, xx):
        return grid[yy % gh, np.minimum(xx, gw - 1)]
    a = g(y0, x0) * (1 - fx) + g(y0, x0 + 1) * fx
    b = g(y0 + 1, x0) * (1 - fx) + g(y0 + 1, x0 + 1) * fx
    return a * (1 - fy) + b * fy


def fbm(w, h, cell, seed, octaves=3, period_y=None):
    tot, amp, norm = 0, 1.0, 0
    for o in range(octaves):
        c = max(1, cell >> o)
        p = period_y if period_y else None
        tot = tot + amp * value_noise(w, h, c, seed + o, p)
        norm += amp
        amp *= 0.5
    return tot / norm


def worley_edges(w, h, cell, seed):
    """How near each pixel is to a boundary between Voronoi cells (0 on a boundary): the cracks in the stone."""
    rng = np.random.default_rng(seed)
    gw, gh = w // cell + 3, h // cell + 3
    pts = (np.stack(np.mgrid[0:gh, 0:gw], -1)[..., ::-1] + rng.random((gh, gw, 2))) * cell - cell
    pts = pts.reshape(-1, 2)
    ys, xs = np.mgrid[0:h, 0:w]
    best1 = np.full((h, w), 1e9, np.float32); best2 = best1.copy()
    for px_, py_ in pts:
        dd = np.hypot(xs - px_, ys - py_)
        nb2 = np.minimum(best2, np.maximum(best1, dd))
        best1 = np.minimum(best1, dd)
        best2 = nb2
    return best2 - best1


def lerp(a, b, t):
    t = np.clip(t, 0, 1)[..., None]
    return np.asarray(a, np.float32) * (1 - t) + np.asarray(b, np.float32) * t


def hexc(s):
    return [int(s[i:i + 2], 16) for i in (0, 2, 4)]


K, W, H, SS, FR = 2, 512, 128, 4, 16
SX, SY, TOP, DEPTH = 1.0, 1.1, 16.0, 4
WIDTHS = [25, 23, 22, 22, 24, 23, 25, 23, 25]   # GUI px per letter box
GAPS = 2.6


def rgb(s):
    return np.array(hexc(s), np.float32)


class Pen:
    """Draws in a letter's own frame (GUI px, 30 high) onto supersampled canvases."""

    def __init__(self, x0):
        self.x0 = x0
        self.f = K * SS
        self.shape = Image.new("L", (W * SS, H * SS), 0)
        self.detail = Image.new("L", (W * SS, H * SS), 0)
        self.hole = Image.new("L", (W * SS, H * SS), 0)
        self.red = Image.new("L", (W * SS, H * SS), 0)
        self.alt = Image.new("L", (W * SS, H * SS), 0)
        self.d = {"shape": ImageDraw.Draw(self.shape), "detail": ImageDraw.Draw(self.detail), "hole": ImageDraw.Draw(self.hole),
                  "red": ImageDraw.Draw(self.red), "alt": ImageDraw.Draw(self.alt)}

    def P(self, x, y):
        return ((self.x0 + x * SX) * self.f, (TOP + y * SY) * self.f)

    def poly(self, pts, fill=255, on="shape"):
        self.d[on].polygon([self.P(*p) for p in pts], fill=fill)

    def rect(self, x0, y0, x1, y1, fill=255, on="shape"):
        self.poly([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], fill, on)

    def ellipse(self, cx, cy, rx, ry, fill=255, on="shape", outline=None, width=0):
        a, b = self.P(cx - rx, cy - ry), self.P(cx + rx, cy + ry)
        self.d[on].ellipse([a, b], fill=fill, outline=outline, width=int(width * self.f))

    def line(self, pts, width, fill=255, on="shape"):
        pp = [self.P(*p) for p in pts]
        wd = int(width * self.f)
        self.d[on].line(pp, fill=fill, width=wd, joint="curve")
        for p in pp:
            self.d[on].ellipse([p[0] - wd / 2, p[1] - wd / 2, p[0] + wd / 2, p[1] + wd / 2], fill=fill)

    def arc(self, cx, cy, r, a0, a1, width, fill=255, on="shape", steps=40):
        pts = [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * t / steps)),
                cy + r * math.sin(math.radians(a0 + (a1 - a0) * t / steps))) for t in range(steps + 1)]
        self.line(pts, width, fill, on)


S = 7.0


def limbo(p):  # H: two classical columns joined by a lintel (the Noble Castle)
    for x in (0, 25 - 8):
        p.rect(x - 0.5, 0, x + 8.5, 3)            # abacus
        p.rect(x + 0.3, 3, x + 7.7, 4.6)          # echinus
        p.rect(x + 1.2, 4.6, x + 6.8, 25.6)       # shaft
        p.rect(x + 0.3, 25.6, x + 7.7, 27.6)      # base
        p.rect(x - 0.5, 27.6, x + 8.5, 30)        # plinth
        for k in range(4):                         # fluting
            fx = x + 2.2 + k * 1.2
            p.line([(fx, 5.4), (fx, 24.8)], 0.4, on="detail")
        p.line([(x - 0.5, 3), (x + 8.5, 3)], 0.4, on="detail")
        p.line([(x - 0.5, 27.6), (x + 8.5, 27.6)], 0.4, on="detail")
    p.rect(7, 11.5, 18, 17.5)                      # entablature
    p.line([(7, 13), (18, 13)], 0.4, on="detail")
    for k in range(4):                             # triglyphs
        p.line([(8.5 + k * 2.7, 13.6), (8.5 + k * 2.7, 17)], 0.5, on="detail")


def lust(p):  # E: the stem bows like a reed in the gale; the arms are gusts, curling away at their tips
    p.poly([(0, -1), (S, 0), (S - 1, 15), (S, 30), (0, 31), (1, 15)])
    p.line([(S - 1, 3), (13, 2.6), (17.5, 3.4)], 6)
    p.arc(18.2, 0.4, 3.2, 90, -170, 2.4)
    p.line([(S - 1, 15), (12, 15.2), (15.5, 14.6)], 5.2)
    p.line([(S - 1, 27), (13, 27.4), (17.5, 26.6)], 6)
    p.arc(18.2, 29.6, 3.2, -90, 170, 2.4)


def gluttony(p):  # L: bloated, sagging mud, a fat puddle at its foot
    for cy, rx in ((2.5, 3.6), (7, 4.3), (12, 3.8), (17, 4.6), (22, 4.2)):
        p.ellipse(4, cy, rx, 3.4)
    p.rect(0.2, 2, 8.2, 26)
    p.ellipse(10, 26.3, 11, 4.4)
    p.ellipse(18.5, 27.2, 4, 3.2)
    for x, h in ((3, 4), (9, 6), (15, 3.5), (20, 5)):  # sagging lobes
        p.ellipse(x, 30 + h / 2 - 1, 1.6, h / 2)


def greed(p):  # L: a tall stack of coins seen side-on, small stacks along the foot, one coin on its edge
    rng = np.random.default_rng(4)

    def coin(cx, cy, half, thick=2.0):
        p.rect(cx - half, cy - thick / 2, cx + half, cy + thick / 2)
        p.ellipse(cx - half, cy, 0.6, thick / 2)
        p.ellipse(cx + half, cy, 0.6, thick / 2)
        p.line([(cx - half - 0.4, cy + thick / 2), (cx + half + 0.4, cy + thick / 2)], 0.55, on="detail")
        for k in range(int(half * 2 / 1.1)):
            x = cx - half + 0.6 + k * 1.1
            p.line([(x, cy - thick / 2 + 0.5), (x, cy + thick / 2 - 0.4)], 0.25, on="red")

    for k in range(14):
        coin(4.2 + (0.9 if k % 2 else -0.6) * rng.uniform(0.4, 1.0), 29 - k * 2.1, 3.6)
    p.ellipse(4.2, 0.6, 4.0, 1.3)                      # the top coin's face
    p.ellipse(4.2, 0.6, 2.4, 0.7, fill=0, on="detail", outline=255, width=0.3)
    for x, n in ((11.0, 4), (16.0, 2), (20.6, 1)):
        for k in range(n):
            coin(x + (0.5 if k % 2 else -0.4), 29 - k * 2.1, 2.0)
    p.ellipse(20.6, 24.4, 2.6, 2.6)                    # a coin on its edge
    p.ellipse(20.6, 24.4, 1.5, 1.5, fill=0, on="detail", outline=255, width=0.4)

def wrath(p):  # C: a black wave of the Styx breaking over itself, the wrathful clawing out of it
    p.arc(12.5, 15.5, 9.5, 55, 300, 7)
    p.poly([(14, 0.5), (20, 0), (24, 3), (23.5, 7.5), (21, 9), (20, 6), (17, 5)])
    p.ellipse(21.5, 4.2, 2.6, 2.6)
    p.arc(19.6, 4.8, 3.6, 190, 380, 0.9, on="detail")
    p.ellipse(21.5, 26.5, 1.8, 1.6)

    def hand(x0, y0, ang, length=6.5, flip=1, ph=0.0):
        """A forearm rising out of the water, the hand open and grasping: palm, four fingers, a thumb."""
        t = 2 * math.pi * (PHASE[0] + ph)
        ang += 9 * math.sin(t)                       # the arm sways
        length += 0.9 * math.sin(t + 1.3)            # rises and sinks
        grip = 0.5 + 0.5 * math.sin(t * 2 + 0.5)     # clutching, then opening
        a = math.radians(ang)
        ux, uy = math.cos(a), math.sin(a)
        nx, ny = -uy * flip, ux * flip

        z = 1.4

        def at(f, s_):  # f along the arm from the wrist, s_ across it
            return (wx + (ux * f + nx * s_) * z, wy + (uy * f + ny * s_) * z)
        wx, wy = x0 + ux * length, y0 + uy * length
        for on in ("shape", "alt"):
            p.poly([(x0 + nx * 1.6, y0 + ny * 1.6), (wx + nx * 1.2, wy + ny * 1.2), (wx - nx * 1.2, wy - ny * 1.2),
                    (x0 - nx * 1.6, y0 - ny * 1.6)], on=on)                                   # forearm, narrowing to the wrist
            p.poly([at(0, -1.1), at(0.4, -1.6), at(2.8, -1.7), at(3.1, 1.6), at(0.4, 1.5), at(0, 1.1)], on=on)   # palm
            for k, (off, ln, bend) in enumerate(((-1.25, 2.3, 0.35), (-0.4, 2.7, 0.3), (0.45, 2.6, 0.25), (1.25, 2.0, 0.2))):
                base_ = at(2.8, off)
                bend = bend * 0.3 + grip * 1.1
                spread = off * (0.32 - 0.22 * grip)
                mid = (base_[0] + (ux + nx * spread) * ln * 0.6 * z, base_[1] + (uy + ny * spread) * ln * 0.6 * z)
                tip = (mid[0] + (ux * (1 - bend) - nx * bend * 0.5 + nx * spread) * ln * 0.5 * z,
                       mid[1] + (uy * (1 - bend) - ny * bend * 0.5 + ny * spread) * ln * 0.5 * z)
                p.line([base_, mid, tip], 0.8, on=on)                                    # fingers, crooked like claws
            th0 = at(0.8, 1.6)
            th1 = (th0[0] + (nx * 1.3 + ux * 1.0) * z, th0[1] + (ny * 1.3 + uy * 1.0) * z)
            th2 = (th1[0] + (ux * 1.0 - nx * 0.2) * z, th1[1] + (uy * 1.0 - ny * 0.2) * z)
            p.line([th0, th1, th2], 0.9, on=on)                                           # thumb

    hand(5.0, 9.0, 222, 4.4, 1, 0.0)
    hand(3.6, 19, 182, 4.2, -1, 0.45)

def heresy(p):  # R: a burning tomb: carved stone, a cross on it, fire inside and over it
    p.poly([(0, -2), (S, 0), (S, 31), (0, 30)])
    p.poly([(S - 1, 0), (16.5, -1), (22.5, 4), (22.5, 15), (18, 19), (23, 31), (15.5, 31), (11.5, 20), (S - 1, 20)])
    p.rect(S, 6, 15.5, 14, fill=0)
    p.rect(S, 6, 15.5, 14, on="hole")
    p.line([(3.5, 12), (3.5, 24)], 0.5, on="detail")           # a cross carved in the stem
    p.line([(1.5, 15.5), (5.5, 15.5)], 0.5, on="detail")


def violence(p):  # A: two bloody swords crossed, points down, bound by a band of blood
    def sword(tip, pommel):
        (x0, y0), (x1, y1) = tip, pommel
        dx, dy = x1 - x0, y1 - y0
        L_ = math.hypot(dx, dy)
        ux, uy = dx / L_, dy / L_
        nx, ny = -uy, ux
        g = 0.74                                            # where the crossguard sits
        gx, gy = x0 + dx * g, y0 + dy * g
        hw = 3.3
        tx, ty = x0 + ux * 1.5, y0 + uy * 1.5
        p.poly([(x0, y0), (tx + nx * hw * 0.8, ty + ny * hw * 0.8), (gx + nx * hw, gy + ny * hw), (gx - nx * hw, gy - ny * hw),
                (tx - nx * hw * 0.8, ty - ny * hw * 0.8)])           # blade
        p.line([(x0 + ux * 4, y0 + uy * 4), (gx - ux * 0.5, gy - uy * 0.5)], 0.7, on="detail")
        for on in ("shape", "alt"):
            p.line([(gx + nx * 5.4, gy + ny * 5.4), (gx - nx * 5.4, gy - ny * 5.4)], 2.2, on=on)  # guard
            p.line([(gx, gy), (x1, y1)], 2.0, on=on)                                             # grip
            p.ellipse(x1, y1, 1.9, 1.9, on=on)                                                   # pommel
        # blood running from the guard down the blade
        for t0, t1, off in ((0.73, 0.38, 0.8), (0.72, 0.52, -0.9), (0.7, 0.2, 0.1)):
            p.line([(x0 + dx * t0 + nx * off, y0 + dy * t0 + ny * off), (x0 + dx * t1 + nx * off * 0.5, y0 + dy * t1 + ny * off * 0.5)],
                   0.9, on="red")

    sword((1.5, 31.5), (17.5, -4.5))
    sword((23.5, 31.5), (7.5, -4.5))
    p.line([(4.5, 19.5), (12.5, 20.5), (20.5, 19.5)], 3.4)   # the band of blood
    p.line([(4.5, 19.5), (12.5, 20.5), (20.5, 19.5)], 3.4, on="red")
    for x, h in ((7, 3), (11, 5), (15, 2.5), (18.5, 4)):
        p.line([(x, 20.5), (x, 20.5 + h)], 1.2)
        p.line([(x, 20.5), (x, 20.5 + h)], 1.2, on="red")
        p.ellipse(x, 20.5 + h, 0.9, 0.9)
        p.ellipse(x, 20.5 + h, 0.9, 0.9, on="red")

def fraud(p):  # F: a two-headed serpent, the two faces of deceit
    t = PHASE[0] * 2 * math.pi
    sway = lambda y: 0.9 * math.sin(t + y * 0.25)           # the body ripples upward
    body = [(4 + sway(y) * min(1, (31.5 - y) / 6), y) for y in (31.5, 26, 20, 13, 6.5)]
    body = [(body[0][0], 31.5), (body[1][0] - 1.4, 26), (body[2][0] + 0.6, 20), (body[3][0] - 1.2, 13), (body[4][0] + 0.4, 6.5)]
    top_dy = 0.8 * math.sin(t)
    mid_dy = 0.8 * math.sin(t + 2.2)
    body += [(6.5 + sway(2) * 0.4, 2.4 + top_dy * 0.5), (11, 1.4 + top_dy)]
    p.line(body, 6.2)
    p.ellipse(4, 31.6, 2.2, 1.4)
    p.line([(body[3][0] + 0.8, 15.5), (9.5, 15.2 + mid_dy)], 5)

    def head(x0, y0, size, flick, reach=4.2):
        s_ = size
        p.poly([(x0, y0 - 2.6 * s_), (x0 + 5.5 * s_, y0 - 3.1 * s_), (x0 + 9 * s_, y0 - 0.4 * s_), (x0 + 5.8 * s_, y0 + 2.8 * s_),
                (x0, y0 + 2.6 * s_)])
        ex, ey = x0 + 5.2 * s_, y0 - 1.1 * s_
        p.ellipse(ex, ey, 1.0 * s_, 0.8 * s_, on="red")                 # a glowing eye
        p.line([(x0 + 8 * s_, y0 + 0.6 * s_), (x0 + 3 * s_, y0 + 1.6 * s_)], 0.35, on="detail")   # the mouth
        p.poly([(x0 + 6.6 * s_, y0 + 1.1 * s_), (x0 + 7.2 * s_, y0 + 3.0 * s_), (x0 + 7.7 * s_, y0 + 1.1 * s_)], on="shape")  # a fang
        p.poly([(x0 + 6.6 * s_, y0 + 1.1 * s_), (x0 + 7.2 * s_, y0 + 3.0 * s_), (x0 + 7.7 * s_, y0 + 1.1 * s_)], on="alt")
        # forked tongue
        tx = x0 + 9 * s_
        if flick > 0.05:
            ln = 1.0 + reach * flick
            fk = 1.7 * flick
            wob = 0.35 * math.sin(t * 6) * flick
            for on in ("shape", "red"):
                p.line([(tx - 0.5, y0 - 0.4 * s_), (tx + ln, y0 - 0.4 * s_ + wob)], 0.95, on=on)
                p.line([(tx + ln, y0 - 0.4 * s_ + wob), (tx + ln + fk, y0 - 0.4 * s_ + wob - fk)], 0.6, on=on)
                p.line([(tx + ln, y0 - 0.4 * s_ + wob), (tx + ln + fk, y0 - 0.4 * s_ + wob + fk)], 0.6, on=on)

    ph = PHASE[0]
    def tongue_out(start):
        """Out over two frames, held seven, back over two: 11 of the 16 frames out in all."""
        q = (ph - start) % 1.0 * FR
        if q < 2:
            return (q + 1) / 3
        if q < 9:
            return 1.0
        if q < 11:
            return (11 - q) / 3
        return 0.0
    flick_top = tongue_out(0.0)
    flick_mid = tongue_out(0.5)
    head(9.5, 2.2 + top_dy, 1.12, flick_top, 2.4)
    head(8.5, 15.3 + mid_dy, 0.9, flick_mid)

def treachery(p):  # T: jagged ice; crystals along the bar, the stem tapering to an icicle
    p.poly([(-1, 1), (2, -2.5), (4, 0.5), (7, -5), (10, -0.5), (12.5, -7), (15, -0.5), (18, -4.5), (21, 0.5), (23, -2),
            (26, 1.5), (25, 7.5), (16.5, 8.5), (16, 30), (12.5, 35), (9, 30), (8.5, 8.5), (0, 7.5)])
    for a, b in (((7, -5), (9.5, 6)), ((12.5, -7), (12.5, 8)), ((18, -4.5), (15.5, 6)), ((12.5, 9), (11.5, 30))):
        p.line([a, b], 0.35, on="detail")


PHASE = [0.0]

SHAPES = [limbo, lust, gluttony, greed, wrath, heresy, violence, fraud, treachery]


def build(nsel):
    total = sum(WIDTHS) + GAPS * 8
    x = 128 - total / 2 - DEPTH / 2
    lid = np.full((H, W), -1, np.int16)
    detail = np.zeros((H, W), bool)
    hole = np.zeros((H, W), bool)
    red = np.zeros((H, W), bool)
    alt = np.zeros((H, W), bool)
    boxes = []
    lx = np.zeros((H, W), np.float32)
    for i, fn in enumerate(SHAPES):
        p = Pen(x)
        fn(p)
        m = np.asarray(p.shape.resize((W, H), Image.BOX)) > 127
        lid[m & (lid < 0)] = i
        detail |= (np.asarray(p.detail.resize((W, H), Image.BOX)) > 70) & m
        hole |= np.asarray(p.hole.resize((W, H), Image.BOX)) > 127
        red |= (np.asarray(p.red.resize((W, H), Image.BOX)) > 110) & m
        alt |= (np.asarray(p.alt.resize((W, H), Image.BOX)) > 110) & m
        boxes.append((int(x * K), int((x + WIDTHS[i]) * K)))
        x += WIDTHS[i] + GAPS
    solid = lid >= 0
    ys, xs = np.mgrid[0:H, 0:W]
    top, bot = TOP * K, (TOP + 30 * SY) * K
    tv = np.clip((ys - top) / (bot - top), 0, 1)
    for i, (a, b) in enumerate(boxes):
        lx[:, a:b] = (xs[:, a:b] - a) / (b - a)
    noise = fbm(W, H, 8, 7, 3)
    grain = fbm(W, H, 2, 9, 2)
    fine = fbm(W, H, 2, 19, 1)
    colid = np.full(W, -1, np.int16)
    for i, (a, b) in enumerate(boxes):
        colid[max(0, a - 2):b + 4] = i

    base = np.zeros((H, W, 4), np.float32)
    ext = np.zeros((H, W), bool)
    ed = np.zeros((H, W), np.float32)
    eid = np.full((H, W), -1, np.int16)
    for d in range(DEPTH * K, 0, -1):
        m = shift(solid, d // 3, d) & ~solid & ~hole
        sid = shift(lid + 1, d // 3, d) - 1
        ext |= m
        ed[m] = d
        eid[m] = sid[m]
    body = solid | ext | hole
    grow = body.copy()
    for _ in range(2):
        grow = grow | shift(grow, 1, 0) | shift(grow, -1, 0) | shift(grow, 0, 1) | shift(grow, 0, -1)
    outline = grow & ~body

    # each circle: face top, face foot, bevel light, bevel dark, extrusion, glow
    C = [("c8c8c0", "8a8a84", "ffffff", "3a3a36", "4a4a46", "d8d8d0"),
         ("a04aa8", "4a1258", "ffb0ff", "1e0428", "2e0a3a", "f060f0"),
         ("7a5a3c", "3e2816", "b89a78", "160c06", "2a1a0c", "8aa030"),
         ("ffd050", "b07418", "fff8c8", "5a3006", "6a3a08", "ffc830"),
         ("2e5a50", "0a1c1a", "a0e0d0", "030a08", "0a1614", "40c0a0"),
         ("4a4040", "1e1818", "a09890", "0a0808", "1a1414", "ff5010"),
         ("c8ccd4", "6a7078", "ffffff", "1a1c20", "3a0a0c", "ff1020"),
         ("3a6a2a", "16300e", "a0d070", "061004", "0c1a08", "60d040"),
         ("e4f8ff", "7ab8e8", "ffffff", "245a8a", "1a3a5a", "90e0ff")]
    acc = np.zeros((H, W, 3), np.float32)
    for i, c in enumerate(C):
        acc += (lid == i)[..., None] * rgb(c[5])
    wsum = blur(blur(solid.astype(np.float32), 4), 4)
    gcol = np.stack([blur(blur(acc[..., k], 4), 4) for k in range(3)], -1) / (wsum[..., None] + 1e-6)
    base[..., :3] = gcol
    base[..., 3] = np.clip(wsum * 1.6, 0, 1) ** 1.4 * 110
    base[outline] = [8, 2, 3, 255]
    for i, c in enumerate(C):
        m = ext & (eid == i)
        base[m, :3] = lerp(rgb(c[4]), rgb(c[4]) * 0.4, ed / (DEPTH * K))[m]
        base[m, 3] = 255

    B = 3
    dist = inner_distance(solid, 10)
    gy, gx = np.gradient(blur(np.minimum(dist, B + 1), 1))
    lit = (0.45 * gx + 0.89 * gy) / (np.hypot(gx, gy) + 1e-6)
    bevel = solid & (dist <= B)
    flat = solid & ~bevel
    col = np.zeros((H, W, 3), np.float32)
    for i, c in enumerate(C):
        face = lerp(rgb(c[0]), rgb(c[1]), tv) * (0.86 + 0.24 * noise[..., None]) * (0.92 + 0.16 * grain[..., None])
        hi = lerp((rgb(c[0]) + rgb(c[3])) / 2, rgb(c[2]), np.clip(lit, 0, 1) ** 1.1)
        lo = lerp((rgb(c[1]) + rgb(c[3])) / 2, rgb(c[3]), np.clip(-lit, 0, 1) ** 0.8)
        m = lid == i
        col[m] = np.where(bevel[..., None], np.where((lit >= 0)[..., None], hi, lo), face)[m]
    L = lambda i: lid == i
    dark = detail & solid
    col[dark] *= 0.55

    # Limbo: marble veins, nothing but grey
    m = L(0) & flat
    vein = np.abs(np.sin(xs * 0.25 + ys * 0.6 + noise * 9)) < 0.07
    col[m & vein] *= 0.8
    # Lust: crying-obsidian tears, wind streaks
    m = L(1) & flat
    col[m & (fine > 0.84)] = rgb("c060ff")
    streak = np.sin((xs * 0.9 - ys * 0.3) * 0.5 + noise * 6) > 0.9
    col[m & streak] = col[m & streak] * 0.55 + rgb("ff90f0") * 0.45
    # Gluttony: blotches, green slime, wet shine
    m = L(2) & flat
    col[m & (noise < 0.42)] *= 0.7
    slime = m & (fine > 0.62)
    col[slime] = col[slime] * 0.35 + rgb("8aaa2a") * 0.65
    shine = m & (dist == 4) & (lit > 0)
    col[shine] = np.minimum(255, col[shine] * 1.4 + 30)
    # Greed: the reeded edges of the coins
    m = L(3)
    col[m & red] *= 0.72
    col[m & dark] = rgb("5a3008")
    rim = m & shift(dark, 0, -1) & ~dark
    col[rim] = np.minimum(255, col[rim] * 1.25 + 30)
    sheen = np.exp(-(((ys - 0.2 * xs) % 60) - 25) ** 2 / 20.0)
    col[m & flat] = np.minimum(255, col[m & flat] + (sheen[m & flat] * 60)[..., None])
    # Wrath: ripples; foam white along the crest
    m = L(4)
    rip = np.sin(ys * 1.0 + np.sin(xs * 0.3) * 2 + noise * 4) > 0.82
    col[m & flat & rip] = col[m & flat & rip] * 0.5 + rgb("6ab0a0") * 0.5
    foam = m & ((dark) | ((tv < 0.25) & (lx > 0.5) & bevel & (lit > -0.2)))
    col[foam] = rgb("e8fff8") * (0.85 + 0.15 * fine[foam, None])
    # Wrath: the wrathful's grey, drowned hands
    m = L(4) & alt
    col[m] = lerp(rgb("b8c4b0"), rgb("5a6a5a"), np.clip(-lit, 0, 1) * 0.9 + 0.1)[m] * (0.85 + 0.3 * grain[m, None])
    # Heresy: worn tomb stone, lava cracks low down; the open tomb burns inside
    m = L(5) & flat
    cr = worley_edges(W, H, 12, 13)
    crack = m & (cr < 0.8 * tv) & (dist >= 4)
    col[crack] = lerp(rgb("c03008"), rgb("ffd060"), tv)[crack]
    # Violence: bright steel blades, dark iron hilts, blood
    m = L(6)
    steel = m & ~alt & ~red
    sc = lerp(rgb("f0f4f8"), rgb("5a6068"), np.clip(0.45 - lit * 0.7 + (lx - 0.5) * 0.3, 0, 1))
    col[steel] = sc[steel] * (0.9 + 0.2 * grain[steel, None])
    col[m & dark & ~red & ~alt] = rgb("6a7280")
    hilt = m & alt
    col[hilt] = lerp(rgb("f0c050"), rgb("5a3008"), np.clip(0.5 - lit * 0.6, 0, 1))[hilt]
    bl = m & red
    col[bl] = lerp(rgb("e01820"), rgb("5a0208"), np.clip(0.4 - lit * 0.6, 0, 1))[bl]
    # Fraud: serpent scales, a pale belly, red eyes and tongue, white fangs
    m = L(7)
    scale = (np.sin(xs * 0.9 + ys * 0.9) > 0.55) | (np.sin(xs * 0.9 - ys * 0.9) > 0.55)
    col[m & flat & scale & ~red & ~alt] *= 0.6
    belly = m & bevel & (lit > 0.2) & ~red & ~alt
    col[belly] = lerp(rgb("8aa040"), rgb("e0e090"), lit)[belly]
    col[m & red] = rgb("ff3020")
    col[m & alt] = rgb("f8f0e0")
    # Treachery: white cracks, frost
    m = L(8) & flat
    cr = worley_edges(W, H, 10, 29)
    col[m & (cr < 0.45)] = rgb("ffffff")
    col[m & (fine > 0.8)] = np.minimum(255, col[m & (fine > 0.8)] + 30)

    base[solid, :3] = col[solid]
    base[solid, 3] = 255

    # hanging things
    rng = np.random.default_rng(666)
    lowest = np.where(body.any(0), H - 1 - np.argmax(body[::-1], 0), -1)

    def hang(x, y0, length, c0, c1, thick=2):
        for k in range(1, length + 1):
            if y0 + k < H:
                base[y0 + k, x:x + thick] = list(lerp(rgb(c0), rgb(c1), np.array(k / length))) + [255]
        for xx in range(x - 1, x + thick + 1):
            for yy in (y0 + length, y0 + length + 1):
                if 0 <= xx < W and yy < H:
                    base[yy, xx] = list(rgb(c1)) + [255]
        for yy in range(y0 + 1, min(H, y0 + length + 3)):
            for xx in (x - 1, x + thick):
                if 0 <= xx < W and base[yy, xx, 3] < 255:
                    base[yy, xx] = [8, 2, 3, 255]

    def icicle(x, y0, length, wdt):
        for k in range(0, length + 2):
            half = wdt * (1 - k / length) + 1
            for xx in range(int(x - half) - 1, int(x + half) + 2):
                if 0 <= xx < W and y0 + k < H and base[y0 + k, xx, 3] < 255:
                    base[y0 + k, xx] = [10, 20, 40, 255]
        for k in range(1, length + 1):
            half = wdt * (1 - k / length)
            for xx in range(int(x - half), int(x + half) + 1):
                if 0 <= xx < W and y0 + k < H:
                    base[y0 + k, xx] = list(lerp(rgb("ffffff"), rgb("7ac0f0"), np.array(k / length + (0.3 if xx > x else 0)))) + [255]

    last = -99
    vdrips = []
    for x in range(W):
        i = colid[x]
        if lowest[x] < 0 or i < 0 or not body[lowest[x], x] or x - last < 6:
            continue
        rng = np.random.default_rng(1000 + x)   # each column decides alone, so moving letters can't reshuffle the rest
        y0, r = lowest[x], rng.random()
        if i == 2 and r < 0.15:
            hang(x, y0, int(rng.integers(2, 9)), "7a5a3c", "3e2816", 1 + int(rng.integers(0, 2))); last = x
        elif i == 6 and r < 0.3:
            ln_ = int(rng.integers(4, 14))
            hang(x, y0, ln_, "d0141c", "6a0208"); last = x
            vdrips.append((x, y0 + ln_ + 1, int(rng.integers(0, FR))))
        elif i == 7 and r < 0.14:
            hang(x, y0, int(rng.integers(4, 14)), "1a1a22", "050508"); last = x
    # icicles under the ice bar
    rng = np.random.default_rng(77)
    bar = boxes[8]
    for x in range(bar[0] + 2, bar[1] - 2, 5):
        if not (bar[0] + 15 < x < bar[0] + 36):
            ycol = np.where(solid[:, x] & (lid[:, x] == 8))[0]
            if len(ycol):
                icicle(x, ycol.max() + 1, int(rng.integers(4, 13)), 2.0)

    # ---- moving things ----
    back, front = [], []
    has = body.any(0)
    surf = np.where(has, np.argmax(body, 0), H).astype(np.float32)
    height = surf[None] - ys
    period = 128
    coarse = fbm(W, period, 16, 21, 3, period_y=period)
    finer = fbm(W, period, 4, 31, 2, period_y=period)
    pal = [(0.22, "6a0a04", 150), (0.36, "b81c06", 220), (0.52, "f05a0c", 255), (0.7, "ffa020", 255), (0.86, "ffe070", 255)]
    fire_cols = np.isin(colid, [5])
    srng = np.random.default_rng(42)
    a2, b2 = boxes[2]
    cloud_y = int(top) - 14
    rain = [(int(srng.integers(a2 + 2, b2 - 2)), int(srng.integers(0, 40))) for _ in range(12)]
    snow = [(int(srng.integers(boxes[8][0] - 8, boxes[8][1] + 8)), int(srng.integers(0, H)), float(srng.random())) for _ in range(26)]
    bubbles = [(int(srng.integers(boxes[4][0] + 2, boxes[4][1] - 2)), int(srng.integers(0, 32)), int(srng.integers(1, 3))) for _ in range(8)]
    glints = [(int(srng.integers(*boxes[3])), int(srng.integers(int(top), int(bot)))) for _ in range(8)]
    HEART = [".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."]
    hole_px = np.argwhere(hole)
    for n in [nsel]:
        bk = np.zeros((H, W, 4), np.float32)
        fr = np.zeros((H, W, 4), np.float32)
        step = n * period // FR
        nc = np.take_along_axis(coarse, (ys + period - step) % period, axis=0)
        nf = np.take_along_axis(finer, (ys + 2 * (period - step)) % period, axis=0)
        inten = 1.15 - np.clip(height / 30.0, 0, 2) * 1.25 + (nc - .5) * 1.1 + (nf - .5) * .5
        inten = np.where((height < 0) | ~(fire_cols & has)[None], 0, inten + np.where(height < 3, .25, 0))
        for thr, c, a in pal:
            bk[inten > thr] = list(rgb(c)) + [a]
        # fire inside the open tomb
        hin = 1.0 - (ys - top) / 24 + (nc - .5) * 1.2 + (nf - .5) * .6
        for thr, c, a in [(-9, "6a0a04", 255)] + pal:
            mm = hole & (hin > thr)
            fr[mm] = list(rgb(c)) + [255]
        # Limbo: mist drifting across the columns
        a0, a1 = boxes[0]
        for k in range(5):
            cx = a0 - 12 + (k * 13 + n * 64 // FR) % 64
            cy = int(top + 6 + k * 11) % int(bot)
            for dxw in range(-10, 11):
                for dyw in (-1, 0, 1):
                    xx, yy = cx + dxw, cy + dyw
                    if a0 - 8 <= xx < a1 + 8:
                        al = 90 * (1 - abs(dxw) / 11) * (1 - abs(dyw) / 2)
                        fr[yy, xx] = [220, 220, 215, max(fr[yy, xx, 3], al)]
        # Lust: hearts blown round the E
        a0, a1 = boxes[1]
        cxm, cym = (a0 + a1) / 2, (top + bot) / 2
        for k in range(4):
            ang = 2 * math.pi * (n / FR + k / 4)
            hx = int(cxm + math.cos(ang) * (a1 - a0) * 0.75) - 3
            hy = int(cym + math.sin(ang) * (bot - top) * 0.62) - 2
            for r_, row in enumerate(HEART):
                for c_, v in enumerate(row):
                    if v == "#":
                        fr[hy + r_, hx + c_] = [255, 90, 170, 255]
            for r_ in range(-1, 7):
                for c_ in range(-1, 8):
                    inside = 0 <= r_ < 6 and 0 <= c_ < 7 and HEART[r_][c_] == "#"
                    if not inside and fr[hy + r_, hx + c_, 3] == 0:
                        near = any(0 <= r_ + dr < 6 and 0 <= c_ + dc < 7 and HEART[r_ + dr][c_ + dc] == "#"
                                   for dr, dc in ((0, 1), (0, -1), (1, 0), (-1, 0)))
                        if near:
                            fr[hy + r_, hx + c_] = [40, 0, 20, 220]
        # Gluttony: a dark rain cloud over the L, rain falling from it
        for k, (ox, r_) in enumerate(((a2 + 6, 6), (a2 + 16, 8), (a2 + 28, 7), (a2 + 38, 5))):
            d = np.hypot(xs - ox - math.sin(2 * math.pi * n / FR + k) * 0.8, (ys - cloud_y) * 1.5)
            mm = d < r_
            fr[mm] = np.where((d < r_ - 1.5)[mm][:, None], [70, 70, 78, 240], [30, 30, 36, 240])
        for x0, y0 in rain:
            yy0 = cloud_y + 4 + (y0 + n * 48 // FR) % 48
            for t in range(4):
                yy = yy0 - t
                if yy > cloud_y + 3:
                    fr[yy, x0] = [140, 165, 190, 190 - 40 * t]
        # Greed: glints
        for k, (gx_, gy_) in enumerate(glints):
            ph = (n + k * 2) % FR
            if ph < 3 and solid[gy_, gx_]:
                r_ = 3 - ph
                for d in range(-r_, r_ + 1):
                    for xx, yy in ((gx_ + d, gy_), (gx_, gy_ + d)):
                        fr[yy, xx] = [255, 255, 230, 255 - 50 * abs(d)]
        # Wrath: bubbles rising off the wave
        for x0, y0, sp in bubbles:
            yy = int(top) - 4 - (y0 + n * 32 * sp // FR) % 32
            xx = x0 + int(round(math.sin((n / FR) * 2 * math.pi * sp + x0)))
            for dx_, dy_, cc in ((0, 0, "9ae0c8"), (1, 0, "3a8068"), (0, 1, "3a8068"), (1, 1, "1a4a3a")):
                bk[yy + dy_, xx + dx_] = list(rgb(cc)) + [230]
        # Treachery: snow
        for x0, y0, ph in snow:
            yy = (y0 + n * 128 // FR) % 128
            xx = x0 + int(round(2 * math.sin(2 * math.pi * (n / FR + ph))))
            if 0 <= xx < W:
                fr[yy, xx] = [240, 250, 255, 230]
        # Violence: drops swell at each drip's tip, let go and fall
        for x0, yt, off in vdrips:
            q = (n + off) % FR
            if q < 8:
                r_ = 1 + q // 3
                for yy in range(yt, yt + r_ + 2):
                    for xx in range(x0 - (r_ > 1), x0 + 2 + (r_ > 1)):
                        if 0 <= yy < H and 0 <= xx < W:
                            fr[yy, xx] = list(rgb("c0101a" if yy < yt + r_ else "6a0208")) + [255]
            else:
                yy0 = int(yt + 3 + (q - 8) ** 2 * 0.35 + (q - 8) * 0.9)
                for yy in range(yy0, yy0 + 4):
                    for xx in (x0 - (yy - yy0 in (1, 2)), x0, x0 + 1, x0 + 1 + (yy - yy0 in (1, 2))):
                        if 0 <= yy < H:
                            fr[yy, xx] = list(rgb("ff3a40" if yy == yy0 else "b00c16" if yy < yy0 + 3 else "6a0208")) + [255]
                if 0 <= yy0 - 1 < H:
                    fr[yy0 - 1, x0] = list(rgb("ff6060")) + [200]
        back.append(bk)
        front.append(fr)
    return base, back, front


def write(out_dir):
    bases, back, front = [], [], []
    for n in range(FR):
        PHASE[0] = n / FR
        b_, bk_, fr_ = build(n)
        bases.append(b_)
        back += bk_
        front += fr_
    u8 = lambda a: np.clip(a, 0, 255).astype(np.uint8)
    for name, frames in (("hellcraft", bases), ("hellcraft_back", back), ("hellcraft_front", front)):
        Image.fromarray(u8(np.concatenate(frames))).save(os.path.join(out_dir, name + ".png"))


if __name__ == "__main__":
    write(os.path.join(os.path.dirname(__file__), "..", "..", "versions", "26.4", "src", "main", "resources", "assets",
                       "hellcraft", "textures", "gui", "title"))
