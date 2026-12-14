#!/usr/bin/env python3
"""Dante's Journey: Hellcraft's advancement tab (Minecraft 26.3).

Run from the repo root:  python3 tools/gen_advancements.py   (gen_worldgen.py --26.3 runs it too)

Places are reached with vanilla location criteria on Hellcraft's biomes; deeds (a guardian slain, a P
burned, Lucifer cast down) use a single "done" criterion of type minecraft:impossible, which the mod
awards from code (util/Journey.java).
"""
import json
import os

OUT = os.path.join(os.path.dirname(__file__), "..", "versions", "26.4", "src", "main", "resources", "data", "hellcraft",
                   "advancement", "journey")


def icon(item, model=None):
    i = {"id": item}
    if model:
        i["components"] = {"minecraft:item_model": model}
    return i


def at_biomes(*biomes):
    """One criterion per biome (any of them is enough)."""
    criteria = {}
    for b in biomes:
        criteria[b.split(":")[1]] = {
            "trigger": "minecraft:location",
            "conditions": {"player": {"type": "minecraft:entity_properties", "entity": "this",
                                      "predicate": {"minecraft:location": {"biomes": b}}}},
        }
    return criteria, [list(criteria)]


def holding(*items):
    """Carrying any one of these items (the vanilla inventory_changed trigger; no code needed)."""
    return {"got": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": list(items)}]}}}, [["got"]]


def holding_all(*items):
    """Carrying every one of these items at once."""
    return ({"got": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": i} for i in items]}}},
            [["got"]])


def deed():
    return {"done": {"trigger": "minecraft:impossible"}}, [["done"]]


def write(name, parent, title, description, ico, criteria, frame="task", hidden=False, root=False):
    crit, req = criteria
    display = {
        "icon": ico,
        "title": {"text": title},
        "description": {"text": description},
        "frame": frame,
    }
    if root:
        display["background"] = "minecraft:block/blackstone"
        display["show_toast"] = False
        display["announce_to_chat"] = False
    if hidden:
        display["hidden"] = True
    adv = {}
    if parent:
        adv["parent"] = "hellcraft:journey/" + parent
    adv.update({"criteria": crit, "display": display, "requirements": req})
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + ".json"), "w") as f:
        json.dump(adv, f, indent=2)
        f.write("\n")
    return name


# Hellcraft's own gear (blood/HellWeapons, blood/BloodArmour item ids)
WEAPONS = ["bloodletter", "reaper_of_minos", "tithe_axe", "blood_pickaxe"]
ARMOUR = ["blood_helmet", "blood_chestplate", "blood_leggings", "blood_boots"]


def main():
    for old in os.listdir(OUT) if os.path.isdir(OUT) else []:
        os.remove(os.path.join(OUT, old))
    n = 0

    def w(*args, **kwargs):
        nonlocal n
        n += 1
        return write(*args, **kwargs)

    # the root is granted the moment you set foot in the Inferno
    w("root", None, "Dante's Journey", "Abandon all hope, ye who enter here.",
      icon("minecraft:crying_obsidian"), ({"tick": {"trigger": "minecraft:tick"}}, [["tick"]]), root=True)
    w("dark_wood", "root", "Midway Upon the Journey", "Enter the Dark Wood, where Hell begins",
      icon("minecraft:dark_oak_sapling"), at_biomes("hellcraft:dark_wood", "hellcraft:vestibule", "hellcraft:acheron"))

    circles = [
        ("limbo", "The First Circle", "Reach Limbo, the first circle", "minecraft:gray_candle", ["limbo"]),
        ("lust", "The Second Circle", "Reach Lust, the second circle", "minecraft:pink_petals", ["lust"]),
        ("gluttony", "The Third Circle", "Reach Gluttony, the third circle", "minecraft:rotten_flesh", ["gluttony"]),
        ("greed", "The Fourth Circle", "Reach Greed, the fourth circle", "minecraft:gold_block", ["greed"]),
        ("wrath", "The Fifth Circle", "Reach the river Styx in Wrath, the fifth circle", "minecraft:mud", ["styx"]),
        ("heresy", "The Sixth Circle", "Pass the Walls of Dis into Heresy, the sixth circle",
         "minecraft:soul_lantern", ["walls_of_dis", "heresy"]),
        ("violence", "The Seventh Circle", "Reach Violence, the seventh circle",
         "minecraft:magma_block", ["phlegethon", "wood_of_suicides", "burning_sands"]),
        ("fraud", "The Eighth Circle", "Reach Malebolge (Fraud), the eighth circle", "minecraft:black_concrete_powder",
         ["malebolge", "malebolge_blight", "malebolge_pitch", "well_of_giants"]),
        ("treachery", "The Ninth Circle", "Reach the frozen lake of Cocytus (Treachery), the ninth circle", "minecraft:blue_ice", ["cocytus"]),
        ("judecca", "Judecca", "Reach Judecca, where Lucifer is frozen at the centre", "minecraft:packed_ice", ["judecca"]),
    ]
    parent = "dark_wood"
    for key, title, desc, item, biomes in circles:
        parent = w(key, parent, title, desc, icon(item), at_biomes(*["hellcraft:" + b for b in biomes]))

    w("lucifer", "judecca", "Lucifer Cast Down", "Defeat Lucifer in all three phases",
      icon("minecraft:stick", "hellcraft:lucifer_emperor"), deed(), frame="challenge")
    w("purgatory", "lucifer", "To Rebehold the Stars", "Climb out of Hell to Purgatory",
      icon("minecraft:light_blue_stained_glass"), deed(), frame="goal")
    w("first_p", "purgatory", "The First Terrace", "Prestige once at a Blood Altar",
      icon("minecraft:feather"), deed(), frame="goal")
    w("purified", "first_p", "Pure and Ready to Rise", "Reach max prestige (7 of 7)",
      icon("minecraft:nether_star"), deed(), frame="challenge")

    guardians = [
        ("minos", "Judge of the Damned", "Defeat Minos, a guardian boss", "limbo"),
        ("cerberus", "Three Throats", "Defeat Cerberus, a guardian boss", "gluttony"),
        ("plutus", "Pape Satàn, Pape Satàn Aleppe", "Defeat Plutus, a guardian boss", "greed"),
        ("phlegyas", "Now Art Thou Caught", "Defeat Phlegyas, the ferryman of the Styx, a guardian boss", "wrath"),
        ("furies", "Turn Thy Back", "Defeat the Furies at the Walls of Dis, Medusa and all, a guardian boss", "heresy"),
        ("farinata", "Who Were Thine Ancestors?", "Defeat Farinata in his burning tomb, a guardian boss", "heresy"),
        ("minotaur", "The Infamy of Crete", "Defeat the Minotaur, a guardian boss", "violence"),
        ("geryon", "The Face of a Just Man", "Defeat Geryon, a guardian boss", "fraud"),
    ]
    plain_icons = {"phlegyas": "minecraft:dark_oak_boat", "furies": "minecraft:wither_rose", "farinata": "minecraft:campfire"}
    for gid, title, desc, parent in guardians:
        ico = icon(plain_icons[gid]) if gid in plain_icons else icon("minecraft:stick", "hellcraft:guardian_" + gid)
        w("guardian_" + gid, parent, title, desc, ico, deed(), frame="goal")
    w("unbound", "lucifer", "Unbound", "Defeat a guardian Unbound: they wake stronger for souls who cast Lucifer down",
      icon("minecraft:iron_chain"), deed(), frame="challenge")
    w("champion", "limbo", "Champion of the Circle", "Defeat a circle's champion, a named monster with dangerous powers",
      icon("minecraft:golden_sword"), deed())
    w("hellish", "root", "HELLISH", "Reach the HELLISH style rank in a boss fight",
      icon("minecraft:blaze_powder"), deed(), frame="challenge")

    w("forge", "root", "The Forge of Dis", "Enter the Nether",
      icon("minecraft:anvil"), ({"entered": {"trigger": "minecraft:changed_dimension", "conditions": {"to": "minecraft:the_nether"}}},
                                [["entered"]]))
    w("cyclops", "forge", "One Eye Shut", "Defeat a Cyclops in the Forge of Dis",
      icon("minecraft:ender_eye"), deed())
    w("infernal", "forge", "Tempered in Dis", "Temper blood gear into its infernal form at the Hellforge",
      icon("hellcraft:infernal_bloodletter"),
      holding(*["hellcraft:infernal_" + i for i in WEAPONS + ARMOUR]), frame="goal")
    w("guardian_vulcan", "forge", "Hammer of the Gods", "Defeat Vulcan at the Great Forge in the Nether",
      icon("minecraft:stick", "hellcraft:guardian_vulcan"), deed(), frame="challenge")

    spheres = ["moon", "mercury", "venus", "sun", "mars", "jupiter", "saturn", "fixed_stars", "primum_mobile", "empyrean"]
    w("paradiso", "purgatory", "Paradiso", "Rise from Purgatory's summit into Paradiso",
      icon("minecraft:glowstone"), at_biomes(*["hellcraft:paradiso_" + s for s in spheres]), frame="goal")
    w("seraph", "paradiso", "The Seraph Falls", "Face the Seraph in the Primum Mobile and win",
      icon("hellcraft:halo"), deed(), frame="challenge")
    w("seraph_wings", "seraph", "Six Wings", "Fight the Seraph best of all, ranked S or better, and be given its wings",
      icon("hellcraft:seraph_wings"), deed(), frame="challenge")
    w("empyrean", "paradiso", "The Love That Moves the Sun", "Reach the Empyrean, above the ninth sphere",
      icon("minecraft:end_rod"), at_biomes("hellcraft:paradiso_empyrean"))
    w("beatrice", "empyrean", "Beatrice", "Ring the bell at the Celestial Rose",
      icon("hellcraft:beatrices_rose"), deed(), frame="goal")

    # the secret ways down (SecretWays) and the Pilgrimage, awarded from code
    w("secret_way", "limbo", "Off the Beaten Path", "Find a secret way down to the next circle",
      icon("minecraft:soul_lantern"), deed())
    w("secret_ways", "secret_way", "Every Hidden Stair", "Find all the secret ways down",
      icon("minecraft:recovery_compass"), deed(), frame="challenge")
    w("pilgrim", "purgatory", "Pilgrim", "Walk from the Gate of Hell to Purgatory without dying once",
      icon("hellcraft:pilgrim_shell"), deed(), frame="challenge")
    # blood: hearts, the gear they make, and what souls do with them
    w("blood_heart", "root", "Blood Is Fuel", "Get a Blood Heart: take one from a player, or win one from Hell",
      icon("hellcraft:blood_heart"), holding("hellcraft:blood_heart"))
    w("hell_weapon", "blood_heart", "Forged in Blood", "Make a hell weapon",
      icon("hellcraft:bloodletter"), holding(*["hellcraft:" + i for i in WEAPONS]))
    w("blood_armour", "blood_heart", "Clad in Blood", "Carry a whole set of blood armour",
      icon("hellcraft:blood_chestplate"), holding_all(*["hellcraft:" + i for i in ARMOUR]), frame="goal")
    w("contract", "blood_heart", "Blood Money", "Claim a contract by taking your quarry's heart",
      icon("minecraft:paper"), deed())
    w("company", "root", "Sworn Company", "Found or join a company (/company)",
      icon("minecraft:white_banner"), deed())
    w("founding_rest", "company", "A Rest of Our Own", "Found your company's own Rest at a Blood Altar",
      icon("minecraft:respawn_anchor"), deed(), frame="goal")
    w("duel", "wrath", "Trial by Combat", "Win a duel in the pits of the Styx (/duel)",
      icon("minecraft:iron_sword"), deed())
    w("malebranche", "fraud", "Outrun the Malebranche", "Survive Malacoda's hunt and win its Blood Hearts",
      icon("minecraft:trident"), deed(), frame="challenge")
    w("labyrinth", "violence", "Ariadne's Thread", "Take Ariadne's thread from the heart of a Labyrinth",
      icon("hellcraft:ariadnes_thread"), holding("hellcraft:ariadnes_thread"))
    w("keys", "purgatory", "The Keys of Peter", "Climb to Purgatory's seventh terrace and receive the Keys of Peter",
      icon("hellcraft:keys_of_peter"), holding("hellcraft:keys_of_peter"), frame="goal")
    w("hell_is_full", "root", "Hell Is Full", "Lose your last heart and become a ghost",
      icon("minecraft:skeleton_skull"), deed(), hidden=True)
    w("harrowing", "root", "The Harrowing", "Revive a ghost at a Blood Altar",
      icon("minecraft:respawn_anchor"), deed())
    w("mercy", "harrowing", "A Ghost's Mercy", "Give one of your own hearts to raise a ghost (/mercy)",
      icon("minecraft:totem_of_undying"), deed())
    print("Wrote", n, "advancements to", os.path.normpath(OUT))


if __name__ == "__main__":
    main()
