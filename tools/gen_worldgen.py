#!/usr/bin/env python3
"""Generates Hellcraft's data-driven worldgen JSON.

Run from the repo root:  python3 tools/gen_worldgen.py            (Minecraft 1.21.1, src/main/resources)
                         python3 tools/gen_worldgen.py --26.4     (Minecraft 26.4, versions/26.4/src/main/resources)

Everything under src/main/resources/data/{hellcraft,minecraft} that describes biomes, surface
rules, noise settings, placed/configured features and biome tags is produced here. Keeping it in
one script guarantees that every biome lists its features in the same global order (Minecraft
refuses to load biomes whose feature orders conflict) and keeps the per-circle design readable.
"""
import json
import os
import shutil
import sys

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "data")
HC = os.path.join(ROOT, "hellcraft")
MC = os.path.join(ROOT, "minecraft")


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def block(name, **props):
    s = {"Name": name if ":" in name else "minecraft:" + name}
    if props:
        s["Properties"] = {k: str(v).lower() for k, v in props.items()}
    return s


# --------------------------------------------------------------------------------------------
# Feature steps, in Minecraft's GenerationStep.Decoration order.
RAW, LAKES, LOCAL, UG_STRUCT, SURF_STRUCT, STRONGHOLDS, ORES, UG_DECO, SPRINGS, VEG, TOP = range(11)

# Canonical global order of every placed feature we use, per step. Biomes pick subsets.
CANON = {
    RAW: [],
    LAKES: ["hellcraft:ring_fluid", "minecraft:lake_lava_underground", "hellcraft:filth_pool"],
    LOCAL: ["minecraft:amethyst_geode"],
    UG_STRUCT: ["minecraft:monster_room", "minecraft:monster_room_deep", "hellcraft:blood_crypt"],
    SURF_STRUCT: ["hellcraft:dis_wall", "hellcraft:burning_tomb", "hellcraft:altar_ruin", "hellcraft:feast_table", "hellcraft:vault",
                  "hellcraft:giant_scales", "hellcraft:greed_mine", "hellcraft:gluttony_sink", "hellcraft:heresy_fissure", "hellcraft:malebolge_pitch", "minecraft:desert_well", "hellcraft:sand_rock", "hellcraft:malebolge_cache",
                  "hellcraft:crevasse"],
    STRONGHOLDS: [],
    ORES: [
        "minecraft:ore_dirt", "minecraft:ore_gravel", "minecraft:ore_granite_upper", "minecraft:ore_granite_lower",
        "minecraft:ore_diorite_upper", "minecraft:ore_diorite_lower", "minecraft:ore_andesite_upper",
        "minecraft:ore_andesite_lower", "minecraft:ore_tuff", "minecraft:ore_coal_upper", "minecraft:ore_coal_lower",
        "minecraft:ore_iron_upper", "minecraft:ore_iron_middle", "minecraft:ore_iron_small", "minecraft:ore_gold",
        "minecraft:ore_gold_lower", "minecraft:ore_gold_extra", "hellcraft:ore_gilded_blackstone",
        "hellcraft:ore_gold_greed", "minecraft:ore_redstone", "minecraft:ore_redstone_lower", "minecraft:ore_diamond",
        "minecraft:ore_diamond_medium", "minecraft:ore_diamond_large", "minecraft:ore_diamond_buried",
        "minecraft:ore_lapis", "minecraft:ore_lapis_buried", "minecraft:ore_copper", "minecraft:ore_emerald",
        "hellcraft:ore_quartz_crust", "hellcraft:ore_blood", "hellcraft:ore_blood_phlegethon",
    ],
    UG_DECO: [],
    SPRINGS: ["minecraft:spring_water", "minecraft:spring_lava"],
    VEG: [
        "minecraft:glow_lichen", "minecraft:dark_forest_vegetation", "minecraft:forest_rock", "hellcraft:limbo_birch",
        "hellcraft:suicide_tree", "hellcraft:rotting_tree", "hellcraft:bloated_fungus", "hellcraft:coin_hill", "hellcraft:reed_bed", "minecraft:trees_swamp", "minecraft:crimson_fungi_surface_placeholder",
        "hellcraft:crimson_fungus", "hellcraft:boulder_blackstone", "hellcraft:boulder_crying_obsidian",
        "hellcraft:boulder_packed_ice", "hellcraft:boulder_deepslate", "hellcraft:ice_spike", "hellcraft:ice_crystals",
        "hellcraft:surface_delta", "hellcraft:surface_basalt_columns", "hellcraft:surface_sculk",
        "hellcraft:surface_fire", "hellcraft:surface_soul_fire", "hellcraft:cobwebs",
        "minecraft:patch_grass_forest", "minecraft:patch_grass_plain", "minecraft:flower_meadow",
        "minecraft:patch_dead_bush_2", "minecraft:patch_dead_bush_badlands", "minecraft:patch_cactus_desert",
        "hellcraft:thorns_patch", "hellcraft:crimson_roots", "minecraft:brown_mushroom_normal", "minecraft:red_mushroom_normal",
        "minecraft:brown_mushroom_swamp", "minecraft:red_mushroom_swamp", "minecraft:patch_berry_common",
        "minecraft:patch_waterlily", "minecraft:seagrass_swamp", "minecraft:seagrass_river", "hellcraft:sugar_cane",
    ],
    TOP: ["hellcraft:gate_wall", "hellcraft:pilgrim_road", "hellcraft:brazier", "hellcraft:noble_castle", "hellcraft:boardwalk", "hellcraft:watchtower",
          "hellcraft:phlegyas_landing", "hellcraft:secret_way", "minecraft:freeze_top_layer"],
}
CANON[VEG].remove("minecraft:crimson_fungi_surface_placeholder")

OVERWORLD_ORES = [
    "minecraft:ore_dirt", "minecraft:ore_gravel", "minecraft:ore_granite_upper", "minecraft:ore_granite_lower",
    "minecraft:ore_diorite_upper", "minecraft:ore_diorite_lower", "minecraft:ore_andesite_upper",
    "minecraft:ore_andesite_lower", "minecraft:ore_tuff", "minecraft:ore_coal_upper", "minecraft:ore_coal_lower",
    "minecraft:ore_iron_upper", "minecraft:ore_iron_middle", "minecraft:ore_iron_small", "minecraft:ore_gold",
    "minecraft:ore_gold_lower", "minecraft:ore_redstone", "minecraft:ore_redstone_lower", "minecraft:ore_diamond",
    "minecraft:ore_diamond_medium", "minecraft:ore_diamond_large", "minecraft:ore_diamond_buried",
    "minecraft:ore_lapis", "minecraft:ore_lapis_buried", "minecraft:ore_copper",
]
BASE_FEATURES = ["hellcraft:ring_fluid", "hellcraft:pilgrim_road", "hellcraft:secret_way", "minecraft:lake_lava_underground", "minecraft:monster_room",
                 "minecraft:monster_room_deep", "hellcraft:altar_ruin", "minecraft:spring_water",
                 "minecraft:spring_lava", "minecraft:glow_lichen", "minecraft:freeze_top_layer",
                 # 3.7: Blood Ore everywhere, and the Blood Crypts under every circle (BloodCryptFeature)
                 "hellcraft:ore_blood", "hellcraft:blood_crypt"] + OVERWORLD_ORES


def ordered_features(extra, exclude=()):
    wanted = set(BASE_FEATURES) | set(extra)
    wanted -= set(exclude)
    for f in wanted:
        if not any(f in lst for lst in CANON.values()):
            raise SystemExit("feature %s missing from CANON" % f)
    return [[f for f in CANON[step] if f in wanted] for step in range(11)]


# --------------------------------------------------------------------------------------------
# Surface rules

def cond(if_true, then_run):
    return {"type": "minecraft:condition", "if_true": if_true, "then_run": then_run}


def blk(state):
    return {"type": "minecraft:block", "result_state": state if isinstance(state, dict) else block(state)}


def seq(*rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}


def noise(name, lo, hi=1.0e9):
    return {"type": "minecraft:noise_threshold", "noise": name, "min_threshold": lo, "max_threshold": hi}


def depth(offset, add_surface=False, floor=True, secondary=0):
    return {"type": "minecraft:stone_depth", "offset": offset, "add_surface_depth": add_surface,
            "secondary_depth_range": secondary, "surface_type": "floor" if floor else "ceiling"}


def patches(default, *pairs):
    """pairs of (noise_condition, state) evaluated in order, then default."""
    rules = [cond(c, blk(s)) for c, s in pairs]
    rules.append(blk(default))
    return seq(*rules)


ABOVE_SURFACE = {"type": "minecraft:above_preliminary_surface"}
STEEP = {"type": "minecraft:steep"}


def layered(top, under, crust, crust_depth=24, under_depth=0, steep=None):
    """Top block, a few blocks of sub-surface, then a thick 'crust' so cliff faces show the circle's rock."""
    top_rule = top if isinstance(top, dict) and "type" in top else blk(top)
    under_rule = under if isinstance(under, dict) and "type" in under else blk(under)
    crust_rule = crust if isinstance(crust, dict) and "type" in crust else blk(crust)
    inner = []
    if steep:
        inner.append(cond(STEEP, cond(depth(crust_depth), blk(steep))))
    inner += [
        cond(depth(0), top_rule),
        cond(depth(under_depth, add_surface=True), under_rule),
        cond(depth(crust_depth), crust_rule),
    ]
    return cond(ABOVE_SURFACE, seq(*inner))


SURFACE = {
    # the Dark Wood's own ground (world/terrain/DarkWoodTerrain: knolls, ravines, rock fins, mossy boulders, crags at the rim)
    "dark_wood": seq({"type": "hellcraft:dark_wood"}, layered(
        patches("grass_block", (noise("minecraft:surface", 0.35), "podzol"), (noise("minecraft:surface", -1e9, -0.55), "coarse_dirt")),
        "dirt", "stone", steep="stone")),
    # the Vestibule's own ground (world/terrain/VestibuleTerrain: trampled ruts, mud pans, the hornets' mounds)
    "vestibule": seq({"type": "hellcraft:vestibule"}, layered(
        patches("coarse_dirt", (noise("minecraft:gravel", 0.1), "gravel"), (noise("minecraft:surface", 0.4), "tuff")),
        "gravel", "tuff")),
    "acheron": layered(patches("gravel", (noise("minecraft:surface", 0.3), "clay"), (noise("minecraft:gravel", 0.15), "sand")), "gravel", "tuff"),
    # Limbo's own ground (world/terrain/LimboTerrain: downs, karst towers, pavements, dolines, tors); the old patches at the seams
    "limbo": seq({"type": "hellcraft:limbo"}, layered(
        patches("grass_block", (noise("minecraft:calcite", 0.05), "calcite"), (noise("minecraft:surface", 0.5), "tuff")),
        "dirt", "calcite", steep="calcite")),
    "noble_castle": layered("grass_block", "dirt", "stone"),
    # Lust's rock follows its own terrain (world/terrain/LustTerrain); the old patches stay under it and at the seam
    "lust": seq({"type": "hellcraft:lust"}, layered(
        patches("tuff", (noise("minecraft:surface", 0.45), "amethyst_block"), (noise("minecraft:gravel", 0.35), "deepslate"),
                (noise("minecraft:calcite", 0.55), "crying_obsidian")),
        "deepslate", "deepslate")),
    # Gluttony's mud follows its own terrain (world/terrain/GluttonyTerrain); the old patches stay under it and at the seam
    "gluttony": seq({"type": "hellcraft:gluttony"}, layered(
        patches("mud", (noise("minecraft:surface", 0.3), "muddy_mangrove_roots"), (noise("minecraft:gravel", 0.25), "packed_mud")),
        "mud", "packed_mud")),
    "greed": seq({"type": "hellcraft:greed"}, layered(
        patches("blackstone", (noise("minecraft:surface", 0.6), "raw_gold_block"), (noise("minecraft:surface", 0.3), "gilded_blackstone"),
                (noise("minecraft:gravel", 0.3), "basalt")),
        "blackstone", "blackstone")),
    "styx": seq({"type": "hellcraft:styx"}, layered(patches("mud", (noise("minecraft:surface_swamp", 0.2), "soul_soil")), "mud", "smooth_basalt")),
    "walls_of_dis": layered("blackstone", "blackstone", "polished_blackstone"),
    # Violence's three rings follow their own terrain (world/terrain/ViolenceTerrain, which also takes the foot of Heresy's
    # cliff for the gorge's outer wall); the old patches stay under it and at the seams
    # Heresy's own ground (world/terrain/HeresyTerrain: plates, scarps, fissures, barrows) above the gorge's wall
    "heresy": seq({"type": "hellcraft:violence"}, {"type": "hellcraft:heresy"}, layered(
        patches("soul_soil", (noise("minecraft:soul_sand_layer", 0.0), "soul_sand"), (noise("minecraft:surface", 0.45), "basalt")),
        "soul_soil", "basalt")),
    "phlegethon": seq({"type": "hellcraft:violence"},
                      layered(patches("crimson_nylium", (noise("minecraft:surface", 0.35), "magma_block")), "netherrack", "netherrack")),
    "wood_of_suicides": seq({"type": "hellcraft:violence"}, layered(
        patches("coarse_dirt", (noise("minecraft:surface", 0.2), "rooted_dirt"), (noise("minecraft:gravel", 0.3), "podzol")),
        "dirt", "blackstone")),
    "burning_sands": seq({"type": "hellcraft:violence"}, layered(
        patches("red_sand", (noise("minecraft:surface", 0.45), "netherrack"), (noise("minecraft:gravel", 0.4), "sand")),
        "red_sand", "red_sandstone", under_depth=2)),
    "malebolge": seq({"type": "hellcraft:malebolge"}, layered(patches("blackstone", (noise("minecraft:surface", 0.3), "deepslate")), "deepslate", "deepslate")),
    "malebolge_pitch": seq({"type": "hellcraft:malebolge"}, layered(patches("magma_block", (noise("minecraft:surface", 0.2), "blackstone")), "basalt", "basalt")),
    "malebolge_blight": seq({"type": "hellcraft:malebolge"}, layered(patches("sculk", (noise("minecraft:surface", 0.4), "deepslate")), "deepslate", "deepslate")),
    "well_of_giants": layered(patches("cobbled_deepslate", (noise("minecraft:surface", 0.2), "deepslate")), "deepslate", "deepslate"),
    # Treachery's ice follows its own terrain (world/terrain/TreacheryTerrain); the old patches stay under it and at the seam
    "cocytus": seq({"type": "hellcraft:treachery"}, layered(
        patches("packed_ice", (noise("minecraft:powder_snow", 0.45), "snow_block"), (noise("minecraft:ice", 0.3), "ice")),
        "packed_ice", "packed_ice", crust_depth=8)),
    "judecca": seq({"type": "hellcraft:treachery"},
                   layered(patches("blue_ice", (noise("minecraft:packed_ice", 0.3), "packed_ice")), "blue_ice", "packed_ice", crust_depth=10)),
}


def surface_rule():
    rules = [cond({"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
                   "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}},
                  blk("bedrock"))]
    for biome_id, rule in SURFACE.items():
        rules.append(cond({"type": "minecraft:biome", "biome_is": ["hellcraft:" + biome_id]}, rule))
    rules.append(cond({"type": "minecraft:vertical_gradient", "random_name": "minecraft:deepslate",
                       "true_at_and_below": {"absolute": 0}, "false_at_and_above": {"absolute": 8}},
                      blk(block("deepslate", axis="y"))))
    # 26.4 dropped the noise settings' default block: the rules end with it
    rules.append(blk(block("stone")))
    return seq(*rules)


# --------------------------------------------------------------------------------------------
# Biomes

def spawn(mob, weight, lo=1, hi=4):
    return {"type": "minecraft:" + mob, "weight": weight, "minCount": lo, "maxCount": hi}


def music(track):
    return {"sound": "minecraft:" + track, "min_delay": 12000, "max_delay": 24000, "replace_current_music": False}


def nether_sounds(kind):
    return {
        "ambient_sound": "minecraft:ambient.%s.loop" % kind,
        "mood_sound": {"sound": "minecraft:ambient.%s.mood" % kind, "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0},
        "additions_sound": {"sound": "minecraft:ambient.%s.additions" % kind, "tick_chance": 0.0111},
    }


CAVE_MOOD = {"mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}}

# 26.3: Hellcraft's own music and ambience (made with ElevenLabs, tools/audio) in place of the vanilla sounds above.
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "audio"))
from hellsounds import BIOME_MUSIC, NETHER_AMBIENCE  # noqa: E402

HELL_MOOD = {"sound": "hellcraft:ambient.hell.mood", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}


def HELL_MUSIC(track, lo=600, hi=2400):
    """A region's own track again after half a minute to two minutes of quiet (the tracks are under two minutes). It was
    3 to 8 minutes, which with vanilla's timing left Hell silent most of the time ("the music won't play")."""
    return {"sound": "hellcraft:music." + track, "min_delay": lo, "max_delay": hi}


def hell_sounds(sound):
    """The 1.21 sound block with Hellcraft's ambience: the Nether loops by NETHER_AMBIENCE, the cave mood by Hell's."""
    out = {}
    if "mood_sound" in sound:
        out["mood_sound"] = HELL_MOOD
    loop = sound.get("ambient_sound", "")
    for kind, ours in NETHER_AMBIENCE.items():
        if loop == "minecraft:ambient.%s.loop" % kind:
            out["ambient_sound"] = "hellcraft:ambient.%s.loop" % ours
            out["additions_sound"] = {"sound": "hellcraft:ambient.%s.additions" % ours, "tick_chance": 0.0111}
    return out

BIOMES = {
    "dark_wood": dict(
        temp=0.7, rain=True, downfall=0.8,
        colors=dict(fog_color=0x22301E, sky_color=0x1A2418, water_color=0x2A3A4A, water_fog_color=0x05080A,
                    grass_color=0x3A5A2A, foliage_color=0x2A4A1A, grass_color_modifier="dark_forest"),
        sound=CAVE_MOOD, music="music.overworld.forest",
        features=["hellcraft:gate_wall", "minecraft:dark_forest_vegetation", "minecraft:patch_grass_forest", "minecraft:brown_mushroom_normal",
                  "minecraft:red_mushroom_normal", "minecraft:patch_berry_common", "minecraft:ore_emerald", "hellcraft:sugar_cane"],
        monster=[spawn("zombie", 100), spawn("skeleton", 100), spawn("spider", 100), spawn("creeper", 80),
                 spawn("enderman", 10, 1, 2), spawn("witch", 5, 1, 1)],
        creature=[spawn("sheep", 12), spawn("pig", 10), spawn("chicken", 10), spawn("cow", 8), spawn("rabbit", 4, 2, 3),
                  spawn("wolf", 8, 2, 4), spawn("ocelot", 2, 1, 1)],
    ),
    "vestibule": dict(
        temp=0.5, rain=True, downfall=0.4,
        colors=dict(fog_color=0x4A4A48, sky_color=0x2A2A2A, water_color=0x3A4048, water_fog_color=0x0A0C10,
                    grass_color=0x7A7A60, foliage_color=0x6A6A50),
        particle=("minecraft:white_ash", 0.01), sound=CAVE_MOOD, music="music.overworld.deep_dark",
        features=["minecraft:patch_dead_bush_2", "hellcraft:boulder_deepslate"],
        monster=[spawn("zombie", 100, 4, 6), spawn("zombie_villager", 10, 1, 2), spawn("skeleton", 60), spawn("spider", 50),
                 spawn("creeper", 40), spawn("enderman", 10, 1, 2)],
        creature=[spawn("bee", 4, 1, 3), spawn("rabbit", 3, 1, 2)],
    ),
    "acheron": dict(
        temp=0.5, rain=True, downfall=0.6,
        colors=dict(fog_color=0x3A4050, sky_color=0x202830, water_color=0x2A3040, water_fog_color=0x0A0C10),
        particle=("minecraft:ash", 0.005), sound=CAVE_MOOD, music="music.overworld.deep_dark",
        features=["minecraft:seagrass_river", "hellcraft:sugar_cane"],
        monster=[spawn("drowned", 100, 1, 3), spawn("zombie", 40)],
        water_creature=[spawn("squid", 2, 1, 2)],
    ),
    # the Grey Meadow: drained of colour, in a mist
    "limbo": dict(
        temp=0.6, rain=True, downfall=0.5, fog=(10, 110),
        colors=dict(fog_color=0x8A8A86, sky_color=0x5A5A5A, water_color=0x6A7078, water_fog_color=0x1A1C20,
                    grass_color=0x8E928A, foliage_color=0x8A8E86),
        particle=("minecraft:white_ash", 0.03), sound=CAVE_MOOD, music="music.overworld.meadow",
        features=["minecraft:forest_rock", "hellcraft:limbo_birch", "minecraft:patch_grass_plain", "minecraft:flower_meadow",
                  "hellcraft:sugar_cane", "hellcraft:noble_castle"],
        monster=[spawn("skeleton", 80), spawn("stray", 60), spawn("zombie", 30), spawn("enderman", 20, 1, 2)],
        creature=[spawn("sheep", 12), spawn("cow", 8), spawn("horse", 5, 2, 4), spawn("rabbit", 6, 2, 3), spawn("chicken", 6)],
    ),
    # the Noble Castle's meadow inside its seven walls (NobleCastle): the only green in Hell, and no monsters
    "noble_castle": dict(
        temp=0.7, rain=False, downfall=0.4,
        colors=dict(fog_color=0xB8C2AE, sky_color=0x7A8C9A, water_color=0x3F76E4, water_fog_color=0x050533,
                    grass_color=0x79C05A, foliage_color=0x59AE30),
        sound=CAVE_MOOD, music="music.overworld.meadow",
        features=["minecraft:patch_grass_plain", "minecraft:flower_meadow", "hellcraft:noble_castle"],
        monster=[],
        creature=[spawn("rabbit", 4, 2, 3)],
    ),
    "lust": dict(
        temp=0.8, rain=False, downfall=0.0,
        colors=dict(fog_color=0x4A2A5A, sky_color=0x3A1A4A, water_color=0x5A3A7A, water_fog_color=0x1A0A2A,
                    grass_color=0x6A4A6A, foliage_color=0x5A3A5A),
        particle=("minecraft:cherry_leaves", 0.02), sound=CAVE_MOOD, music="music.overworld.jagged_peaks",
        # (the crying obsidian boulders gave way to the terrain's own hoodoos)
        features=["minecraft:amethyst_geode"],
        monster=[spawn("breeze", 40, 1, 2), spawn("enderman", 60, 2, 4), spawn("zombie", 60), spawn("skeleton", 60),
                 spawn("creeper", 50), spawn("spider", 40), spawn("witch", 10, 1, 1)],
    ),
    "gluttony": dict(
        temp=0.6, rain=True, downfall=1.0,
        colors=dict(fog_color=0x3A3020, sky_color=0x2A2418, water_color=0x5F6B3A, water_fog_color=0x1A1408,
                    grass_color=0x5A5A2A, foliage_color=0x4A4A20, grass_color_modifier="swamp"),
        particle=("minecraft:mycelium", 0.02), sound=CAVE_MOOD, music="music.overworld.swamp",
        features=["hellcraft:filth_pool", "hellcraft:feast_table", "hellcraft:gluttony_sink", "hellcraft:rotting_tree", "hellcraft:bloated_fungus",
                  "minecraft:brown_mushroom_swamp", "minecraft:red_mushroom_swamp", "hellcraft:sugar_cane"],
        monster=[spawn("zombie", 100, 4, 6), spawn("slime", 80), spawn("hoglin", 40, 2, 4), spawn("husk", 40),
                 spawn("spider", 60), spawn("creeper", 60)],
        creature=[spawn("pig", 10, 2, 4)],
    ),
    "greed": dict(
        temp=1.2, rain=False, downfall=0.0,
        colors=dict(fog_color=0x5A4A18, sky_color=0x3A3010, water_color=0x6A5A20, water_fog_color=0x1A1408,
                    grass_color=0x8A7A30, foliage_color=0x7A6A20),
        particle=("minecraft:wax_on", 0.004), sound=nether_sounds("nether_wastes"), music="music.nether.nether_wastes",
        features=["minecraft:ore_gold_extra", "hellcraft:ore_gilded_blackstone", "hellcraft:ore_gold_greed", "hellcraft:vault",
                  "hellcraft:giant_scales", "hellcraft:greed_mine",
                  # (3.7: no coin hills or boulders; GreedTerrain piles its hoards in the ground's own shape)
                  ],
        monster=[spawn("piglin", 80, 2, 4), spawn("piglin_brute", 5, 1, 1), spawn("zombified_piglin", 30, 2, 4),
                 spawn("skeleton", 60), spawn("zombie", 60), spawn("creeper", 40)],
    ),
    # the Fen of Styx: a grey-green marsh in a light fog (thick enough to hide Dis, thin enough to see the way)
    "styx": dict(
        temp=0.8, rain=True, downfall=0.9, fog=(24, 150),
        colors=dict(fog_color=0x48584A, sky_color=0x2E3A2C, water_color=0x2A3A2A, water_fog_color=0x141E14,
                    grass_color=0x2A3A20, foliage_color=0x2A3A1A, grass_color_modifier="swamp"),
        particle=("minecraft:ash", 0.01), sound=CAVE_MOOD, music="music.overworld.swamp",
        features=["hellcraft:dis_wall", "hellcraft:reed_bed", "minecraft:trees_swamp", "minecraft:patch_waterlily", "minecraft:seagrass_swamp",
                  "minecraft:brown_mushroom_swamp", "hellcraft:sugar_cane", "hellcraft:boardwalk", "hellcraft:watchtower",
                  "hellcraft:phlegyas_landing"],
        monster=[spawn("drowned", 100, 2, 4), spawn("vindicator", 25, 1, 2), spawn("zombie", 60), spawn("witch", 10, 1, 1),
                 spawn("slime", 40)],
        creature=[spawn("frog", 6, 2, 4)],
    ),
    "walls_of_dis": dict(
        temp=2.0, rain=False, downfall=0.0,
        colors=dict(fog_color=0x3A1010, sky_color=0x2A0A0A, water_color=0x3A1A1A, water_fog_color=0x100505),
        particle=("minecraft:ash", 0.02), sound=nether_sounds("nether_wastes"), music="music.nether.nether_wastes",
        features=["hellcraft:dis_wall"],
        monster=[spawn("wither_skeleton", 60, 1, 3), spawn("skeleton", 60), spawn("blaze", 20, 1, 2)],
    ),
    "heresy": dict(
        temp=2.0, rain=False, downfall=0.0,
        colors=dict(fog_color=0x1B4845, sky_color=0x0A2020, water_color=0x2A4A4A, water_fog_color=0x051010),
        particle=("minecraft:ash", 0.02), sound=nether_sounds("soul_sand_valley"), music="music.nether.soul_sand_valley",
        features=["hellcraft:dis_wall", "hellcraft:burning_tomb", "hellcraft:heresy_fissure", "hellcraft:surface_basalt_columns", "hellcraft:surface_soul_fire"],
        monster=[spawn("blaze", 40, 1, 3), spawn("wither_skeleton", 60, 1, 3), spawn("skeleton", 60), spawn("magma_cube", 40),
                 spawn("zombie", 40), spawn("ghast", 2, 1, 1)],
    ),
    "phlegethon": dict(
        temp=2.0, rain=False, downfall=0.0,
        colors=dict(fog_color=0x5A0A0A, sky_color=0x3A0505, water_color=0x8A0A0A, water_fog_color=0x3A0000,
                    grass_color=0x6A2A1A, foliage_color=0x5A1A10),
        particle=("minecraft:crimson_spore", 0.03), sound=nether_sounds("crimson_forest"), music="music.nether.crimson_forest",
        features=["hellcraft:crimson_fungus", "hellcraft:crimson_roots", "hellcraft:surface_fire", "hellcraft:ore_quartz_crust",
                  "hellcraft:ore_blood_phlegethon"],
        monster=[spawn("skeleton", 100, 2, 4), spawn("zombified_piglin", 30, 2, 4), spawn("magma_cube", 60)],
        creature=[spawn("strider", 60, 1, 2)],
    ),
    "wood_of_suicides": dict(
        temp=1.0, rain=False, downfall=0.0,
        colors=dict(fog_color=0x2A1A14, sky_color=0x1A0E0A, water_color=0x4A1A10, water_fog_color=0x1A0505,
                    grass_color=0x4A3A2A, foliage_color=0x3A2A1A),
        particle=("minecraft:crimson_spore", 0.015), sound=nether_sounds("warped_forest"), music="music.nether.warped_forest",
        features=["hellcraft:suicide_tree", "hellcraft:cobwebs", "hellcraft:thorns_patch"],
        monster=[spawn("spider", 100), spawn("cave_spider", 40, 1, 3), spawn("witch", 20, 1, 1), spawn("zombie", 50),
                 spawn("skeleton", 50), spawn("enderman", 20, 1, 2)],
    ),
    "burning_sands": dict(
        temp=2.0, rain=False, downfall=0.0,
        colors=dict(fog_color=0x7A3A1A, sky_color=0x5A2010, water_color=0x7A3A2A, water_fog_color=0x2A0A05),
        particle=("minecraft:falling_lava", 0.01), sound=nether_sounds("basalt_deltas"), music="music.nether.basalt_deltas",
        features=["minecraft:desert_well", "hellcraft:sand_rock", "hellcraft:surface_fire", "minecraft:patch_dead_bush_badlands", "minecraft:patch_cactus_desert"],
        monster=[spawn("husk", 100, 2, 4), spawn("skeleton", 50), spawn("ghast", 5, 1, 1), spawn("blaze", 20, 1, 2),
                 spawn("magma_cube", 40), spawn("creeper", 60)],
    ),
    "malebolge": dict(
        temp=1.5, rain=False, downfall=0.0,
        colors=dict(fog_color=0x2A2A30, sky_color=0x151518, water_color=0x2A2A3A, water_fog_color=0x0A0A10),
        particle=("minecraft:ash", 0.01), sound=nether_sounds("basalt_deltas"), music="music.nether.basalt_deltas",
        features=["hellcraft:boulder_deepslate", "hellcraft:malebolge_cache"],
        monster=[spawn("vindicator", 30, 1, 2), spawn("witch", 40, 1, 2), spawn("pillager", 20, 1, 3), spawn("zombie", 60),
                 spawn("skeleton", 60), spawn("silverfish", 30, 2, 4), spawn("evoker", 2, 1, 1)],
    ),
    "malebolge_pitch": dict(
        temp=2.0, rain=False, downfall=0.0,
        colors=dict(fog_color=0x1A0A0A, sky_color=0x0A0505, water_color=0x1A0A0A, water_fog_color=0x050000),
        particle=("minecraft:smoke", 0.01), sound=nether_sounds("basalt_deltas"), music="music.nether.basalt_deltas",
        features=["hellcraft:malebolge_pitch"],
        monster=[spawn("magma_cube", 60), spawn("blaze", 40, 1, 2), spawn("zombie", 30)],
    ),
    "malebolge_blight": dict(
        temp=0.8, rain=False, downfall=0.0,
        colors=dict(fog_color=0x0A2A30, sky_color=0x051518, water_color=0x0A2A30, water_fog_color=0x020A0A),
        particle=("minecraft:sculk_soul", 0.004), sound=CAVE_MOOD, music="music.overworld.deep_dark",
        features=["hellcraft:surface_sculk"],
        monster=[spawn("silverfish", 60, 2, 4), spawn("cave_spider", 40, 1, 3), spawn("zombie", 60), spawn("creeper", 40),
                 spawn("witch", 20, 1, 1)],
    ),
    "well_of_giants": dict(
        temp=0.5, rain=False, downfall=0.0,
        colors=dict(fog_color=0x303030, sky_color=0x181818, water_color=0x2A2A2A, water_fog_color=0x0A0A0A),
        particle=("minecraft:white_ash", 0.005), sound=nether_sounds("nether_wastes"), music="music.nether.nether_wastes",
        features=["hellcraft:boulder_deepslate"],
        monster=[spawn("wither_skeleton", 40, 1, 2), spawn("zombie", 60), spawn("skeleton", 60)],
    ),
    "cocytus": dict(
        temp=-0.8, rain=True, downfall=0.5,
        colors=dict(fog_color=0x9AB8D0, sky_color=0x5A7A9A, water_color=0x3A5A8A, water_fog_color=0x0A1A2A),
        particle=("minecraft:snowflake", 0.05), sound=CAVE_MOOD, music="music.overworld.frozen_peaks",
        # 26.4: crevasses under brittle ice, glowing ice crystals, and the Frostbite (it throws ice and its blows freeze)
        # (the ice spikes and packed-ice boulders gave way to the terrain's own seracs and pressure ridges)
        features=["hellcraft:brazier", "hellcraft:crevasse", "hellcraft:ice_crystals"],
        monster=[spawn("stray", 100, 2, 4), spawn("frostbite", 80, 1, 3), spawn("skeleton", 30), spawn("zombie", 20)],
        creature=[spawn("polar_bear", 2, 1, 2)],
    ),
    "judecca": dict(
        temp=-1.0, rain=False, downfall=0.5,
        colors=dict(fog_color=0x7A9AC8, sky_color=0x3A5A8A, water_color=0x3A5A8A, water_fog_color=0x0A1A2A),
        particle=("minecraft:snowflake", 0.1), sound=CAVE_MOOD, music="music.overworld.frozen_peaks",
        features=["hellcraft:brazier", "hellcraft:crevasse", "hellcraft:ice_crystals"],
        monster=[spawn("stray", 100, 2, 4), spawn("frostbite", 60, 1, 2), spawn("wither_skeleton", 40, 1, 2), spawn("evoker", 3, 1, 1)],
    ),
}

# no snow lies here (no snow layer at generation, no snowfall): Judecca's glassy blue plates of ice stay bare (Morhaf, 2026-12-16)
BARE = {"judecca"}

NO_ALTAR = {"acheron", "walls_of_dis", "phlegethon", "malebolge_pitch"}

# 3.7: Hellcraft's own caves (CARVERS below), only under the upper circles, where the ground stands 60 to 200 blocks
# above the bottom: deeper in the funnel there is no rock to spare, and they would open under the lairs and the pit.
DEEP_ROCK = {"dark_wood", "vestibule", "limbo", "lust", "gluttony", "greed"}
HELL_CARVERS = ["hellcraft:hollows", "hellcraft:rift"]


def make_biome(biome_id, d):
    effects = dict(d["colors"])
    effects.update(d.get("sound", {}))
    if "particle" in d:
        effects["particle"] = {"options": {"type": d["particle"][0]}, "probability": d["particle"][1]}
    effects["music"] = music(d["music"])
    exclude = {"hellcraft:altar_ruin"} if biome_id in NO_ALTAR else set()
    if biome_id in BARE:
        exclude.add("minecraft:freeze_top_layer")
    return {
        "has_precipitation": d["rain"],
        "temperature": d["temp"],
        "downfall": d["downfall"],
        "effects": effects,
        "spawners": {
            "monster": d.get("monster", []),
            "creature": d.get("creature", []),
            "ambient": [spawn("bat", 10, 8, 8)],
            "axolotls": [],
            "underground_water_creature": [],
            "water_creature": d.get("water_creature", []),
            "water_ambient": [],
            "misc": [],
        },
        "spawn_costs": {},
        "carvers": {"air": ["minecraft:cave", "minecraft:cave_extra_underground", "minecraft:canyon"]
                    + (HELL_CARVERS if biome_id in DEEP_ROCK else [])},
        "features": ordered_features(d["features"], exclude),
    }


# --------------------------------------------------------------------------------------------
# Configured & placed features

def placed(feature, *placement):
    return {"feature": feature, "placement": list(placement)}


def count(n):
    return {"type": "minecraft:count", "count": n}


def rarity(chance):
    return {"type": "minecraft:rarity_filter", "chance": chance}


IN_SQUARE = {"type": "minecraft:in_square"}
BIOME = {"type": "minecraft:biome"}


def heightmap(kind="WORLD_SURFACE_WG"):
    return {"type": "minecraft:heightmap", "heightmap": kind}


def height_range(lo, hi):
    return {"type": "minecraft:height_range",
            "height": {"type": "minecraft:uniform", "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}


def random_patch(state, tries, xz, y, on=None, survive=False):
    predicates = [{"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}]
    if on:
        predicates.append({"type": "minecraft:matching_blocks", "blocks": on, "offset": [0, -1, 0]})
    if survive:
        # only where the block could stand (sugar cane: beside water)
        predicates.append({"type": "minecraft:would_survive", "state": state})
    return {"type": "minecraft:random_patch", "config": {
        "tries": tries, "xz_spread": xz, "y_spread": y,
        "feature": {"feature": {"type": "minecraft:simple_block",
                                "config": {"to_place": {"type": "minecraft:simple_state_provider", "state": state}}},
                    "placement": [{"type": "minecraft:block_predicate_filter",
                                   "predicate": {"type": "minecraft:all_of", "predicates": predicates}}]}}}


CONFIGURED = {
    "ring_fluid": {"type": "hellcraft:ring_fluid", "config": {}},
    "dis_wall": {"type": "hellcraft:dis_wall", "config": {}},
    "gate_wall": {"type": "hellcraft:gate_wall", "config": {}},
    "pilgrim_road": {"type": "hellcraft:pilgrim_road", "config": {}},
    "secret_way": {"type": "hellcraft:secret_way", "config": {}},
    "noble_castle": {"type": "hellcraft:noble_castle", "config": {}},
    "rotting_tree": {"type": "hellcraft:rotting_tree", "config": {}},
    "suicide_tree": {"type": "hellcraft:suicide_tree", "config": {}},
    "bloated_fungus": {"type": "hellcraft:bloated_fungus", "config": {}},
    "feast_table": {"type": "hellcraft:feast_table", "config": {}},
    "coin_hill": {"type": "hellcraft:coin_hill", "config": {}},
    "sand_rock": {"type": "hellcraft:sand_rock", "config": {}},
    "malebolge_cache": {"type": "hellcraft:malebolge_cache", "config": {}},
    "vault": {"type": "hellcraft:vault", "config": {}},
    # the workings of Greed's quarry pits (GreedMineFeature: galleries timbered, shafts down to caverns, flooded mines)
    "greed_mine": {"type": "hellcraft:greed_mine", "config": {}},
    # water at the bottom of Gluttony's sinkholes, roots under their crust (GluttonySinkFeature)
    "gluttony_sink": {"type": "hellcraft:gluttony_sink", "config": {}},
    # fire at the bottom of Heresy's fissures (HeresyFissureFeature)
    "heresy_fissure": {"type": "hellcraft:heresy_fissure", "config": {}},
    "malebolge_pitch": {"type": "hellcraft:malebolge_pitch", "config": {}},
    # Greed's gold in its own rock (vanilla's gold ore only replaces stone, and Greed is blackstone and basalt)
    "ore_gold_greed": {"type": "minecraft:ore", "config": {"size": 9, "discard_chance_on_air_exposure": 0.0, "targets": [
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:deepslate"}, "state": block("deepslate_gold_ore")},
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:stone"}, "state": block("gold_ore")},
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:blackstone"}, "state": block("gold_ore")},
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:basalt"}, "state": block("gold_ore")},
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:smooth_basalt"}, "state": block("gold_ore")},
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:tuff"}, "state": block("gold_ore")}]}},
    "giant_scales": {"type": "hellcraft:giant_scales", "config": {}},
    "watchtower": {"type": "hellcraft:watchtower", "config": {}},
    "brazier": {"type": "hellcraft:brazier", "config": {}},
    "boardwalk": {"type": "hellcraft:boardwalk", "config": {}},
    "reed_bed": {"type": "hellcraft:reed_bed", "config": {}},
    "phlegyas_landing": {"type": "hellcraft:phlegyas_landing", "config": {}},
    "burning_tomb": {"type": "hellcraft:burning_tomb", "config": {}},
    "altar_ruin": {"type": "hellcraft:altar_ruin", "config": {}},
    "boulder_blackstone": {"type": "hellcraft:boulder", "config": {"state": block("blackstone")}},
    "boulder_crying_obsidian": {"type": "hellcraft:boulder", "config": {"state": block("crying_obsidian")}},
    "boulder_packed_ice": {"type": "hellcraft:boulder", "config": {"state": block("packed_ice")}},
    # vanilla's ice spikes, kept off Cocytus's braziers (ClearOfBraziersFeature)
    "ice_spike": {"type": "hellcraft:clear_of_braziers", "config": {"feature": "minecraft:ice_spike"}},
    # 26.4: a crevasse in the ice, lidded with brittle ice that gives way underfoot (CrevasseFeature)
    "crevasse": {"type": "hellcraft:crevasse", "config": {}},
    # 26.4's ice crystals, glowing on the packed ice
    "ice_crystals": random_patch(block("ice_crystal", facing="up"), 10, 4, 1, on="minecraft:packed_ice", survive=True),
    "boulder_deepslate": {"type": "hellcraft:boulder", "config": {"state": block("cobbled_deepslate")}},
    "filth_pool": {"type": "minecraft:lake", "config": {
        "fluid": {"type": "minecraft:simple_state_provider", "state": block("water", level=0)},
        "barrier": {"type": "minecraft:simple_state_provider", "state": block("mud")}}},
    "ore_gilded_blackstone": {"type": "minecraft:ore", "config": {"size": 16, "discard_chance_on_air_exposure": 0.0, "targets": [
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:blackstone"}, "state": block("gilded_blackstone")}]}},
    "cobwebs": random_patch(block("cobweb"), 24, 5, 4),
    # the Wood of the Suicides' bushes are its own thorns (3.7; were vanilla dead bushes), so breaking any makes a tree scream
    "thorns_patch": random_patch(block("hellcraft:thorns"), 8, 4, 2, survive=True),
    "crimson_roots": random_patch(block("crimson_roots"), 48, 6, 2, on="minecraft:crimson_nylium"),
    "surface_fire": random_patch(block("fire"), 48, 6, 2, on="minecraft:netherrack"),
    "surface_soul_fire": random_patch(block("soul_fire"), 48, 6, 2, on="minecraft:soul_soil"),
    "sugar_cane": random_patch(block("sugar_cane", age="0"), 24, 5, 1, survive=True),
}

PLACED = {
    "ring_fluid": placed("hellcraft:ring_fluid"),
    "dis_wall": placed("hellcraft:dis_wall"),
    "gate_wall": placed("hellcraft:gate_wall"),
    "pilgrim_road": placed("hellcraft:pilgrim_road"),
    # the secret ways down (SecretWayFeature: each chunk builds what falls in it, from SecretWays)
    "secret_way": placed("hellcraft:secret_way"),
    "noble_castle": placed("hellcraft:noble_castle"),
    "rotting_tree": placed("hellcraft:rotting_tree", rarity(2), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    # the Wood of the Suicides is a thicket: a tree every few blocks, each with thorns at its foot (SuicideTreeFeature)
    "suicide_tree": placed("hellcraft:suicide_tree", count(14), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    "bloated_fungus": placed("hellcraft:bloated_fungus", rarity(3), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    "feast_table": placed("hellcraft:feast_table", rarity(9), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    "coin_hill": placed("hellcraft:coin_hill", rarity(3), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    # (3.7: a few, now the Sands have dunes and buttes of their own; was one a chunk)
    "sand_rock": placed("hellcraft:sand_rock", rarity(5), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    "malebolge_cache": placed("hellcraft:malebolge_cache"),
    "vault": placed("hellcraft:vault", rarity(14), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    "greed_mine": placed("hellcraft:greed_mine"),
    "gluttony_sink": placed("hellcraft:gluttony_sink"),
    "heresy_fissure": placed("hellcraft:heresy_fissure"),
    "malebolge_pitch": placed("hellcraft:malebolge_pitch"),
    "ore_gold_greed": placed("hellcraft:ore_gold_greed", count(16), IN_SQUARE, height_range(-48, 110), BIOME),
    "giant_scales": placed("hellcraft:giant_scales", rarity(24), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME),
    "watchtower": placed("hellcraft:watchtower"),
    "brazier": placed("hellcraft:brazier"),
    "boardwalk": placed("hellcraft:boardwalk"),
    "reed_bed": placed("hellcraft:reed_bed", count(2), IN_SQUARE, heightmap(), BIOME),
    "phlegyas_landing": placed("hellcraft:phlegyas_landing"),
    "burning_tomb": placed("hellcraft:burning_tomb"),
    "altar_ruin": placed("hellcraft:altar_ruin", rarity(600), IN_SQUARE, heightmap(), BIOME),
    "boulder_blackstone": placed("hellcraft:boulder_blackstone", count(1), IN_SQUARE, heightmap(), BIOME),
    "boulder_crying_obsidian": placed("hellcraft:boulder_crying_obsidian", rarity(12), IN_SQUARE, heightmap(), BIOME),
    "boulder_packed_ice": placed("hellcraft:boulder_packed_ice", rarity(3), IN_SQUARE, heightmap(), BIOME),
    # as vanilla places minecraft:ice_spike
    "ice_spike": placed("hellcraft:ice_spike", count(3), IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME),
    "crevasse": placed("hellcraft:crevasse", rarity(3), IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME),
    "ice_crystals": placed("hellcraft:ice_crystals", rarity(2), IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME),
    "boulder_deepslate": placed("hellcraft:boulder_deepslate", rarity(4), IN_SQUARE, heightmap(), BIOME),
    "filth_pool": placed("hellcraft:filth_pool", rarity(6), IN_SQUARE, heightmap(), BIOME),
    "ore_gilded_blackstone": placed("hellcraft:ore_gilded_blackstone", count(10), IN_SQUARE, height_range(30, 120), BIOME),
    "ore_quartz_crust": placed("minecraft:ore_quartz", count(14), IN_SQUARE, height_range(-10, 40), BIOME),
    "limbo_birch": placed("minecraft:birch", rarity(4), IN_SQUARE, {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
                          heightmap("OCEAN_FLOOR"),
                          {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:would_survive",
                                                                                     "state": block("birch_sapling", stage=0)}},
                          BIOME),
    # on the gorge's banks and the stacks' tops (crimson nylium), never out on the blood
    "crimson_fungus": placed("minecraft:crimson_fungus", count(3), IN_SQUARE, heightmap(), BIOME,
                             {"type": "minecraft:block_predicate_filter", "predicate": {
                                 "type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": "minecraft:crimson_nylium"}}),
    "crimson_roots": placed("hellcraft:crimson_roots", count(2), IN_SQUARE, heightmap(), BIOME),
    "cobwebs": placed("hellcraft:cobwebs", count(2), IN_SQUARE, heightmap(), BIOME),
    "thorns_patch": placed("hellcraft:thorns_patch", count(2), IN_SQUARE, heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME),
    "surface_fire": placed("hellcraft:surface_fire", count(2), IN_SQUARE, heightmap(), BIOME),
    "surface_soul_fire": placed("hellcraft:surface_soul_fire", count(2), IN_SQUARE, heightmap(), BIOME),
    "surface_delta": placed("minecraft:delta", count(6), IN_SQUARE, heightmap(), BIOME),
    "surface_basalt_columns": placed("minecraft:small_basalt_columns", rarity(2), IN_SQUARE, heightmap(), BIOME),
    "surface_sculk": placed("minecraft:sculk_patch_deep_dark", count(3), IN_SQUARE, heightmap(), BIOME),
    "sugar_cane": placed("hellcraft:sugar_cane", count(8), IN_SQUARE, heightmap(), BIOME),
}


def ore_targets(stone, deepslate):
    """Vanilla's ore targets (26.3): the stone form above y 0, the deepslate form below 8, by what the rock is."""
    def rule(tag, lo, hi):
        return {"predicate_type": "minecraft:any_of", "rules": [
            {"predicate_type": "minecraft:all_of", "rules": [
                {"predicate_type": "minecraft:tag_match", "tag": "minecraft:height_specific_ore_replaceables"},
                {"predicate_type": "minecraft:height_match", "min_inclusive": lo, "max_inclusive": hi}]},
            {"predicate_type": "minecraft:all_of", "rules": [
                {"predicate_type": "minecraft:not", "rule": {"predicate_type": "minecraft:tag_match",
                                                             "tag": "minecraft:height_specific_ore_replaceables"}},
                {"predicate_type": "minecraft:tag_match", "tag": tag}]}]}
    return [{"target": rule("minecraft:stone_ore_replaceables", 0, 2031), "state": {"Name": stone}},
            {"target": rule("minecraft:deepslate_ore_replaceables", -2032, 8), "state": {"Name": deepslate}}]


def trapezoid_range(lo, hi):
    return {"type": "minecraft:height_range",
            "height": {"type": "minecraft:trapezoid", "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}


# Blood Ore (3.7, HellBlocks): small veins about half as common as diamonds, peaking near y -8, half of any vein
# touching air left out (like diamonds); three times as rich under Phlegethon, the river of blood.
CONFIGURED_37 = {
    "ore_blood": {"type": "minecraft:ore", "config": {"size": 4, "discard_chance_on_air_exposure": 0.5,
                                                      "targets": ore_targets("hellcraft:blood_ore", "hellcraft:deepslate_blood_ore")}},
    "blood_crypt": {"type": "hellcraft:blood_crypt", "config": {}},
}
PLACED_37 = {
    "ore_blood": placed("hellcraft:ore_blood", count(4), IN_SQUARE, trapezoid_range(-80, 64), BIOME),
    "ore_blood_phlegethon": placed("hellcraft:ore_blood", count(8), IN_SQUARE, height_range(-60, 40), BIOME),
    # a Blood Crypt about one chunk in 140 (BloodCryptFeature works out its depth and keeps off the lairs and the pit)
    "blood_crypt": placed("hellcraft:blood_crypt", rarity(140), BIOME),
}

# Hellcraft's caves (3.7, the upper circles only: DEEP_ROCK): the Hollows, wide low caverns deep down, and the Rifts,
# long deep cracks that stay well under the surface.
CARVERS = {
    "hollows": {
        "type": "minecraft:cave", "probability": 0.05,
        "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 4},
        "y": {"type": "minecraft:uniform", "min_inclusive": {"above_bottom": 14}, "max_inclusive": {"absolute": 16}},
        "floor_level": {"type": "minecraft:uniform", "min_inclusive": -0.9, "max_exclusive": -0.6},
        "horizontal_radius_multiplier": {"type": "minecraft:uniform", "min_inclusive": 2.0, "max_exclusive": 3.2},
        "vertical_radius_multiplier": {"type": "minecraft:uniform", "min_inclusive": 1.2, "max_exclusive": 1.8},
        "room_vertical_radius_multiplier": {"type": "minecraft:uniform", "min_inclusive": 0.6, "max_exclusive": 1.1},
        "thickness": {"type": "minecraft:trapezoid", "min": 1.0, "max": 4.0, "plateau": 1.0},
        "weird_thickness_bias": False,
    },
    "rift": {
        "type": "minecraft:canyon", "probability": 0.02,
        "y": {"type": "minecraft:uniform", "min_inclusive": {"absolute": -30}, "max_inclusive": {"absolute": 4}},
        "vertical_rotation": {"type": "minecraft:uniform", "min_inclusive": -0.08, "max_exclusive": 0.08},
        "shape": {
            "distance_factor": {"type": "minecraft:uniform", "min_inclusive": 1.0, "max_exclusive": 1.5},
            "horizontal_radius_factor": {"type": "minecraft:uniform", "min_inclusive": 0.4, "max_exclusive": 0.7},
            "thickness": {"type": "minecraft:trapezoid", "min": 2.0, "max": 5.0, "plateau": 1.0},
            "vertical_radius_center_factor": 0.0, "vertical_radius_default_factor": 1.0,
            "width_smoothness": 3, "y_scale": 4.0,
        },
    },
}

# --------------------------------------------------------------------------------------------
# Noise settings / dimension / preset

SURFACE_DENSITY = {"type": "minecraft:cache_2d", "argument": {
    "type": "hellcraft:inferno", "mode": "surface",
    "detail": {"type": "minecraft:noise", "noise": "hellcraft:surface_detail", "xz_scale": 1.0, "y_scale": 0.0}}}
Y_GRADIENT = {"type": "minecraft:y_clamped_gradient", "from_y": -64, "to_y": 320, "from_value": 8.0, "to_value": -40.0}
BASE_DENSITY = {"type": "minecraft:add", "argument1": {"type": "minecraft:mul", "argument1": 0.125, "argument2": SURFACE_DENSITY},
                "argument2": Y_GRADIENT}
JAGGED = {"type": "minecraft:mul",
          "argument1": {"type": "minecraft:cache_2d", "argument": {"type": "hellcraft:inferno", "mode": "jagged"}},
          "argument2": {"type": "minecraft:noise", "noise": "hellcraft:jagged", "xz_scale": 1.0, "y_scale": 1.0}}

NOISE_SETTINGS = {
    "sea_level": 63,
    "disable_mob_generation": False,
    "aquifers_enabled": False,
    "ore_veins_enabled": False,
    "legacy_random_source": False,
    "default_block": block("stone"),
    "default_fluid": block("air"),
    "noise": {"min_y": -64, "height": 384, "size_horizontal": 1, "size_vertical": 2},
    "noise_router": {
        "barrier": 0.0, "fluid_level_floodedness": 0.0, "fluid_level_spread": 0.0, "lava": 0.0,
        "temperature": 0.0, "vegetation": 0.0, "continents": 0.0, "erosion": 0.0, "depth": 0.0, "ridges": 0.0,
        "initial_density_without_jaggedness": BASE_DENSITY,
        "final_density": {"type": "minecraft:interpolated", "argument": {"type": "minecraft:add", "argument1": BASE_DENSITY, "argument2": JAGGED}},
        "vein_toggle": 0.0, "vein_ridged": 0.0, "vein_gap": 0.0,
    },
    "spawn_target": [{"temperature": [-1.0, 1.0], "humidity": [-1.0, 1.0], "continentalness": [-1.0, 1.0],
                      "erosion": [-1.0, 1.0], "depth": 0.0, "weirdness": [-1.0, 1.0], "offset": 0.0}],
    "surface_rule": surface_rule(),
}

DIMENSION_TYPE = {
    "ultrawarm": False, "natural": True, "piglin_safe": True, "respawn_anchor_works": False, "bed_works": False,
    "has_raids": False, "has_skylight": True, "has_ceiling": False, "coordinate_scale": 1.0,
    "ambient_light": 0.08, "fixed_time": 13400, "logical_height": 384, "effects": "minecraft:overworld",
    "infiniburn": "#minecraft:infiniburn_overworld", "min_y": -64, "height": 384,
    "monster_spawn_light_level": {"type": "minecraft:uniform", "min_inclusive": 0, "max_inclusive": 7},
    "monster_spawn_block_light_limit": 0,
}

INFERNO_GENERATOR = {"type": "minecraft:noise", "biome_source": {"type": "hellcraft:circles"}, "settings": "hellcraft:inferno"}
# 26.4: the world options a new world starts with (world/WorldOptions.DEFAULT; the create-world screen's Customize changes
# them). Written out in full, since a biome source without them is a world made before they existed (it keeps its roads).
INFERNO_GENERATOR26 = {"type": "minecraft:noise", "biome_source": {"type": "hellcraft:circles", "options": {
    "roads": False, "ground": "own", "altar_ruins": True, "wind": "own", "circle_size": 2.5}}, "settings": "hellcraft:inferno"}

CONFIGURED.update(CONFIGURED_37)
PLACED.update(PLACED_37)

# --------------------------------------------------------------------------------------------
# Biome tags

ALL = ["hellcraft:" + b for b in BIOMES]
TAGS = {
    "is_overworld": ALL,
    "has_structure/stronghold": ALL,
    "stronghold_biased_to": ["hellcraft:limbo", "hellcraft:greed", "hellcraft:heresy"],
    "has_structure/mineshaft": [b for b in ALL if b not in ("hellcraft:acheron", "hellcraft:phlegethon")],
    # the Dark Wood is where pilgrims get ready: villages with farms, fletchers and librarians
    "has_structure/village_plains": ["hellcraft:limbo", "hellcraft:dark_wood"],
    "has_structure/village_taiga": ["hellcraft:dark_wood"],
    "has_structure/trail_ruins": ["hellcraft:limbo"],
    "has_structure/ruined_portal_nether": ["hellcraft:heresy", "hellcraft:burning_sands"],
    "has_structure/bastion_remnant": ["hellcraft:greed"],
    "has_structure/desert_pyramid": ["hellcraft:burning_sands"],
    "has_structure/swamp_hut": ["hellcraft:styx"],
    "has_structure/igloo": ["hellcraft:cocytus"],
    "has_structure/ancient_city": ["hellcraft:malebolge", "hellcraft:malebolge_blight", "hellcraft:malebolge_pitch"],
    "allows_surface_slime_spawns": ["hellcraft:gluttony", "hellcraft:styx"],
    "without_patrol_spawns": ALL,
    "without_zombie_sieges": ALL,
    "without_wandering_trader_spawns": [b for b in ALL if b not in ("hellcraft:limbo", "hellcraft:dark_wood")],
    "increased_fire_burnout": ["hellcraft:wood_of_suicides", "hellcraft:dark_wood"],
    "snow_golem_melts": ["hellcraft:heresy", "hellcraft:phlegethon", "hellcraft:burning_sands", "hellcraft:walls_of_dis",
                         "hellcraft:malebolge_pitch"],
    "more_frequent_drowned_spawns": ["hellcraft:styx", "hellcraft:acheron"],
}


def main():
    for sub in ["worldgen/biome", "worldgen/configured_feature", "worldgen/placed_feature", "worldgen/noise_settings",
                "worldgen/noise", "worldgen/world_preset", "dimension_type"]:
        shutil.rmtree(os.path.join(HC, sub), ignore_errors=True)
    shutil.rmtree(os.path.join(MC, "tags", "worldgen", "biome"), ignore_errors=True)
    shutil.rmtree(os.path.join(MC, "dimension"), ignore_errors=True)
    shutil.rmtree(os.path.join(MC, "tags", "worldgen", "world_preset"), ignore_errors=True)

    for biome_id, d in BIOMES.items():
        write(os.path.join(HC, "worldgen", "biome", biome_id + ".json"), make_biome(biome_id, d))
    for name, cfg in CONFIGURED.items():
        write(os.path.join(HC, "worldgen", "configured_feature", name + ".json"), cfg)
    for name, pf in PLACED.items():
        write(os.path.join(HC, "worldgen", "placed_feature", name + ".json"), pf)

    used = {f for lst in CANON.values() for f in lst if f.startswith("hellcraft:")}
    missing = [f for f in used if f.split(":")[1] not in PLACED]
    if missing:
        raise SystemExit("placed features without definitions: %s" % missing)

    write(os.path.join(HC, "worldgen", "noise", "surface_detail.json"), {"firstOctave": -8, "amplitudes": [1.0, 1.0, 0.6, 0.3, 0.15]})
    write(os.path.join(HC, "worldgen", "noise", "jagged.json"), {"firstOctave": -5, "amplitudes": [1.0, 0.8, 0.5]})
    write(os.path.join(HC, "worldgen", "noise_settings", "inferno.json"), NOISE_SETTINGS)
    write(os.path.join(HC, "dimension_type", "inferno.json"), DIMENSION_TYPE)
    write(os.path.join(HC, "worldgen", "world_preset", "inferno.json"), {"dimensions": {
        "minecraft:overworld": {"type": "hellcraft:inferno", "generator": INFERNO_GENERATOR},
        # the Forge of Dis: the Nether built from scratch (gen_realms.py, ForgeGeometry.java)
        "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {
            "type": "minecraft:noise", "biome_source": {"type": "hellcraft:forge"}, "settings": "hellcraft:forge"}},
        "minecraft:the_end": {"type": "minecraft:the_end", "generator": {
            "type": "minecraft:noise", "biome_source": {"type": "minecraft:the_end"}, "settings": "minecraft:end"}},
    }})
    # "World Type: Inferno" on the Create World screen (single player) / level-type=hellcraft:inferno (servers)
    write(os.path.join(MC, "tags", "worldgen", "world_preset", "normal.json"), {"replace": False, "values": ["hellcraft:inferno"]})
    for tag, values in TAGS.items():
        write(os.path.join(MC, "tags", "worldgen", "biome", tag + ".json"), {"replace": False, "values": values})
    print("Generated %d biomes, %d configured and %d placed features." % (len(BIOMES), len(CONFIGURED), len(PLACED)))


# --------------------------------------------------------------------------------------------
# Minecraft 26.3. The data formats changed a lot in 26.x (environment attributes, material rules,
# inline feature configs, new block state and density function syntax), so the definitions above
# are translated here rather than duplicated.

ROOT26 = os.path.join(os.path.dirname(__file__), "..", "versions", "26.4", "src", "main", "resources", "data")


def is_state(o):
    return isinstance(o, dict) and "Name" in o and set(o) <= {"Name", "Properties"}


def state26(o):
    """Block state: a bare id for the default state, else {id, properties}."""
    if "Properties" in o:
        return {"id": o["Name"], "properties": o["Properties"]}
    return o["Name"]


def provider26(o):
    """Block state provider: a simple provider is written as the state itself, always in map form."""
    if o.get("type") == "minecraft:simple_state_provider":
        s = state26(o["state"])
        return {"id": s} if isinstance(s, str) else s
    if o.get("type") == "minecraft:weighted_state_provider":
        return {"type": "minecraft:weighted",
                "entries": [{"data": provider26({"type": "minecraft:simple_state_provider", "state": e["data"]}), "weight": e["weight"]}
                            for e in o["entries"]]}
    raise SystemExit("unknown state provider %s" % o)


def states26(o):
    """Converts every block state in a tree (surface rules, predicates)."""
    if is_state(o):
        return state26(o)
    if isinstance(o, dict):
        return {k: states26(v) for k, v in o.items()}
    if isinstance(o, list):
        return [states26(v) for v in o]
    return o


def upscale26(inner, xz=4, y=8):
    """26.4's "upscale" (was "interpolated"): sampled every xz by y blocks, linearly interpolated between."""
    return {"type": "minecraft:upscale", "input": inner,
            "x": {"cell_size": xz, "mode": "interpolate_linear"},
            "y": {"cell_size": y, "mode": "interpolate_linear"},
            "z": {"cell_size": xz, "mode": "interpolate_linear"}}


def density26(o):
    if not isinstance(o, dict):
        return o
    t = o["type"]
    if t in ("minecraft:add", "minecraft:mul", "minecraft:min", "minecraft:max"):
        return {"type": t, "left": density26(o["argument1"]), "right": density26(o["argument2"])}
    if t == "minecraft:cache_2d":
        # a column-constant function: sample it at one height and cache it
        return {"type": "minecraft:cache", "input": {"type": "minecraft:slice", "axis": "y", "coordinate": 0,
                                                      "input": density26(o["argument"])}}
    if t == "minecraft:y_clamped_gradient":
        return {"type": "minecraft:gradient", "axis": "y", "from_coordinate": o["from_y"], "from_value": o["from_value"],
                "to_coordinate": o["to_y"], "to_value": o["to_value"]}
    if t == "minecraft:interpolated":
        # the old noise settings used size_horizontal 1 and size_vertical 2: 4x8 block cells (26.4: "upscale")
        return upscale26(density26(o["argument"]))
    if t == "minecraft:noise":
        return dict(o)
    if t == "hellcraft:inferno":
        if o["mode"] != "surface":
            return dict(o)
        # 26.x density functions can't easily take inputs, so the column terms come from Java and the
        # detail noise is mixed in here, exactly like InfernoGeometry.surfaceHeight:
        # base + detail_amplitude * n + ridge_amplitude * (1 - |n|)^3
        n = density26(o["detail"])
        col = lambda mode: {"type": "hellcraft:inferno", "mode": mode}
        ridge = {"type": "minecraft:cube", "input": {"type": "minecraft:sub", "left": 1.0, "right": {"type": "minecraft:abs", "input": n}}}
        return {"type": "minecraft:add", "left": col("base"), "right": {
            "type": "minecraft:add",
            "left": {"type": "minecraft:mul", "left": col("detail_amplitude"), "right": n},
            "right": {"type": "minecraft:mul", "left": col("ridge_amplitude"), "right": ridge}}}
    raise SystemExit("unknown density function %s" % t)


def color(c):
    return "#%06x" % c


def spawn26(e):
    count = e["minCount"] if e["minCount"] == e["maxCount"] else \
        {"type": "minecraft:uniform", "min_inclusive": e["minCount"], "max_inclusive": e["maxCount"]}
    return {"type": e["type"], "count": count, "weight": e["weight"]}


FIRE_BURNOUT = set(TAGS["increased_fire_burnout"])
# Biomes where monsters spawn much more sparsely (26.3): single mobs plus a spawn "energy budget",
# the mechanism vanilla uses to keep the Soul Sand Valley thin
CALM_BIOMES26 = {"dark_wood", "vestibule", "acheron", "limbo"}
GOLEM_MELTS = set(TAGS["snow_golem_melts"])


def make_biome26(biome_id, d):
    old = make_biome(biome_id, d)
    colors = d["colors"]
    attrs = {
        "minecraft:visual/fog_color": color(colors["fog_color"]),
        "minecraft:visual/sky_color": color(colors["sky_color"]),
        "minecraft:visual/water_fog_color": color(colors["water_fog_color"]),
        "minecraft:audio/background_music": {"default": HELL_MUSIC(BIOME_MUSIC[biome_id])},
    }
    sound = hell_sounds(d.get("sound", {}))
    ambient = {}
    if "mood_sound" in sound:
        ambient["mood"] = sound["mood_sound"]
    if "ambient_sound" in sound:
        ambient["loop"] = sound["ambient_sound"]
    if "additions_sound" in sound:
        ambient["additions"] = sound["additions_sound"]
    if ambient:
        attrs["minecraft:audio/ambient_sounds"] = ambient
    if "fog" in d:
        # (start, end) in blocks: Limbo's mist, the Fen's fog
        attrs["minecraft:visual/fog_start_distance"] = float(d["fog"][0])
        attrs["minecraft:visual/fog_end_distance"] = float(d["fog"][1])
    if "particle" in d:
        attrs["minecraft:visual/ambient_particles"] = {
            "argument": [{"particle": {"type": d["particle"][0]}, "probability": d["particle"][1]}], "modifier": "append"}
    spawns = {cat: [spawn26(e) for e in entries] for cat, entries in old["spawners"].items() if entries}
    costs = {}
    if biome_id in CALM_BIOMES26:
        # the upper circles players cross first: monsters come alone and keep their distance from each other
        for e in spawns.get("monster", []):
            e["count"] = 1
            costs[e["type"]] = {"charge": 0.7, "energy_budget": 0.15}
    if biome_id == "lust":
        # breezes are a rare sight in the hurricane, alone and far apart: their wind charges on top of the gusts
        # threw players about far too much
        for e in spawns.get("monster", []):
            if e["type"] == "minecraft:breeze":
                e["weight"] = 6
                e["count"] = 1
                costs["minecraft:breeze"] = {"charge": 1.0, "energy_budget": 0.12}
    attrs["minecraft:gameplay/natural_mob_spawns"] = {
        "argument": {"spawn_costs": costs, "spawns_by_category": spawns}, "modifier": "overlay"}
    attrs["minecraft:gameplay/can_pillager_patrol_spawn"] = False
    ident = "hellcraft:" + biome_id
    if ident in FIRE_BURNOUT:
        attrs["minecraft:gameplay/increased_fire_burnout"] = True
    if ident in GOLEM_MELTS:
        attrs["minecraft:gameplay/snow_golem_melts"] = True
    effects = {"water_color": color(colors["water_color"])}
    for key in ("grass_color", "foliage_color"):
        if key in colors:
            effects[key] = color(colors[key])
    if "grass_color_modifier" in colors:
        effects["grass_color_modifier"] = colors["grass_color_modifier"]
    return {
        "attributes": attrs,
        "carvers": old["carvers"]["air"],
        "downfall": old["downfall"],
        "effects": effects,
        "features": old["features"],
        "has_precipitation": old["has_precipitation"],
        "temperature": old["temperature"],
    }


AIR26 = {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"}


def trapezoid(spread):
    return {"type": "minecraft:trapezoid", "min": -spread, "max": spread, "plateau": 0}


def feature26(name, cfg):
    t = cfg["type"]
    c = cfg["config"]
    if t.startswith("hellcraft:"):
        out = {"type": t}
        if "state" in c:
            out["state"] = state26(c["state"])
        if "feature" in c:
            out["feature"] = c["feature"]
        return out
    if t == "minecraft:random_patch":
        # random patches are now a simple feature plus placement (see patch26)
        return {"type": "minecraft:simple_block", "to_place": provider26(c["feature"]["feature"]["config"]["to_place"])}
    if t == "minecraft:lake":
        return {"type": t, "barrier": provider26(c["barrier"]), "fluid": provider26(c["fluid"]),
                "can_place_feature": {"type": "minecraft:true"},
                "can_replace_with_air_or_fluid": {"type": "minecraft:not", "predicate": {
                    "type": "minecraft:matching_block_tag", "tag": "minecraft:features_cannot_replace"}},
                "can_replace_with_barrier": {"type": "minecraft:not", "predicate": {
                    "type": "minecraft:matching_block_tag", "tag": "minecraft:lava_pool_stone_cannot_replace"}}}
    if t == "minecraft:ore":
        return {"type": t, "discard_chance_on_air_exposure": c["discard_chance_on_air_exposure"], "size": c["size"],
                "targets": [{"state": state26(x["state"]), "target": x["target"]} for x in c["targets"]]}
    if t == "minecraft:tree":
        dirt = provider26(c["dirt_provider"])
        return {"type": t,
                "below_trunk_provider": {"type": "minecraft:rule_based", "rules": [{
                    "if_true": {"type": "minecraft:not", "predicate": {
                        "type": "minecraft:matching_block_tag", "tag": "minecraft:cannot_replace_below_tree_trunk"}},
                    "then": dirt}]},
                "decorators": c["decorators"],
                "foliage_placer": c["foliage_placer"],
                "foliage_provider": provider26(c["foliage_provider"]),
                "ignore_vines": c["ignore_vines"],
                "minimum_size": c["minimum_size"],
                "trunk_placer": c["trunk_placer"],
                "trunk_provider": provider26(c["trunk_provider"])}
    raise SystemExit("unknown feature type %s (%s)" % (t, name))


def placed26(name, pf):
    placement = states26(pf["placement"])
    cfg = CONFIGURED.get(pf["feature"].split(":")[1]) if pf["feature"].startswith("hellcraft:") else None
    if cfg and cfg["type"] == "minecraft:random_patch":
        c = cfg["config"]
        predicates = [AIR26] + [states26(p) for p in c["feature"]["placement"][0]["predicate"]["predicates"][1:]]
        placement += [count(c["tries"]),
                      {"type": "minecraft:offset", "x": trapezoid(c["xz_spread"]), "y": trapezoid(c["y_spread"]),
                       "z": trapezoid(c["xz_spread"])},
                      {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": predicates}}]
    return {"feature": pf["feature"], "placement": placement}


def noise26(first_octave, amplitudes, base_amplitude):
    return {"amplitude_modifiers": amplitudes, "base_amplitude": base_amplitude, "base_octave": first_octave,
            "octave_count": len(amplitudes)}


SURFACE_HEIGHT26 = density26(SURFACE_DENSITY)


def recipes26(shared):
    """Circles with their own terrain recipe (Greed, world/terrain/GreedTerrain): keep * shared + recipe, the recipe
    sampled per block (InfernoDensity's "recipe" mode) so its terraces and galleries keep their edges."""
    keep = density26({"type": "minecraft:cache_2d", "argument": {"type": "hellcraft:inferno", "mode": "keep"}})
    return {"type": "minecraft:add", "left": {"type": "minecraft:mul", "left": keep, "right": shared},
            "right": {"type": "hellcraft:inferno", "mode": "recipe"}}


def noise_settings26():
    old = NOISE_SETTINGS["noise_router"]
    return {
        "default_fluid": state26(NOISE_SETTINGS["default_fluid"]),
        "disable_mob_generation": False,
        "legacy_random_source": False,
        "material_rule": states26(NOISE_SETTINGS["surface_rule"]),
        "noise": {"height": 384, "min_y": -64},
        "noise_router": {
            # the surface rules' "above preliminary surface" reads this: the funnel's own surface height
            "chunk_surface_level": SURFACE_HEIGHT26,
            "continents": 0.0, "depth": 0.0, "erosion": 0.0,
            "final_density": recipes26(density26(old["final_density"])),
            "ridges": 0.0, "temperature": 0.0, "vegetation": 0.0,
        },
        "sea_level": NOISE_SETTINGS["sea_level"],
        "spawn_target": [],
    }


NIGHTMARE_BED = {"can_set_spawn": "never", "can_sleep": "never", "destroy_on_use": True}

DIMENSION_TYPE26 = {
    "ambient_light": DIMENSION_TYPE["ambient_light"],
    "attributes": {
        "minecraft:audio/ambient_sounds": {"mood": HELL_MOOD},
        "minecraft:audio/background_music": {"default": HELL_MUSIC("dark_wood", 1200, 4800)},
        # bed_works: false -- beds explode, as in the Nether
        "minecraft:gameplay/bed_rule": NIGHTMARE_BED,
        "minecraft:gameplay/straw_bed_rule": NIGHTMARE_BED,
        "minecraft:gameplay/respawn_anchor_works": False,
        "minecraft:gameplay/can_start_raid": False,
        # piglin_safe: true
        "minecraft:gameplay/piglins_zombify": False,
        "minecraft:gameplay/nether_portal_spawns_piglin": True,
        # a little light even where no sky or torch reaches (vanilla's overworld is pure black: #000000; 3.6 had #0a0a0a)
        "minecraft:visual/ambient_light_color": "#181214",
        "minecraft:visual/cloud_color": "#ccffffff",
        "minecraft:visual/cloud_height": 192.33,
        "minecraft:visual/fog_color": "#c0d8ff",
        "minecraft:visual/sky_color": "#78a7ff",
    },
    "coordinate_scale": 1.0,
    # eternal dusk: Landmarks stops the clock at 13400 when the world is created
    "default_clock": "minecraft:overworld",
    "has_ceiling": False,
    "has_ender_dragon_fight": False,
    "has_skylight": True,
    "height": 384,
    "infiniburn": "#minecraft:infiniburn_overworld",
    "logical_height": 384,
    "min_y": -64,
    "monster_spawn_block_light_limit": 0,
    "monster_spawn_light_level": DIMENSION_TYPE["monster_spawn_light_level"],
    # the overworld's timelines, but with our own villager routine (see VILLAGER_SCHEDULE26)
    "timelines": "#hellcraft:in_inferno",
}

# Villagers take their routine from a timeline, and Landmarks stops the overworld clock at dusk: under vanilla's
# schedule they would rest forever and never take a job. So the Inferno's villagers keep their own clock
# (hellcraft:villager_day, which nothing pauses) with a short ten-minute day: work, then meet at the bell, then
# idle. Idle matters: it is the only time vanilla villagers make love, so without it they never breed.
# Villages.java adds regular restocks.
VILLAGER_CLOCK26 = {}
VILLAGER_SCHEDULE26 = {
    "clock": "hellcraft:villager_day",
    "period_ticks": 12000,
    "tracks": {
        "minecraft:gameplay/villager_activity": {"keyframes": [
            {"ticks": 0, "value": "minecraft:work"}, {"ticks": 7000, "value": "minecraft:meet"},
            {"ticks": 8400, "value": "minecraft:idle"}]},
        "minecraft:gameplay/baby_villager_activity": {"keyframes": [
            {"ticks": 0, "value": "minecraft:play"}, {"ticks": 6000, "value": "minecraft:idle"},
            {"ticks": 8400, "value": "minecraft:play"}]},
    },
}
# Hell's light (3.7, "not so dark, it's always night"): the clock stands at 13400, where vanilla's day timeline has
# already dimmed the sky light to its night floor (factor 0.24, tinted moonlight blue), so the Inferno was as dark as a
# moonless night, and darker still under shader packs. This timeline, after minecraft:day, keeps vanilla's curve but
# raises the night's floor to 0.42 (the maximum of the two, so a world whose clock runs still gets a full day) and turns
# the night's tint to an ember glow. Light levels, and so monster spawning, are untouched: only how bright the light looks.
# Shader packs (Iris) ignore that factor: they light the world by where the sun is, and at 13400 vanilla's sun stands 10
# degrees under the horizon, so every pack drew a moonless night. So the sun is held low over the horizon instead
# (HELL_SUN degrees from noon, 90 = on the horizon), from the moment vanilla's would sink past it until dawn: packs draw a
# red, low-sun dusk with real light. The clock itself stays at 13400, so sky light levels, monster spawning and burning
# are as before; vanilla's own look doesn't use the sun's angle for light, only to draw it.
HELL_SUN = 74.0


def _bezier_ease(x, x1=0.362, y1=0.241, x2=0.638, y2=0.759):
    """vanilla's cubic_bezier ease (the day timeline's sun_angle): y for x along the curve."""
    def at(t, a, b):
        return 3 * (1 - t) ** 2 * t * a + 3 * (1 - t) * t * t * b + t ** 3
    lo, hi = 0.0, 1.0
    for _ in range(60):
        mid = (lo + hi) / 2
        if at(mid, x1, x2) < x:
            lo = mid
        else:
            hi = mid
    return at((lo + hi) / 2, y1, y2)


def _held_angles(offset):
    """Keyframes for the sun (offset 0) or moon (180): vanilla's eased turn, held at HELL_SUN (+ offset) through the night."""
    keys = []
    for t in range(0, 24000, 250):
        sun = 360.0 * _bezier_ease(((t - 6000) % 24000) / 24000.0)
        if HELL_SUN <= sun < 262.0:
            sun = HELL_SUN
        keys.append({"ticks": t, "value": round(sun + offset, 2)})
    # noon: the turn starts again from 0 (vanilla keeps two keyframes on tick 6000 for the jump)
    i = next(k for k, key in enumerate(keys) if key["ticks"] == 6000)
    keys.insert(i, {"ticks": 6000, "value": 360.0 + offset})
    keys[i + 1]["value"] = 0.0 + offset
    return keys


HELL_LIGHT26 = {
    "clock": "minecraft:overworld",
    "period_ticks": 24000,
    "tracks": {
        "minecraft:visual/sun_angle": {"keyframes": _held_angles(0.0)},
        "minecraft:visual/moon_angle": {"keyframes": _held_angles(180.0)},
        "minecraft:visual/sky_light_factor": {"modifier": "maximum", "keyframes": [
            {"ticks": 0, "value": 0.42}, {"ticks": 12000, "value": 0.42}]},
        "minecraft:visual/sky_light_color": {"keyframes": [
            {"ticks": 730, "value": "#ffffff"}, {"ticks": 11270, "value": "#ffffff"},
            {"ticks": 13140, "value": "#f0b49a"}, {"ticks": 22860, "value": "#f0b49a"}]},
    },
}
IN_INFERNO26 = {"values": ["hellcraft:villager_schedule", "minecraft:day", "hellcraft:hell_light", "minecraft:moon",
                           "minecraft:early_game"]}

# Biome tags that became environment attributes in 26.x
TAGS26_DROPPED = {"without_patrol_spawns", "increased_fire_burnout", "snow_golem_melts",
                  # no strongholds in the Inferno since Phase 7: the only way into Paradiso is from Purgatory's summit
                  # (vanilla's stronghold tag is #is_overworld, so the circles leave that tag too)
                  "is_overworld", "has_structure/stronghold", "stronghold_biased_to"}


def main26():
    sys.path.insert(0, os.path.dirname(__file__))
    import gen_realms
    hc = os.path.join(ROOT26, "hellcraft")
    mc = os.path.join(ROOT26, "minecraft")
    for sub in ["worldgen/biome", "worldgen/feature", "worldgen/placed_feature", "worldgen/noise_settings",
                "worldgen/noise", "worldgen/world_preset", "worldgen/carver", "dimension_type"]:
        shutil.rmtree(os.path.join(hc, sub), ignore_errors=True)
    shutil.rmtree(os.path.join(mc, "tags", "worldgen"), ignore_errors=True)

    for biome_id, d in BIOMES.items():
        write(os.path.join(hc, "worldgen", "biome", biome_id + ".json"), make_biome26(biome_id, d))
    for name, cfg in CONFIGURED.items():
        write(os.path.join(hc, "worldgen", "feature", name + ".json"), feature26(name, cfg))
    for name, pf in PLACED.items():
        write(os.path.join(hc, "worldgen", "placed_feature", name + ".json"), placed26(name, pf))
    for name, carver in CARVERS.items():
        write(os.path.join(hc, "worldgen", "carver", name + ".json"), carver)
    # base_amplitude is the overall scale (the old format derived it from the octave count)
    write(os.path.join(hc, "worldgen", "noise", "surface_detail.json"), noise26(-8, [1.0, 1.0, 0.6, 0.3, 0.15], 1.0))
    write(os.path.join(hc, "worldgen", "noise", "jagged.json"), noise26(-5, [1.0, 0.8, 0.5], 0.95))
    write(os.path.join(hc, "worldgen", "noise_settings", "inferno.json"), noise_settings26())
    write(os.path.join(hc, "dimension_type", "inferno.json"), DIMENSION_TYPE26)
    write(os.path.join(hc, "timeline", "villager_schedule.json"), VILLAGER_SCHEDULE26)
    write(os.path.join(hc, "timeline", "hell_light.json"), HELL_LIGHT26)
    write(os.path.join(hc, "world_clock", "villager_day.json"), VILLAGER_CLOCK26)
    write(os.path.join(hc, "tags", "timeline", "in_inferno.json"), IN_INFERNO26)
    write(os.path.join(hc, "worldgen", "world_preset", "inferno.json"), {"dimensions": {
        "minecraft:overworld": {"type": "hellcraft:inferno", "generator": INFERNO_GENERATOR26},
        "minecraft:the_end": {"type": "minecraft:the_end", "generator": {
            "type": "minecraft:noise", "biome_source": {"type": "minecraft:the_end"}, "settings": "minecraft:end"}},
        # the Forge of Dis: the Nether built from scratch (gen_realms.py, ForgeGeometry.java)
        "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {
            "type": "minecraft:noise", "biome_source": {"type": "hellcraft:forge"}, "settings": "hellcraft:forge"}},
        # Purgatory and Paradiso (Phase 7, gen_realms.py)
        "hellcraft:purgatory": {"type": "hellcraft:purgatory", "generator": gen_realms.purgatory_generator()},
        "hellcraft:paradiso": {"type": "hellcraft:paradiso", "generator": gen_realms.paradiso_generator()},
    }})
    write(os.path.join(mc, "tags", "worldgen", "world_preset", "normal.json"), {"replace": False, "values": ["hellcraft:inferno"]})
    for tag, values in TAGS.items():
        if tag not in TAGS26_DROPPED:
            write(os.path.join(mc, "tags", "worldgen", "biome", tag + ".json"), {"replace": False, "values": values})
    print("Generated %d biomes, %d features and %d placed features for 26.4." % (len(BIOMES), len(CONFIGURED), len(PLACED)))
    # the Nether, Purgatory and Paradiso (their features live in the same folders this function just cleared)
    gen_realms.main()
    import gen_advancements
    gen_advancements.main()


if __name__ == "__main__":
    if "--26.4" in sys.argv or "--26.3" in sys.argv:
        main26()
    else:
        main()
