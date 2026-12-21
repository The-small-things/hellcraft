#!/usr/bin/env python3
"""LabPBR maps for Hellcraft's own art, for shader packs (Iris) that read them.

Run from the repo root after gen_textures.py and gen_bosses.py (it reads their PNGs):  python3 tools/gen_pbr.py

For every block, item, armour and entity texture `<name>.png` it writes `<name>_n.png` and `<name>_s.png` beside it, the
format Iris loads by itself for any texture (atlas sprites and entity textures alike) and LabPBR 1.3 packs (Complementary,
BSL, Bliss, SEUS PTGI, ...) read. Packs without PBR ignore them; without a shader pack the game never looks at them.

  _n  R,G normal (DirectX: green points down the texture), B ambient occlusion (255 none), A height (255 the top)
  _s  R perceptual smoothness, G F0 (0-229 dielectric, 230 iron, 231 gold, 255 the albedo as a metal's colour),
      B porosity (0-64) or subsurface scattering (65-255), A emission (0-254; 255 none)

The maps come from the art itself: height from brightness, materials from each pixel's colour within a texture's profile
(PROFILES, matched by path). A creature's emission follows its _glow texture, so what glows in the game glows under a
pack too. Deterministic: re-running leaves git clean. The generated files are never edited by hand.
"""
import colorsys
import fnmatch
import os

import numpy as np
from PIL import Image

TEXTURES = os.path.join(os.path.dirname(__file__), "..", "versions", "26.4", "src", "main", "resources", "assets",
                        "hellcraft", "textures")
FOLDERS = ("block", "item", "entity")
SKIP = ("*_n.png", "*_s.png", "*_glow.png", "*spawn_egg.png", "misc/*", "gui/*")

# path (under textures/, glob) -> profile; the first match wins
PROFILES = [
    ("block/slag_crust_*", "hot_rock"),
    ("block/brimstone_vent_*", "hot_rock"),
    ("block/vigil_brazier_top_lit.png", "brazier_lit"),
    ("block/vigil_brazier_*", "iron"),
    ("block/judgement_bell.png", "gold"),
    ("block/hoard_crack_*", "gold"),
    ("block/*blood_ore.png", "blood_ore"),
    ("block/thorns_*", "plant"),
    ("block/snare.png", "plant"),
    ("item/infernal_blood_*", "infernal"),
    ("item/blood_vial.png", "blood"),
    ("item/warding_censer.png", "candle"),
    ("item/blood_heart.png", "blood"),
    ("item/blood_fragment.png", "blood"),
    ("item/blood_*", "blood_gear"),
    ("item/bloodletter.png", "weapon"),
    ("item/reaper_of_minos.png", "weapon"),
    ("item/tithe_axe.png", "weapon"),
    ("item/lucifers_bane.png", "weapon_glow"),
    ("item/keys_of_peter.png", "gold"),
    ("item/halo.png", "halo"),
    ("item/soul_anchor.png", "soul_metal"),
    ("item/vigil_candle.png", "candle"),
    ("item/beatrices_rose.png", "plant"),
    ("item/boss/*", "trophy"),
    ("entity/equipment/humanoid/halo.png", "halo"),
    ("entity/equipment/*/infernal_blood.png", "infernal"),
    ("entity/equipment/*/blood.png", "blood_gear"),
    ("entity/equipment/wings/*", "feathers"),
    ("entity/vulcan.png", "creature_metal"),
    ("entity/cyclops.png", "creature_metal"),
    ("entity/plutus.png", "creature_gold"),
    ("entity/coin.png", "gold"),
    ("entity/hoarder.png", "creature_gold"),
    ("entity/seraph.png", "creature_gold"),
    ("entity/fallen_seraph.png", "creature_gold"),
    ("entity/angel.png", "creature_gold"),
    ("entity/emperor.png", "creature_ice"),
    ("entity/ferry.png", "wood"),
    ("entity/*", "creature"),
    ("*", "default"),
]

DIELECTRIC = 10      # F0 0.04, the usual for anything not metal
IRON, GOLD, ALBEDO_METAL = 230, 231, 255
NO_EMISSION = 255


def profile_of(rel):
    for pattern, name in PROFILES:
        if fnmatch.fnmatch(rel, pattern):
            return name
    return "default"


def hsv(rgb):
    """rgb: float array (h, w, 3) in 0..1 -> hue (degrees), saturation, value."""
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    mx, mn = rgb.max(-1), rgb.min(-1)
    d = mx - mn
    sat = np.where(mx > 0, d / np.maximum(mx, 1e-6), 0)
    safe = np.maximum(d, 1e-6)
    hue = np.where(mx == r, ((g - b) / safe) % 6, np.where(mx == g, (b - r) / safe + 2, (r - g) / safe + 4)) * 60
    return np.where(d > 0, hue, 0), sat, mx


def normal_map(rgb, alpha, strength):
    """Height from brightness; the normal from its slope (edges clamped, so separate parts of an atlas don't wrap)."""
    lum = rgb @ np.array([0.299, 0.587, 0.114])
    h = np.where(alpha > 0, lum, 0.5)
    pad = np.pad(h, 1, mode="edge")
    dx = (pad[1:-1, 2:] - pad[1:-1, :-2]) * 0.5
    dy = (pad[2:, 1:-1] - pad[:-2, 1:-1]) * 0.5
    n = np.stack([-dx * strength, -dy * strength, np.ones_like(h)], -1)
    n /= np.linalg.norm(n, axis=-1, keepdims=True)
    out = np.empty(h.shape + (4,), np.uint8)
    out[..., 0] = np.round((n[..., 0] * 0.5 + 0.5) * 255)
    out[..., 1] = np.round((n[..., 1] * 0.5 + 0.5) * 255)
    # a little occlusion in the dark creases, and a shallow height (pixel art makes poor parallax)
    out[..., 2] = np.round(255 - (1 - h) * 36)
    out[..., 3] = np.round(255 - (1 - h) * 40)
    flat = alpha == 0
    out[flat] = (128, 128, 255, 255)
    return out


def specular(rel, prof, rgb, alpha, glow):
    hue, sat, val = hsv(rgb)
    h, w = val.shape
    smooth = np.full((h, w), 0.0)
    f0 = np.full((h, w), DIELECTRIC, np.int32)
    poro = np.full((h, w), 0.0)       # 0..64 porosity
    sss = np.full((h, w), 0.0)        # 0..1, written as 65..255
    emit = np.full((h, w), 0.0)       # 0..1

    reddish = ((hue < 18) | (hue > 335)) & (sat > 0.45)
    warm_bright = (hue < 62) & (sat > 0.45) & (val > 0.62)
    golden = (hue >= 30) & (hue <= 62) & (sat > 0.35) & (val > 0.35)
    greyish = sat < 0.22
    cyan_bright = (hue > 165) & (hue < 215) & (sat > 0.35) & (val > 0.55)

    # the ground everything starts from: rough, a little porous
    smooth[:] = 0.12 + 0.18 * val
    poro[:] = 40

    if prof == "hot_rock":
        # glowing seams of slag and brimstone; the dark crust stays rough rock
        emit = np.where(warm_bright, np.clip((val - 0.55) / 0.45, 0, 1) * (0.55 + 0.45 * sat), 0)
        smooth = np.where(warm_bright, 0.55, 0.1 + 0.1 * val)
        poro = np.where(warm_bright, 0, 50)
    elif prof == "brazier_lit":
        flame = cyan_bright | warm_bright
        emit = np.where(flame, np.clip(val, 0, 1), 0)
        f0 = np.where(flame, DIELECTRIC, IRON)
        smooth = np.where(flame, 0.2, 0.35 + 0.2 * val)
        poro = np.where(flame, 0, 0)
    elif prof == "iron":
        f0[:] = IRON
        smooth = 0.3 + 0.35 * val
        poro[:] = 0
    elif prof in ("gold", "halo", "trophy"):
        f0 = np.where(golden, GOLD, np.where(greyish & (val > 0.3), IRON, DIELECTRIC))
        smooth = np.where(f0 != DIELECTRIC, 0.6 + 0.3 * val, 0.2 + 0.2 * val)
        poro[:] = 0
        if prof == "halo":
            emit = np.where(golden, 0.35 + 0.4 * val, 0)
        if prof == "trophy":
            emit = np.where(warm_bright & reddish | cyan_bright, 0.6, 0)
    elif prof == "blood_ore":
        gem = reddish & (val > 0.3)
        smooth = np.where(gem, 0.85, 0.12 + 0.15 * val)
        f0 = np.where(gem, 15, DIELECTRIC)
        emit = np.where(gem, 0.12 + 0.25 * val, 0)  # the ore's faint glow (light level 3)
        poro = np.where(gem, 0, 40)
    elif prof == "plant":
        sss[:] = 0.7
        smooth = 0.15 + 0.15 * val
        poro[:] = 0
        petals = reddish & (val > 0.35)
        smooth = np.where(petals, 0.35, smooth)
    elif prof == "blood":
        # wet blood and glass: glossy, the darkest blood almost black and deep
        smooth = np.where(reddish, 0.82, 0.9)
        f0 = np.where(reddish, 5, 18)
        emit = np.where(reddish & (val > 0.7), 0.15, 0)
        poro[:] = 0
    elif prof == "blood_gear":
        # crimson plates lacquered and wet, bone trim satin
        smooth = np.where(reddish, 0.72, np.where(greyish & (val > 0.55), 0.4, 0.25))
        f0 = np.where(reddish, 12, np.where(greyish & (val < 0.45), IRON, DIELECTRIC))
        poro = np.where(reddish, 0, 20)
    elif prof == "infernal":
        # blackened steel, brass, and the molten cracks glowing
        molten = warm_bright & (val > 0.7) & ~golden | (reddish & (val > 0.75))
        brass = golden & ~molten
        steel = greyish | (val < 0.3)
        f0 = np.where(molten, DIELECTRIC, np.where(brass, ALBEDO_METAL, np.where(steel, IRON, 12)))
        smooth = np.where(molten, 0.5, np.where(brass, 0.7, 0.38 + 0.3 * val))
        emit = np.where(molten, 0.5 + 0.5 * val, 0)
        poro[:] = 0
    elif prof in ("weapon", "weapon_glow"):
        blade = greyish & (val > 0.45)
        f0 = np.where(blade, IRON, np.where(golden, ALBEDO_METAL, np.where(reddish, 12, DIELECTRIC)))
        smooth = np.where(blade, 0.78, np.where(golden, 0.6, np.where(reddish, 0.7, 0.25)))
        poro[:] = 0
        if prof == "weapon_glow":
            emit = np.where((reddish & (val > 0.6)) | (sat < 0.3) & (val > 0.92), 0.6, 0)
    elif prof == "soul_metal":
        f0 = np.where(cyan_bright, DIELECTRIC, np.where(greyish, IRON, DIELECTRIC))
        smooth = np.where(cyan_bright, 0.9, 0.55)
        emit = np.where(cyan_bright, 0.8, 0)
        poro[:] = 0
    elif prof == "candle":
        flame = warm_bright & (val > 0.8) | cyan_bright
        emit = np.where(flame, 0.9, 0)
        smooth = np.where(flame, 0.2, 0.35)
        poro[:] = 10
    elif prof == "feathers":
        sss[:] = 0.45
        smooth[:] = 0.3
        poro[:] = 0
    elif prof == "wood":
        smooth = 0.15 + 0.1 * val
        poro[:] = 55
    elif prof.startswith("creature"):
        # skin and hide scatter a little light; eyes, teeth and wet things shine
        sss[:] = 0.35
        smooth = 0.18 + 0.2 * val
        poro[:] = 0
        wet = reddish & (val < 0.6)
        smooth = np.where(wet, 0.6, smooth)
        if prof == "creature_metal":
            metal = greyish & (val > 0.25) & (val < 0.85)
            f0 = np.where(metal, IRON, np.where(golden, ALBEDO_METAL, DIELECTRIC))
            smooth = np.where(metal | golden, 0.5 + 0.25 * val, smooth)
            sss = np.where(metal | golden, 0, sss)
        elif prof == "creature_gold":
            f0 = np.where(golden, GOLD, DIELECTRIC)
            smooth = np.where(golden, 0.7 + 0.2 * val, smooth)
            sss = np.where(golden, 0, sss)
        elif prof == "creature_ice":
            icy = (hue > 170) & (hue < 230) & (val > 0.5)
            smooth = np.where(icy, 0.9, smooth)
            f0 = np.where(icy, 5, f0)
            sss = np.where(icy, 0.6, sss)

    if glow is not None:
        # what glows in the game (the _glow layer) glows under a pack too
        g_val = glow[..., :3].max(-1) / 255.0
        g = (glow[..., 3] / 255.0) * (0.35 + 0.65 * g_val)
        emit = np.maximum(emit, g)

    out = np.empty((h, w, 4), np.uint8)
    out[..., 0] = np.round(np.clip(smooth, 0, 1) * 255)
    out[..., 1] = np.clip(f0, 0, 255)
    out[..., 2] = np.where(sss > 0, np.round(65 + np.clip(sss, 0, 1) * 190), np.round(np.clip(poro, 0, 64)))
    out[..., 3] = np.where(emit > 0.004, np.round(np.clip(emit, 0, 1) * 254), NO_EMISSION)
    flat = alpha == 0
    out[flat] = (0, DIELECTRIC, 0, NO_EMISSION)
    return out


def strength_of(prof):
    return {"hot_rock": 2.4, "plant": 1.2, "feathers": 1.0, "blood": 0.8, "halo": 1.2}.get(prof, 1.8 if prof.startswith("creature") else 2.0)


def save(arr, path):
    Image.fromarray(arr, "RGBA").save(path, optimize=True)


def main():
    written = 0
    for folder in FOLDERS:
        for dirpath, _, files in sorted(os.walk(os.path.join(TEXTURES, folder))):
            for name in sorted(files):
                if not name.endswith(".png"):
                    continue
                path = os.path.join(dirpath, name)
                rel = os.path.relpath(path, TEXTURES).replace(os.sep, "/")
                if any(fnmatch.fnmatch(rel, s) or fnmatch.fnmatch(name, s) for s in SKIP):
                    continue
                prof = profile_of(rel)
                img = np.asarray(Image.open(path).convert("RGBA"))
                rgb = img[..., :3].astype(float) / 255.0
                alpha = img[..., 3]
                glow_path = path[:-4] + "_glow.png"
                glow = np.asarray(Image.open(glow_path).convert("RGBA")).astype(float) if os.path.exists(glow_path) else None
                if glow is not None and glow.shape[:2] != alpha.shape:
                    glow = None
                save(normal_map(rgb, alpha, strength_of(prof)), path[:-4] + "_n.png")
                save(specular(rel, prof, rgb, alpha, glow), path[:-4] + "_s.png")
                written += 1
    print("Wrote LabPBR _n and _s maps for", written, "textures under", os.path.normpath(TEXTURES))


if __name__ == "__main__":
    main()
