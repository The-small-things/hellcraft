"""Hellcraft's own sounds and music, made with ElevenLabs (sound effects v3, music v2.5).

This file is the list: every sound event the mod plays instead of a vanilla one, with the prompt that made it.
`tools/audio/build_sounds.py` turns the downloaded takes (tools/audio/cache/<event>/<n>.mp3, not in git) into
assets/hellcraft/sounds/<path>.ogg, writes their entries in assets/hellcraft/sounds.json and their subtitles in
the lang file, and writes the Java constants (`net.thesmallthings.hellcraft.sound.HellSounds`).

SFX: name -> (prompt, seconds, takes, subtitle[, loop]). A name "a.b_c" becomes the sound event hellcraft:a.b_c,
the Java constant A_B_C and the files sounds/sfx/a/b_c_<n>.ogg. Takes are variants the game picks between at random.
MUSIC: name -> (prompt, seconds). Music streams from sounds/music/<name>.ogg.

Prompts follow the model guide: say what the sound is, its texture and space, no visual words.
"""

SFX = {
    # ------------------------------------------------------------------ the player's combat
    "combat.guard_block": ("Dark iron blades locking hard, deep resonant clang with a low metallic growl", 1.2, 1, "Blow guarded"),
    "combat.parry_clash": ("Quick sword deflection, crisp metallic tick and a short bright ring", 1.5, 1, "Blow parried"),
    "combat.guard_break": ("Shield arm battered down, splintering crack and a heavy metal clatter", 1.5, 1, "Guard broken"),
    "combat.swing_light": ("Fast sword swing whoosh through the air, short and sharp", 0.6, 3, "Weapon swings"),
    "combat.swing_heavy": ("Heavy two-handed weapon swung hard, deep powerful whoosh through air", 0.9, 2, "Heavy swing"),
    "combat.shockwave": ("Weapon slamming the ground with a deep boom and a rolling shockwave rumble", 1.6, 1, "Ground slam"),
    "combat.roll": ("Swift evasive tumble, fast cloth whoosh and a soft thump", 0.8, 1, "Dodge roll"),

    # ------------------------------------------------------------------ blood, altars, items
    "blood.altar_charge": ("Stone altar thrumming to life, low pulsing hum with wet trickling", 1.8, 1, "Altar charges"),
    "blood.altar_bind": ("Low warm chord swelling with a single deep drum hit, a bond sealed", 2.0, 1, "Soul bound"),
    "blood.altar_offer": ("Blood ritual surge, a whoosh of rushing liquid and a deep magical boom", 2.0, 1, "Offering accepted"),
    "blood.drink": ("Gulping thick dark blood, slow heavy swallows with a low pulse", 1.2, 1, "Blood drunk"),
    "blood.heart_surge": ("Dark heart pounding once, booming pulse and a crimson energy swell", 1.5, 1, "Heart surges"),
    "blood.squelch": ("Gory squelch of torn flesh, thick and wet", 0.7, 1, "Flesh squelches"),
    "blood.candle": ("Striking a match and a candle wick catching flame, soft crackle", 1.2, 1, "Candle lit"),
    "blood.revive": ("Soul pulled back into a body, rising ghostly whoosh and a resonant thrum", 2.0, 1, "Soul returns"),
    "blood.prestige": ("Grand dark bell and choir swell, ominous and triumphant ritual", 3.0, 1, "Prestige rises"),
    "blood.forge": ("Infernal forge hammer striking twice, ringing heavy clang and a roaring hiss of steam", 2.0, 1, "Hellforge rings"),
    "weapon.art_ready": ("Dark blade humming with charged energy, a rising metallic shimmer", 1.2, 1, "Blood Art ready"),
    "weapon.art_unleash": ("Demonic power unleashed, deep roaring burst of dark energy with a distorted whoosh", 2.0, 1, "Blood Art unleashed"),
    "weapon.reap": ("Scythe sweeping wide through the air, long curved whoosh with a thin metallic whistle", 1.0, 1, "Scythe reaps"),
    "weapon.howl": ("Beastly war howl echoing from a cursed weapon, growling roar", 1.8, 1, "Weapon howls"),
    "weapon.shatter": ("Heavy stone cracking and shattering under a blow, crunchy debris", 1.2, 1, "Stone shatters"),
    "weapon.cleave": ("Heavy axe chopping through the air, thick fast whoosh", 1.0, 1, "Axe cleaves"),
    "armour.blood": ("Crimson armour fitted on, heavy metallic clank and a wet squelch", 1.0, 1, "Blood armour worn"),
    "armour.infernal": ("Hellforged armour donned, deep clank with a crackle of embers", 1.0, 1, "Infernal armour worn"),
    "armour.halo": ("Soft heavenly chime with a glassy shimmer, a halo settling", 1.2, 1, "Halo worn"),
    "armour.wings": ("Large bird wings stretching open, feathery rustle", 1.2, 1, "Wings worn"),
    "travel.depart": ("Swallowed by a dark portal, deep swirling roar fading out", 1.8, 1, "Travel begins"),
    "travel.arrive": ("Stepping out of a dark portal, whoosh collapsing into a deep thrum", 1.6, 1, "Travel ends"),
    "relic.halo": ("Clear heavenly chime ringing out with a warm shimmering tail", 1.8, 1, "Halo shines"),
    "relic.wings": ("Large feathered wings beating once powerfully, a deep whoomp of air", 1.2, 1, "Wings beat"),
    "ghost.wail": ("Lost spirit wailing, distant echoing cry with whispers", 2.0, 1, "Ghost wails"),

    # ------------------------------------------------------------------ notices
    "ui.triumph": ("Short heroic brass fanfare, bold and victorious", 3.0, 1, "Triumph"),
    "ui.lesson": ("Turning an old parchment book page, dry papery rustle", 0.8, 1, "Page turns"),
    "ui.pilgrimage": ("Single deep church bell toll in the distance, long reverberating hum", 3.0, 1, "Bell tolls"),
    "ui.bounty": ("Sinister whisper and a deep rumbling growl, a hunt begins", 2.0, 1, "A bounty is set"),

    # ------------------------------------------------------------------ the world
    "world.lift": ("Swirling ghostly updraft, souls moaning softly as they rise", 2.0, 1, "Lifted by souls"),
    "world.lift_land": ("Gentle ethereal landing, soft thud as a ghostly wind fades", 1.0, 1, "Set down"),
    "world.thread": ("Wooden spool spinning fast, string whirring off it", 1.0, 1, "Thread unwinds"),
    "world.stone_grind": ("Heavy stone door grinding open, deep scraping rumble", 2.0, 1, "Stone grinds"),
    "world.ferry_bell": ("Small brass bell ringing three times over water", 2.5, 1, "Ferry bell"),
    "world.light_column": ("Column of light lifting someone upward, bright shimmering whoosh with a soft choir tone", 2.0, 1, "Light lifts you"),
    "world.sphere_open": ("Large glass bowl singing as it rings, pure humming tone", 2.5, 1, "Sphere opens"),
    "world.chime": ("Single heavenly bell chime, pure and glowing", 1.5, 1, "Chime"),
    "world.terrace": ("Warm string chord rising gently, relief", 3.0, 1, "Terrace climbed"),
    "spine.heartbeat": ("Colossal heart beating under stone, deep booming double thump", 1.5, 1, "Heartbeat"),
    "spine.whisper": ("Unintelligible sinister whispering voices, close and breathy", 2.5, 2, "Whispers"),
    "shade.sigh": ("Faint spectral sigh drifting away, airy and sad", 1.5, 1, "Shade sighs"),
    "shade.trade": ("Ghostly gentle hum of approval with a soft chime", 1.2, 1, "Shade trades"),
    "ferry.creak": ("Ancient wooden hull groaning slowly in dark water", 1.2, 1, "Ferry creaks"),
    "ferry.dock": ("Old boat bumping a dock, deep hollow knock and creak", 1.0, 1, "Ferry docks"),
    "ferry.paddle": ("Oar paddle stroking through dark water, slow splash", 1.2, 1, "Oar strokes"),
    "slag.hiss": ("Hot molten rock hissing as it cools, steam sizzle", 1.0, 1, "Slag hisses"),
    "slag.pop": ("Thick mud bubble bursting, wet plop", 0.7, 1, "Slag pops"),
    "slag.crack": ("Cooled rock crust cracking under weight, crunchy stone crack", 0.8, 1, "Crust cracks"),
    "hazard.flare": ("Hellfire bursting from the ground, roaring whoosh", 1.2, 1, "Flames burst"),
    "rules.tomb_rumble": ("Low rumble of fire building under stone, crackling and roaring deep below", 2.0, 1, "Tomb rumbles"),
    "rules.tomb_blast": ("Tomb lid blasted open, fiery roar and stone debris", 1.5, 1, "Tomb erupts"),
    "rules.thorns": ("Thorny branches snapping and tearing, woody crackle", 1.0, 1, "Thorns snap"),
    "rules.tree_scream": ("Tormented human scream coming from inside a creaking tree, anguished and hollow", 2.0, 1, "A tree screams"),
    "rules.sand_breath": ("Hot desert wind rising with a deep roaring breath of heat", 2.5, 1, "Fire wind rises"),
    "rules.illusion": ("Warbling shimmer, wobbly tone fading in", 1.8, 1, "An illusion forms"),
    "rules.coins": ("Handful of gold coins clinking and jingling", 1.0, 1, "Gold clinks"),
    "rules.steal": ("Quick snatch of an item, fabric swipe and coin rattle", 0.7, 1, "Something stolen"),
    "rules.mud": ("Foot sucking into thick mud, wet squelch", 0.8, 1, "Mud squelches"),
    "rules.sullen": ("Drowned voices muttering under murky water, bubbling gurgle", 2.0, 1, "The sullen gurgle"),
    "champion.taunt": ("Monstrous low taunting growl", 1.5, 1, "Champion growls"),
    "champion.blink": ("Quick whoosh and a soft pop", 0.8, 1, "Champion blinks"),
    "champion.clang": ("Blow glancing off a steel helmet, dull clank", 0.6, 1, "Champion's armour"),
    "champion.arrive": ("Dark warhorn blast with a monstrous roar, a champion arrives", 2.5, 1, "A champion arrives"),

    # ------------------------------------------------------------------ circle moods (Ambience, one-shots)
    "mood.vestibule": ("Flies and wasps buzzing close around the head", 2.5, 1, "Insects swarm"),
    "mood.acheron": ("Slow oar dipping in still dark river water", 2.0, 1, "Oars dip"),
    "mood.limbo": ("Many faint sorrowful voices sighing far away, hollow", 3.0, 1, "Souls sigh"),
    "mood.lust": ("Howling storm wind swirling and passing", 3.0, 1, "Wind howls"),
    "mood.gluttony": ("Heavy rain falling on mud and puddles", 3.0, 1, "Sleet falls"),
    "mood.greed": ("Gold coins rolling and clattering across stone", 2.0, 1, "Gold clatters"),
    "mood.styx": ("Marsh gas bubbles rising and popping, wet and slow", 2.5, 1, "Marsh bubbles"),
    "mood.heresy": ("Fire crackling inside a stone box", 3.0, 1, "Tombs burn"),
    "mood.phlegethon": ("Thick boiling liquid bubbling and popping", 2.5, 1, "Blood boils"),
    "mood.malebolge": ("Distant agonised moans echoing in a deep stone pit", 3.0, 1, "Distant moans"),
    "mood.cocytus": ("Frozen lake ice creaking", 2.5, 1, "Ice groans"),

    # ------------------------------------------------------------------ soundscape beds and details (client layer/Soundscape)
    "ambient.vestibule.bed": ("Endless far-off wailing crowd and buzzing swarm, droning and anxious ambience", 20, 1, None, True),
    "ambient.limbo.bed": ("Still grey hollow wind with faint sighing voices, melancholy ambience", 20, 1, None, True),
    "ambient.lust.bed": ("Endless howling storm wind, constant gusting gale", 20, 1, None, True),
    "ambient.gluttony.bed": ("Steady heavy rain on mud and puddles", 20, 1, None, True),
    "ambient.styx.bed": ("Underwater murky ambience, low muffled bubbling", 20, 1, None, True),
    "ambient.cocytus.bed": ("Freezing wind blowing over a vast frozen lake, thin icy whistle", 20, 1, None, True),
    "ambient.judecca.bed": ("Frozen gale pulsing slowly like distant colossal wings, deep and cold", 20, 1, None, True),
    "ambient.vestibule.detail": ("Distant crowd shouting then quieting", 3.0, 1, None),
    "ambient.limbo.detail": ("Single ghostly sigh fading into wind", 3.0, 1, None),
    "ambient.lust.detail": ("Wind carrying a fading lover's moan, swirling past", 3.0, 2, None),
    "ambient.gluttony.detail": ("Something heavy shifting in deep mud, wet slurp", 2.5, 1, None),
    "ambient.greed.detail": ("Great stone weight grinding slowly across rock", 2.5, 1, None),
    "ambient.styx.detail": ("Large marsh bubble rising and popping, gloopy", 2.0, 1, None),
    "ambient.heresy.detail": ("Stone lid rattling over roaring fire", 2.5, 1, None),
    "ambient.phlegethon.detail": ("Boiling liquid surging and splashing", 2.5, 1, None),
    "ambient.suicides.detail": ("Twisted tree creaking with a faint pained moan", 3.0, 1, None),
    "ambient.sands.detail": ("Fire flakes drifting down and hissing on hot sand", 2.5, 1, None),
    "ambient.malebolge.detail": ("Whip lash and a pained cry echoing in a stone trench", 2.5, 1, None),
    "ambient.pitch.detail": ("Thick boiling pitch bubbling and stretching", 2.5, 2, None),
    "ambient.giants.detail": ("Enormous chains straining with a distant giant groan", 3.0, 1, None),
    "ambient.cocytus.detail": ("Ice cracking across a frozen lake, long echoing snap", 2.0, 1, None),
    "ambient.judecca.detail": ("Colossal slow wingbeat far below the ice, deep whoomp", 2.5, 1, None),
    "ambient.forge.detail": ("Distant hammer on an anvil, echoing clang", 2.5, 1, None),
    "ambient.paradiso.detail": ("Soft sustained choir note", 3.0, 1, None),

    # ------------------------------------------------------------------ biome ambience (worldgen ambient_sounds)
    "ambient.hell.mood": ("Low rumble in a deep cave, distant groan", 5.0, 1, None),
    "ambient.ember.loop": ("Dark burning cavern drone, deep rumble and distant roaring flames", 20, 1, None, True),
    "ambient.ember.additions": ("Embers popping and small rocks falling", 2.5, 1, None),
    "ambient.tombs.loop": ("Wind blowing among stone graves with soft fire crackle", 20, 1, None, True),
    "ambient.tombs.additions": ("Distant wail from a burning tomb", 2.5, 1, None),
    "ambient.blood.loop": ("Thick boiling liquid flowing and bubbling", 20, 1, None, True),
    "ambient.blood.additions": ("Bubble popping in thick liquid", 1.5, 1, None),
    "ambient.thicket.loop": ("Haunted dead forest, creaking twisted wood and dry wind", 20, 1, None, True),
    "ambient.thicket.additions": ("Twisted branch creaking with a faint moan", 2.5, 1, None),
    "ambient.ash.loop": ("Hot wind over dry rock, low rumble", 20, 1, None, True),
    "ambient.ash.additions": ("Ash and loose stones trickling downhill", 2.0, 1, None),
    "ambient.forge.loop": ("Vast underground forge, deep roaring furnaces, rumbling machinery and distant hammering", 20, 1, None, True),
    "ambient.forge.additions": ("Distant river of molten iron pouring and sizzling", 2.5, 1, None),

    # ------------------------------------------------------------------ the damned
    "entity.damned.scream": ("Tormented soul shrieking in agony, raw and echoing", 1.8, 1, "Damned soul screams"),
    "entity.damned.sigh": ("Hopeless moan of a damned soul, weary and hollow", 2.0, 1, "Damned soul moans"),
    "damned.lash": ("Brutal whip lash on skin, sharp crack", 0.6, 1, "Lash"),
    "damned.weight": ("Heavy stone weight dropped on ground, dull thud", 0.8, 1, "Weight drops"),
    "damned.splash": ("Body sloshing in thick liquid, small splash", 0.8, 1, "Splash"),

    # ------------------------------------------------------------------ guardians, shared
    "boss.awaken": ("Ancient guardian awakening, demonic roar, choir burst and shockwave", 3.0, 1, "A guardian wakes"),
    "boss.warn": ("Sinister energy gathering, ominous rising drone", 1.5, 1, "A warning"),
    "boss.pull": ("Magical tether snapping taut, whip-like whoosh and chain rattle", 1.0, 1, "Pulled in"),
    "boss.banish": ("Quick whoosh and a deep pop", 1.0, 1, "Thrown out"),
    "boss.boom": ("Massive demonic impact, booming blast and scattering rubble", 2.0, 1, "Impact"),
    "boss.fall": ("Giant guardian collapsing, earth-shaking thud and a dying moan", 2.5, 1, "A guardian falls"),

    # Minos
    "minos.rise": ("Colossal judge rising from the ground, grinding stone and deep rumble", 2.5, 1, "Minos rises"),
    "minos.roar": ("Deep monstrous roar of an ancient giant judge, booming and reverberating", 2.5, 2, "Minos roars"),
    "minos.swipe": ("Giant claws raking the air, deep swoosh", 1.0, 1, "Minos swipes"),
    "minos.tail_sweep": ("Huge serpent tail whipping around in a wide arc, scaly swoosh", 1.2, 1, "Tail sweeps"),
    "minos.lunge": ("Big beast leaping and snapping its jaws", 1.0, 1, "Minos lunges"),
    "minos.judgement": ("Solemn deep bell of judgement tolling once", 2.0, 1, "Judgement tolls"),
    # Cerberus
    "cerberus.emerge": ("Monstrous hound bursting from mud, heavy wet squelch and rumble", 2.0, 1, "Cerberus emerges"),
    "cerberus.roar": ("Three monstrous hounds roaring at once, layered savage snarl", 2.5, 1, "Cerberus roars"),
    "cerberus.growl": ("Big dog growling low and threatening", 2.0, 1, "Cerberus growls"),
    "cerberus.howl": ("Giant hellhound howling, deep echoing and eerie", 3.0, 1, "Cerberus howls"),
    "cerberus.hurt": ("Big dog yelping in pain", 1.0, 1, "Cerberus hurts"),
    "cerberus.bite": ("Huge fangs snapping shut, crunching bite", 0.8, 1, "Cerberus bites"),
    "cerberus.spit": ("Beast hurling a glob of mud, wet splatter", 1.0, 1, "Mud spat"),
    "cerberus.mud": ("Mud splashing on the ground, wet splat", 1.0, 1, "Mud splatters"),
    "cerberus.stomp": ("Giant paw stomping heavily on wet ground", 1.0, 1, "Cerberus stomps"),
    # Plutus
    "plutus.coins": ("Huge pile of gold coins cascading and jingling", 2.0, 1, "Gold cascades"),
    "plutus.roar": ("Greedy demon roaring, booming with metallic ring", 2.5, 1, "Plutus roars"),
    "plutus.slam": ("Giant fist pounding gold, heavy crash and coins flying", 1.5, 1, "Plutus slams"),
    "plutus.coin_roll": ("Large metal disc rolling across stone, rumbling", 1.5, 1, "Coin rolls"),
    # Phlegyas
    "phlegyas.intro": ("Ominous horn sounding across a dark marsh, long echo", 3.0, 1, "A horn sounds"),
    "phlegyas.roar": ("Furious boatman's roar, deep angry bellow over water", 2.5, 1, "Phlegyas roars"),
    "phlegyas.oar_strike": ("Heavy wooden oar striking hard, cracking thump", 1.0, 1, "Oar strikes"),
    "phlegyas.oar_sweep": ("Huge oar swinging through water, big splashing whoosh", 1.2, 1, "Oar sweeps"),
    "phlegyas.splash": ("Heavy object falling into water, big splash", 1.5, 1, "Huge splash"),
    "phlegyas.shove": ("Heavy shove knocking someone back, thump and grunt", 0.8, 1, "Shoved"),
    # Furies and Medusa
    "furies.scream": ("Shrill furious shriek of a winged demon woman, piercing", 2.0, 2, "A Fury shrieks"),
    "furies.bite": ("Feral snapping bite with a venomous rattling hiss", 0.7, 1, "A Fury bites"),
    "furies.dash": ("Large bird of prey diving past, sharp feathered rush", 1.0, 1, "A Fury dives"),
    "furies.land": ("Winged creature landing heavily, thud and wing rustle", 1.0, 1, "A Fury lands"),
    "furies.hurt": ("Winged demon woman crying out in pain, harsh shriek", 1.0, 1, "A Fury hurts"),
    "medusa.gaze": ("Cursed stare, deep pulsing hum and stone creeping, crackling", 2.0, 1, "Medusa's gaze"),
    "medusa.hiss": ("Many snakes hissing together", 2.0, 1, "Snakes hiss"),
    "medusa.petrify": ("Flesh turning to stone, crackling stony crunch", 1.2, 1, "Turned to stone"),
    # Farinata
    "farinata.flame": ("Fireball launched with a deep whoosh of flame", 1.2, 2, "Flames cast"),
    "farinata.roar": ("Proud defiant roar from a burning tomb, fiery and echoing", 2.5, 1, "Farinata roars"),
    # Minotaur
    "minotaur.roar": ("Enraged bull-man bellowing roar, huge and guttural", 2.5, 2, "The Minotaur roars"),
    "minotaur.snort": ("Enraged beast snorting steam, heavy wet breaths and a low growl", 1.2, 1, "The Minotaur snorts"),
    "minotaur.gore": ("Horns goring, heavy thrust and crunch", 1.0, 1, "The Minotaur gores"),
    "minotaur.crash": ("Charging beast smashing through a stone wall, booming crash and avalanche of rubble", 1.8, 1, "The Minotaur crashes"),
    "minotaur.spin": ("Giant double axe spinning in a whirlwind, roaring rhythmic whooshes", 1.5, 1, "The Minotaur spins"),
    "minotaur.stomp": ("Heavy hoof slammed on cobblestone, sharp clop and thud", 1.0, 1, "The Minotaur stamps"),
    # Geryon
    "geryon.roar": ("Monstrous serpent dragon screech roar, layered and echoing", 2.5, 1, "Geryon roars"),
    "geryon.sting": ("Scorpion tail stinger stabbing, sharp wet thrust", 0.8, 1, "Geryon stings"),
    "geryon.illusion": ("Deceptive shimmering illusion, warbling magical tone", 1.5, 1, "Geryon deceives"),
    "geryon.hurt": ("Big lizard hissing and thrashing", 1.2, 1, "Geryon hurts"),
    "geryon.swoop": ("Huge winged serpent diving past, roaring wind and leathery flutter", 1.5, 1, "Geryon swoops"),
    "geryon.flap": ("Gigantic leathery wings beating, deep booming whoomp", 1.0, 1, "Wings flap"),
    "geryon.mount": ("Climbing onto a horse, saddle creak and buckle jingle", 1.0, 1, "Mounted"),
    # Vulcan and the Cyclops
    "vulcan.hammer": ("Titanic hammer blow on a giant anvil, deep bell-like clang with sparks hissing", 1.5, 1, "Vulcan hammers"),
    "vulcan.roar": ("Smith god's furious roar, voice crackling like a furnace", 2.5, 1, "Vulcan roars"),
    "vulcan.slam": ("Heavy steel beam dropped onto concrete, booming clang", 1.8, 1, "Vulcan slams"),
    "vulcan.lava": ("Molten rock bursting from the ground, gurgling roar and hissing spatter", 2.0, 1, "Lava surges"),
    "vulcan.chain": ("Giant forge chains breaking under strain, ringing metal crack and clatter", 1.2, 1, "Chain snaps"),
    "cyclops.roar": ("One-eyed giant roaring, deep primal bellow", 2.5, 1, "The Cyclops roars"),
    "cyclops.slam": ("Giant club pounding stone, thunderous crash and debris", 1.5, 1, "The Cyclops slams"),
    "cyclops.throw": ("Big rock hurled with a heave, grunt and whoosh", 1.2, 1, "The Cyclops throws"),
    # Antaeus
    "antaeus.groan": ("Gargantuan chained giant groaning, slow rumbling voice like an earthquake", 2.5, 1, "Antaeus groans"),
    "antaeus.set_down": ("Heavy sack lowered gently onto stone, soft thump", 1.0, 1, "Set down"),
    # the Seraph (Paradiso)
    "seraph.radiance": ("Blinding heavenly radiance, soaring choir burst and crystalline hum", 2.5, 1, "The Seraph shines"),
    "seraph.cry": ("High soprano note sung loudly in a cathedral", 2.5, 1, "The Seraph cries"),
    "seraph.wings": ("Six vast burning wings beating, roaring gust and crackle of fire", 1.5, 1, "Wings beat"),
    "seraph.call": ("Rising whoosh into a bright bell tone", 1.5, 1, "Light called"),
    "seraph.flame": ("Holy fire erupting, bright roaring flame with a sung tone", 1.2, 1, "Holy fire"),
    "seraph.burst": ("Divine light exploding, bright boom with chiming shards", 1.5, 1, "Light bursts"),
    "seraph.unveil": ("Organ chord swelling slowly to full", 2.5, 1, "The Seraph unveils"),
    "seraph.blaze": ("Blowtorch roar, searing and bright", 2.0, 1, "Holy blaze"),
    "seraph.summon": ("Angelic summoning, bright chime cascade", 1.5, 1, "Angels called"),
    # the angels
    "angel.descend": ("Angel descending in light, crystal hum and soft wingbeats", 2.0, 1, "An angel descends"),
    "angel.ambient": ("Ethereal angelic hum with a choir shimmer, serene", 2.0, 1, "Angel hums"),
    "angel.hurt": ("Ethereal angelic gasp, glassy", 0.8, 1, "Angel hurts"),
    "angel.death": ("Angelic voice dissolving into shimmering light and silence", 1.8, 1, "Angel fades"),

    # ------------------------------------------------------------------ Lucifer
    "lucifer.shout": ("Enormous demonic voice booming, deep distorted roar", 2.0, 1, "Lucifer roars"),
    "lucifer.murmur": ("Deep demonic murmur, low growling whisper echoing in ice", 2.0, 1, "Lucifer murmurs"),
    "lucifer.toll": ("Colossal funeral bell tolling once in a frozen abyss, deep endless hum", 3.0, 1, "A bell tolls"),
    "lucifer.curse": ("Dark curse cast, deep distorted drone with a sinister hiss", 2.0, 1, "A curse"),
    "fallen.rise": ("Organ chord and a flock of crows taking off", 3.0, 1, "The Fallen Seraph rises"),
    "fallen.slash": ("Katana slashing air, sharp swish", 0.8, 1, "A blade of light"),
    "fallen.wings": ("Large flag whipping in wind", 1.2, 1, "Wings sweep"),
    "fallen.dash": ("Car passing fast, sharp swoosh", 0.8, 1, "The Seraph dashes"),
    "fallen.star": ("Falling star impact, bright crackling explosion", 1.5, 2, "A star falls"),
    "fallen.shatter": ("Glass window smashing, bright crash", 1.2, 1, "Crystal shatters"),
    "fallen.blink": ("Vanishing in light, bright shimmer and soft implosion pop", 0.8, 1, "The Seraph blinks"),
    "fallen.parried": ("Blade of light knocked aside, ringing clash with a shimmering tail", 1.2, 1, "Blade turned"),
    "fallen.wings_break": ("Wings of light shattering like glass, huge glassy crash", 2.0, 1, "Wings shatter"),
    "emperor.roar": ("Three colossal demon faces roaring at once under ice, deafening layered bellow", 3.5, 1, "The Emperor roars"),
    "emperor.ice_break": ("Glacier splitting apart, booming cracks and grinding ice", 2.5, 1, "Ice breaks"),
    "emperor.slam": ("Wrecking ball hitting ice, boom and cracks", 2.0, 1, "The Emperor slams"),
    "emperor.drag": ("Giant claws dragging over ice, deep screeching grind", 2.0, 1, "A hand drags"),
    "emperor.inhale": ("Colossal creature inhaling deeply, huge rushing breath in", 2.0, 1, "The Emperor inhales"),
    "emperor.breath": ("Freezing demonic breath, howling blizzard roar and crackling frost", 2.5, 1, "Frozen breath"),
    "emperor.icicle": ("Huge icicle shattering, bright crashing ice shards", 1.0, 1, "Ice shatters"),
    "emperor.spikes": ("Ice spikes erupting from frozen ground, piercing crack and rumble", 1.2, 1, "Ice spikes"),
    "emperor.swat_parried": ("Heavy door slammed back, loud clang", 1.2, 1, "Swat turned"),
    "emperor.wingbeat": ("Colossal bat wings beating once, enormous deep whoomp of wind", 2.0, 1, "Wings beat"),
    "wingbeat.flap": ("Vast wings beating far away, slow deep whoomp", 2.0, 1, None),
    "wingbeat.rumble": ("Deep rumble rolling under ice, like distant thunder", 2.5, 1, None),
    "impact.boom": ("Ground impact, deep boom and dust burst", 1.2, 1, None),
    "impact.smash": ("Concrete smashed, heavy crunch", 1.0, 1, None),
    "impact.burst": ("Burst of air from an impact, sharp windy blast", 0.8, 1, None),

    # ------------------------------------------------------------------ Hell's monsters
    "glutton.emerge": ("Bloated creature heaving out of thick mud, wet sucking", 1.5, 1, "Glutton emerges"),
    "glutton.squelch": ("Fat wet slap of a bloated body", 0.8, 1, "Glutton squelches"),
    "glutton.ambient": ("Bloated man-beast gurgling and belching, wet greedy grunts", 1.5, 1, "Glutton grunts"),
    "glutton.hurt": ("Pig squeal, short and wet", 0.8, 1, "Glutton hurts"),
    "glutton.death": ("Bloated monster dying, gurgling squeal and wet collapse", 1.5, 1, "Glutton dies"),
    "mimic.rattle": ("Wooden chest lid rattling slightly", 0.6, 1, "A chest rattles"),
    "mimic.open": ("Chest snapping open like jaws, creak and toothy clack", 0.8, 1, "A chest opens"),
    "mimic.roar": ("Dog snarl inside a wooden box", 1.2, 1, "Mimic roars"),
    "mimic.ambient": ("Wooden floorboards creaking with a low grumble", 1.5, 1, "Mimic grumbles"),
    "mimic.hurt": ("Wooden box being struck, cracking thud and growl", 0.8, 1, "Mimic hurts"),
    "mimic.death": ("Chest monster breaking apart, splintering crash and a dying growl", 1.2, 1, "Mimic breaks"),
    "heretic.flame": ("Burning heretic bursting into flame, roaring whoosh", 1.0, 1, "Heretic flares"),
    "heretic.ambient": ("Burning man moaning, raspy and crackling", 1.5, 2, "Heretic moans"),
    "heretic.hurt": ("Burning man crying out, raspy", 0.8, 1, "Heretic hurts"),
    "heretic.death": ("Burning figure crumbling into ash, fading gasp and crackle", 1.5, 1, "Heretic dies"),
    "malebranche.chain": ("Rusted chain rattling fast", 0.8, 1, "Chain rattles"),
    "malebranche.hook": ("Grappling hook thrown, whooshing rope and metal", 1.0, 1, "Hook thrown"),
    "malebranche.angry": ("Demon snarling angrily, guttural", 1.2, 1, "Malebranche snarls"),
    "malebranche.ambient": ("Goblin-like giggling and grunts", 1.5, 1, "Malebranche cackles"),
    "malebranche.hurt": ("Imp yelping in pain", 0.7, 1, "Malebranche hurts"),
    "malebranche.death": ("Imp demon's death screech, fading and gurgling", 1.5, 1, "Malebranche dies"),
    "malacoda.laugh": ("Evil demon laughing loudly, deep mocking cackle", 2.5, 1, "Malacoda laughs"),
    "malacoda.ambient": ("Big demon chuckling darkly to himself", 1.5, 1, "Malacoda chuckles"),
    "centaur.angry": ("Wild centaur neighing with rage, man's shout in it", 1.5, 1, "Centaur rears"),
    "centaur.shoot": ("Heavy war bow loosed, deep twang and whistling arrow", 0.8, 1, "Centaur shoots"),
    "centaur.ambient": ("Horse snorting and a man's low grunt", 1.5, 2, "Centaur snorts"),
    "centaur.hurt": ("Centaur crying out, pained whinny and grunt", 0.8, 1, "Centaur hurts"),
    "centaur.death": ("Centaur dying, fading neigh and heavy collapse", 1.5, 1, "Centaur dies"),
    "wrathful.roar": ("Man shouting furiously, hoarse", 1.2, 1, "Wrathful roars"),
    "wrathful.ambient": ("Man growling and muttering", 1.5, 1, "Wrathful mutters"),
    "wrathful.hurt": ("Pained grunt", 0.7, 1, "Wrathful hurts"),
    "wrathful.death": ("Furious scream cut short", 1.2, 1, "Wrathful dies"),
    "harpy.swoop": ("Harpy diving, rushing feathers and a shrill cry", 1.0, 1, "Harpy swoops"),
    "harpy.screech": ("Bird-woman shrieking, shrill and piercing", 1.2, 1, "Harpy screeches"),
    "harpy.ambient": ("Harpy chattering, raspy caws and mutters", 1.5, 1, "Harpy caws"),
    "harpy.hurt": ("Bird squawk of pain", 0.7, 1, "Harpy hurts"),
    "harpy.death": ("Bird screech and feathers falling", 1.5, 1, "Harpy dies"),
    "lovers.swoop": ("Two ghosts sweeping past on the wind, airy rush and a soft moan", 1.0, 1, "Lovers swoop"),
    "lovers.gust": ("Short burst of wind", 1.0, 1, "Wind bursts"),
    "lovers.ambient": ("Two ghostly voices sighing with longing", 1.5, 1, "Lovers sigh"),
    "lovers.hurt": ("Short airy gasp", 0.7, 1, "Lovers hurt"),
    "lovers.death": ("Two ghostly voices fading away on the wind", 1.5, 1, "Lovers fade"),
    "thief.steal": ("Quick grab and a snicker", 0.8, 1, "Thief steals"),
    "thief.ambient": ("Serpentine man hissing and slithering", 1.2, 1, "Thief hisses"),
    "thief.hurt": ("Hissing yelp of pain", 0.6, 1, "Thief hurts"),
    "thief.death": ("Hissing death rattle", 1.2, 1, "Thief dies"),
}

MUSIC = {
    "dark_wood": ("Dark ambient orchestral, lonely and lost, slow tempo, sparse low strings, distant solo cello, soft wind texture, "
                  "quiet and uneasy, building slightly in the middle and fading out", 100),
    "vestibule": ("Restless dark ambient drone, slow tempo, dissonant low strings and murmuring choir, buzzing textures, anxious "
                  "and aimless, gently swelling and receding", 100),
    "limbo": ("Melancholy medieval ambient, slow tempo, solo lute and soft recorder over a grey string pad, sorrowful and still, "
              "ancient and timeless", 100),
    "lust": ("Dark romantic orchestral, longing and stormy, slow waltz feel, sweeping strings and harp, wind-like choir, "
             "swelling like gusts and falling back", 100),
    "gluttony": ("Heavy sluggish dark ambient, very slow tempo, low brass and tuba groans, muddy bass drones, rain-like "
                 "percussion, oppressive and bloated", 100),
    "greed": ("Dark grinding orchestral, slow heavy march, low brass, clanking metallic percussion, cold and obsessive, "
              "repeating ostinato", 100),
    "dis": ("Ominous dark orchestral, slow tempo, deep choir, war drums in the distance, low brass swells, a fortress city "
            "of iron, foreboding and tense", 100),
    "heresy": ("Dark sacred choral ambient, slow tempo, low male chant over organ drone, crackling fire texture, solemn "
               "and doomed", 100),
    "violence": ("Brutal dark orchestral, mid tempo, pounding taiko drums, distorted low strings, harsh brass stabs, "
                 "boiling and violent, relentless", 100),
    "malebolge": ("Twisted dark ambient, slow and creeping, detuned strings, eerie music box, scraping metal textures, "
                  "deceitful and unsettling", 100),
    "cocytus": ("Frozen dark ambient, very slow, glassy high strings, icy chimes, deep sub bass drone, desolate and "
                "frozen still, utterly cold", 100),
    "forge": ("Industrial dark orchestral, mid tempo, rhythmic anvil hammer percussion, deep brass, roaring low drones, "
              "a vast forge of giants, powerful and driving", 100),
    "purgatory": ("Hopeful sacred ambient, slow tempo, gentle choir and organ, soft harp, dawn light, peaceful longing "
                  "and quiet hope, rising gradually", 100),
    "paradiso": ("Heavenly ethereal orchestral, slow tempo, shimmering strings, harp arpeggios, celesta and soft female "
                 "choir, serene and luminous", 100),
    "empyrean": ("Majestic heavenly choral, slow and radiant, full choir, organ and strings building to a glorious "
                 "luminous swell, awe and peace", 100),
    "lucifer.duel": ("Epic dark orchestral boss battle, fast tempo, aggressive strings ostinato, pounding drums, "
                     "dark choir chanting, brass hits, a deadly duel with a fallen angel, intense and driving", 150),
    "lucifer.enraged": ("Furious epic dark orchestral battle, very fast tempo, relentless war drums, screaming brass, "
                        "frantic strings, massive choir, chaotic and enraged", 150),
    "lucifer.true_form": ("Apocalyptic epic orchestral and choir boss finale, slow heavy tempo, colossal drums, deep pipe "
                          "organ, enormous brass, frozen and monumental, the devil himself, overwhelming dread", 180),
    # the guardians' fights: a track for each phase (_1 until half health, _2 enraged after), played by music/BossTheme
    "minos_1": ("Dark orchestral boss battle, steady mid tempo, a grim tribunal: pipe organ and low brass in a stern march, "
                "booming timpani, male choir intoning, a serpent-like low strings motif, solemn and menacing", 90),
    "minos_2": ("Furious dark orchestral boss battle, fast tempo, the judge in a rage: frantic strings ostinato, pounding "
                "timpani and war drums, roaring brass and a shouting choir, organ blasts, relentless", 90),
    "cerberus_1": ("Savage dark orchestral boss battle, mid tempo, a monstrous beast in mud and freezing rain: tribal drums, "
                   "growling low brass, snarling distorted cellos, heavy and primal", 90),
    "cerberus_2": ("Feral epic boss battle, fast tempo, three-headed beast unleashed: thunderous tribal drums, howling brass, "
                   "shrieking strings, chaotic and bestial, ferocious", 90),
    "plutus_1": ("Dark orchestral boss battle, mid tempo, a greedy demon of gold: heavy grinding march, low brass, clinking "
                 "metallic percussion and coins, a cold obsessive ostinato, menacing", 90),
    "plutus_2": ("Frantic dark orchestral boss battle, fast tempo, avarice gone mad: hammering metallic percussion, blaring "
                 "brass, racing strings, a mad repeating ostinato, greedy frenzy", 90),
    "phlegyas_1": ("Dark orchestral boss battle, mid tempo, a ferryman on a murky swamp river: heavy rowing rhythm in the "
                   "drums, deep surging strings, low horns through fog, brooding and wrathful", 90),
    "phlegyas_2": ("Stormy epic boss battle, fast tempo, wrath on a raging marsh: crashing drums like waves, furious "
                   "strings, roaring brass, thunder-like hits, turbulent and violent", 90),
    "furies_1": ("Dark orchestral boss battle, fast tempo, three shrieking winged furies: screeching high strings, "
                 "stabbing brass, rapid percussion, female voices wailing, wild and vicious", 90),
    "furies_2": ("Terrifying epic boss battle, fast tempo, a gorgon rises: petrifying low choir, hissing strings, "
                 "relentless drums, dissonant brass clusters, dread and panic", 90),
    "farinata_1": ("Dark sacred boss battle, mid tempo, a proud heretic in a burning tomb: dark pipe organ, low chanting "
                   "choir, crackling fire textures, heavy drums, defiant and haughty", 90),
    "farinata_2": ("Blazing epic boss battle, fast tempo, the tombs erupt in fire: thundering organ, roaring choir, "
                   "pounding drums, searing brass, an inferno of rage", 90),
    "minotaur_1": ("Brutal dark orchestral boss battle, mid tempo, a bull-headed beast in a stone labyrinth: pounding "
                   "drums like hooves, bellowing low brass, tense ostinato strings, heavy and stalking", 90),
    "minotaur_2": ("Rampaging epic boss battle, fast tempo, the beast charges: stampeding drums, bellowing horns, "
                   "furious strings, crashing cymbals, unstoppable rage", 90),
    "geryon_1": ("Eerie dark orchestral boss battle, mid tempo, a winged serpent of fraud with an honest face: deceptive "
                 "twisting melody, sly woodwinds over menacing strings, gliding swells, unsettling", 90),
    "geryon_2": ("Dizzying epic boss battle, fast tempo, a lying monster unmasked: whirling strings, lurching drums, "
                 "distorted brass, disorienting shifts, chaotic and treacherous", 90),
    "vulcan_1": ("Industrial epic boss battle, mid tempo, the smith of the gods in a vast forge: rhythmic anvil hammer "
                 "percussion, deep brass, roaring furnace drones, powerful and driving", 90),
    "vulcan_2": ("Molten epic boss battle, fast tempo, the forge erupts: thunderous hammering percussion, blazing brass, "
                 "roaring choir, lava-like low drones, overwhelming fury", 90),
    "seraph_1": ("Majestic heavenly boss battle, mid tempo, a six-winged burning angel: radiant choir, soaring strings, "
                 "bright brass fanfares, pounding timpani, awe and severity", 90),
    "seraph_2": ("Blazing celestial epic boss battle, fast tempo, holy fire unleashed: full choir in full voice, racing "
                 "strings, triumphant brass, thundering drums, overwhelming radiance", 90),
}

# Music for each biome (worldgen) and each sphere of Paradiso.
BIOME_MUSIC = {
    "dark_wood": "dark_wood", "vestibule": "vestibule", "acheron": "vestibule", "limbo": "limbo", "noble_castle": "limbo",
    "lust": "lust", "gluttony": "gluttony", "greed": "greed", "styx": "dis", "walls_of_dis": "dis", "heresy": "heresy",
    "phlegethon": "violence", "wood_of_suicides": "violence", "burning_sands": "violence", "malebolge": "malebolge",
    "malebolge_pitch": "malebolge", "malebolge_blight": "malebolge", "well_of_giants": "malebolge", "cocytus": "cocytus",
    "judecca": "cocytus",
}
SPHERE_MUSIC = {"primum_mobile": "empyrean", "empyrean": "empyrean"}  # the other spheres: paradiso
# vanilla nether_sounds(kind) -> Hellcraft's ambience
NETHER_AMBIENCE = {"nether_wastes": "ember", "soul_sand_valley": "tombs", "crimson_forest": "blood", "warped_forest": "thicket",
                   "basalt_deltas": "ash"}
