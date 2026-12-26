# Hellcraft: notes for Claude

Hellcraft is a Fabric Minecraft mod: the overworld becomes Dante's Inferno (nine circles around Lucifer's pit at
0, 0), with lifesteal hearts, circle guardians, Lucifer, Purgatory, the Nether as the Forge of Dis and the End as
Paradiso. The owner plays it on a server with friends. README.md describes every feature for players. Since 3.0 it
is a client mod too: every player installs it (the .mrpack), at exactly the server's version (`JoinCheck`).

## Working rules
- **All work goes in `versions/26.4`** (Minecraft 26.4.1 since the 3.7.4 beta, 2026-12-26, for Geyser; the folder keeps its name, stable 3.7.3 is 26.4; Java 25, Loom 1.19, Fabric API 0.170, unobfuscated Mojang
  names). The repo root is the old 1.21.1 version, frozen since 3.0: don't touch it, and CI no longer builds it.
  `versions/26.4` is self-contained (its own copies of `InfernoGeometry`, `Zone`, `Circle`, `OggLength` and the tests).
- Develop on branch `claude/minecraft-dantes-inferno-mod-ukodio`; commit and push there. No pull requests unless
  asked.
- Write player-facing text in plain language: say what happened and what to do. Characters (Lucifer, the
  guardians, the Spine's whispers) may speak in Dante's voice, but every mechanic also gets a plain tip.
- GitHub's front page shows `claude/minecraft-dantes-inferno-mod-ukodio` (the default branch). After a stable release, with the owner's yes,
  fast-forward it to the release plus one commit marked `[skip ci]`: pushing the release commit itself there would publish the release again.
- Releases: a commit whose message contains `[release]` publishes a stable GitHub release tagged
  `v<mod_version>`. Bump `mod_version` in `versions/26.4/gradle.properties` and add a "New in x.y.z" block to the
  stable release's notes, `.github/notes/stable.md`. Every other push to the branch refreshes the
  `v<version>-beta` pre-release (the beta; older pre-releases are removed), with the notes in `.github/notes/beta.md`.
  Publish stable only when the owner asks. Release notes live only in those two files (`{{VER}}`, `{{REF}}` and
  `{{SHA}}` are filled in by the release jobs), never in `.github/workflows/build.yml`: GitHub won't let the workflow
  token tag a commit whose workflow file differs from the branch tip's, so a notes edit inside the workflow made every
  build still running fail its release (403).

- **26.4 (2026-12-10):** the mod moved from 26.3 to 26.4 (`versions/26.3` renamed; 26.3 is no longer built). What changed for
  our code: `DynamicTexture` is gone, so CPU-drawn textures (minimap, Map of Hell tiles and close-up) are `client/render/CpuTexture`
  (a `NativeImage` uploaded with `TextureResources.from2dImage`, drawn with `blit(g, ...)`); GUI drawing is `extractRenderState(GuiGraphicsExtractor)`;
  command nodes need vanilla permission checks (`command/Perms`) and `StringArgument`/`SuggestionProviders.serverOnly`; worldgen data has
  no `minecraft:interpolated` (`upscale` with per-axis `cell_size`, gen_worldgen `upscale26`) and no `default_block` (material rules end with a
  fallback block); post effects use the `minecraft:core/screentriangle` vertex shader. Treachery uses 26.4's ice: `world/feature/CrevasseFeature`
  (brittle ice over a drop, icicles under the lid, powder snow below; `/hellcraft debug test crevasse`), ice crystal patches, Frostbites in Cocytus and
  Judecca, packed-ice brick braziers and Lucifer's pillars, and `hazard/Frost` (falling icicles in the Emperor's icefall, the Freezing effect).

## Building and testing
- CI (`.github/workflows/build.yml`) builds 26.4, then boots a real server with
  `scripts/smoke-test.sh` (Docker `itzg/minecraft-server`), drives it over RCON and fails on errors in the log.
  Most features have a self-test command or a log line that the smoke test checks; add one for new features.
- **Client game tests** (`versions/26.4/src/gametest`, run with `bash tools/dev/clienttest.sh`): a real headless
  client (Xvfb; 26.4 falls back to software Vulkan, since Xvfb's GLX has no matching visual) joins a dedicated
  server and single-player worlds and takes screenshots into `versions/26.4/build/run/clientGameTest/screenshots`.
  Look at them (Read the PNGs; crop and enlarge small details with PIL). CI runs them too (`client-test-26`, split over
  four machines at once by `tools/dev/test-shards.txt`, `HELLCRAFT_SHARD=<n>`; keep the shards about equal in time and run
  `python3 tools/dev/testshard.py check` after adding a test class; each shard's screenshots are an artifact) and releases only if they pass. Use them to check every model, texture,
  animation and HUD change. Locally they need `apt-get install xvfb mesa-vulkan-drivers mesa-utils`.
- CI builds put the commit in the version (`3.0.0+26.4.abc1234`), so the join check tells test builds apart.
- **Local builds need network access** to `maven.fabricmc.net`, `meta.fabricmc.net`, `piston-meta.mojang.com`,
  `piston-data.mojang.com`, `launchermeta.mojang.com`, `launcher.mojang.com`, `libraries.minecraft.net` and
  `resources.download.minecraft.net`. If they are reachable: `cd versions/26.4 && ./gradlew build`. If not, push
  and wait for CI: `bash tools/dev/waitci.sh <sha>` (or `waitstable.sh` for a `[release]` commit) prints the
  first failing job and its id; fetch that job's log with the GitHub MCP `get_job_logs` tool, and
  `python3 tools/dev/joblog.py <saved log> <out>` strips the timestamps.
- API questions about 26.4: edit `versions/26.4/tools/probe.txt` and push; the `probe-26.4` workflow prints the
  answers (javap signatures, bytecode, data files, jar listings). Line formats are documented in `tools/probe.sh`.
- Java imports: `python3 tools/dev/sortimports.py <files>`, then restore the blank line after `package` (see the
  script's docstring). Tabs for indentation.

## Generated files (edit the generator, then re-run it; never hand-edit the output)
- `tools/gen_worldgen.py --26.4`: biomes, features, dimension, timelines (also runs `gen_realms.py` for the
  Nether and Paradiso, and `gen_advancements.py`).
- `tools/gen_models.py`: item and boss models, item definitions, and the hell weapon and blood armour recipes
  (their names and lore must match the Java code, which `RecipeCheck` verifies at startup).
- `tools/gen_textures.py`: all item, boss, armour and HUD textures (pixel art as code). Item-model textures
  must sit under `textures/item/` or `textures/block/`, or they render as the missing texture; the smoke test
  checks this.
- Bosses with real bodies (3.0): `tools/art/<boss>.py` builds the model, its texture and its animations in code
  (with `tools/art/bbmodel.py`) and writes `versions/26.4/art/<boss>.bbmodel`, which Blockbench opens (look at it,
  play the animations). `tools/gen_bosses.py` turns every .bbmodel into `client/render/gen/<Boss>Mesh` and
  `<Boss>Animations` (Minecraft keyframes), `entity/boss/gen/<Boss>Anim` (each animation's length and named events,
  which the server times blows by) and `textures/entity/<boss>.png` (+ `_glow`). Run both after any change; the
  client test `BossTest` screenshots every animation (`minos_*`). `LuciferTest` plays Lucifer's whole fight in an Inferno world (`lucifer_*`). Rotations in tools/art follow Blockbench: +X swings a hanging
  arm forward and tips a body or head back (the model faces -Z). `HELLCRAFT_POSE_AUDIT=1 bash tools/dev/clienttest.sh`
  (with only BossTest listed) films every model's key frames from its side, front on the right (`audit_*`): check
  that blows swing forward. `python3 tools/art/render.py <model> [--anim <name> --times 0.4,0.8] [--views front,three,side,back]`
  renders a .bbmodel offline in a second (versions/26.4/build/art-preview/): use it while building a model, then confirm in game.
- Models in Blender (the model remake): `tools/art/blender_bridge.py` runs inside Blender 5.x (the Blender MCP) and imports a
  .bbmodel as bones (Empties), box-UV cubes and one Action per animation (events as pose markers, 20 fps), and exports it back
  (`import_model`, `play`, `rest`, `export_model`, `add_cube`, `refresh_uvs`; the axis mapping is in its docstring). Untouched
  values come back exactly: `blender -b --factory-startup -P tools/art/blender_bridge.py -- roundtrip all` then
  `tools/gen_bosses.py` leaves git clean (Plutus's .bbmodel reorders its duplicate `*_claw_*` cubes, which share ids, so the
  game draws one box for both; same game output). Remade so far (their .bbmodel is now the source: edit it in Blender
  through the bridge, never by re-running the old script, which sits in `tools/art/legacy/`): lovers, minos, cerberus, plutus, coin, phlegyas, ferry, fury. Remakes are built at
  twice the detail (two model pixels to a game pixel: `scale_model(model, 2)` doubles pivots and position keys) and drawn at
  half size (`SoulMonsterRenderer`'s `scale` argument, 0.5 for the lovers; `MinosRenderer.SCALE` 0.675, was 1.35; `CerberusRenderer.SCALE` 0.75, was 1.5; `PlutusRenderer.SCALE` 0.65, was 1.3; `CoinRenderer.SCALE` 0.5, applied before its flip like a living model's; `PhlegyasRenderer.SCALE` 0.65, was 1.3; `FerryRenderer.SCALE` 0.5, like the coin's; the Furies' `AnimatedBossRenderer` scale 0.7, was 1.4, in HellcraftClient). `tools/art/remake_kit.py` holds the shared builder (bones, cubes, segments, packing and painting with bbmodel's painters, animation keys with events), so heads have room for eyes, noses and lips.
  **Every model is remade now** (2026-11-17): the other ten bosses (medusa, farinata, minotaur, geryon, antaeus, fallen_seraph,
  emperor, vulcan, cyclops, seraph) and the thirteen mobs (glutton, wrathful, hoarder, heretic, centaur, harpy, mimic, thief,
  malebranche, malacoda, angel, damned, shade) were remade headless, without the Blender app: `pip install bpy` gives `python3` Blender
  5.x as a module. Their source is a script again, but one that rebuilds the body inside the .bbmodel and leaves its bones and
  animations alone: `python3 tools/art/remake/<boss>.py`, or `python3 tools/art/remake/mobs.py [name ...]` for the mobs, then
  `tools/gen_bosses.py`. Re-running is safe (a `hellcraft_detail` entry in the .bbmodel says it is already at 2x). `remake_kit.Remake`
  imports the model, doubles it once, drops the cubes and builds new ones: `keep(name, material, ...)` re-adds an old cube by name,
  `port("<legacy script>", skip=..., also=...)` carries every cube of the old script over with its old painting at 2x (`ported`), and
  new parts go on with `cube`/`stick`; `finish()` packs, paints and exports. `tools/art/paintkit.py` has the painting helpers
  (grooves, veins, teeth, eyes, folds, rivets, ambient shade), `tools/art/remake/faces.py` the shared faces (`paint`, `features`:
  brow, nose, cheeks, lips). Animations still live in the .bbmodel only (the old scripts in `tools/art/legacy/` wrote them; never
  re-run those): new ones go in through the bridge or a script that edits the .bbmodel's animations. Where these notes name
  `tools/art/<model>.py` for one of these models, it is now `tools/art/legacy/<model>.py` (kept for `port`) and the .bbmodel is the
  source. Draw sizes halved in HellcraftClient (Medusa, Antaeus, the Fallen Seraph and the Emperor `<Entity>.SCALE / 2`, the entity
  constants unchanged for the server; Farinata 0.9, the Minotaur 0.7, Geryon and his carrier 1.0, the Cyclops 0.65, Vulcan 0.8, the
  Seraph 1.0; every SoulMonsterRenderer 0.5) and in `ShadeRenderer`, `DamnedRenderer` and `HoarderRenderer` (`scale`).
- Holiday accessories (3.7): `tools/art/holiday.py` builds `art/holiday.bbmodel` (one root bone per accessory, built for a head 16 model
  pixels wide with its crown's top at y = 24; `PROPS` in gen_bosses: mesh and texture only, `HolidayMesh`, `textures/entity/holiday.png` +
  `_glow`), `tools/gen_holidays.py` works out where each model wears it (`WEARERS` model -> head bones, `BOSSES`, `OVERRIDES` by hand; the
  skull = the head bone's largest plain cube, raised by hair on top) into `client/render/gen/HolidayFits`; `--preview [models]` draws every
  wearer in every accessory offline (`build/art-preview/holiday_<model>.png`). Run holiday.py, gen_bosses.py, then gen_holidays.py.
- `tools/gen_sounds.py`: the mod's own sounds, synthesised with numpy and encoded with ffmpeg (libvorbis; installed in this
  container) into `assets/hellcraft/sounds/cue/*.ogg`, their `cue.*` entries in `sounds.json` and subtitles in the lang file, and
  `hazard/gen/CueTimes` (how early each cue starts so its moment lands with the blow; common code, the server times Lucifer's tells by it). Deterministic: re-running leaves git
  clean. Server cues: `hazard/Cue` (`play`, `playTo`); the danger marks' cues are timed on the client (`client/sound/DangerCues`,
  from `DangerMarks.receive`; a mark too quick for the full build-up gets the `*_short` cue; `Danger.quietly` marks get none).
  `ImpactTest` checks every mark plays its cue and every cue's file loads; the smoke test checks the jar.
- `tools/audio/build_sounds.py`: every other sound and all the music, made with ElevenLabs (sound effects v3, music v2.5) through
  the ElevenLabs MCP (2026-11-19). `tools/audio/hellsounds.py` is the list (each event's prompt, length, takes, subtitle; `MUSIC`;
  which biome or sphere plays which track; `NETHER_AMBIENCE`), `tools/audio/manifest.txt` the ElevenLabs generation id of every
  take (flow B2dJN3tnbwtCG33QkRpn). The script reads the takes from `tools/audio/cache/` (not in git: `<event>/<n>.flac`,
  `music/<name>.mp3`), trims, normalises and crossfades loops, and writes `assets/hellcraft/sounds/sfx/...` (mono) and
  `sounds/music/...` (stereo, `stream`), their sounds.json entries (all but `cue.*`), subtitles and
  `sound/HellSounds` (a registered `Holder<SoundEvent>` per event, `HellSounds.register()` first thing in `onInitialize`;
  registered because the biomes name `hellcraft:music.*` and `hellcraft:ambient.*` by id). Call sites use
  `HellSounds.X.value()` (holders for armour materials, `Equippable` and `Ambience` moods); none of the mod's code plays a vanilla
  sound event any more. Lucifer's three tracks are `music/duel|enraged|true_form.ogg` (`music/BossMusic`). Each guardian has two, `music/<id>_1` and `<id>_2`, played by `music/BossTheme` (to `audience()`, looping, the biome's music stopped): `_1` when it wakes, `_2` from `GuardianFight.phaseTwo()`, which every fight calls where it turns `enraged` at half health; the smoke test checks the `Boss music: <id>_1 (<n> s)` log line. The worldgen
  generators take the music and ambience from hellsounds.py. To add a sound: an entry in hellsounds.py, generate it with the MCP
  (sfx node, `eleven_text_to_sound_v3`), save the take as `cache/<event>/<n>.flac` (or `.mp3`), add its id to manifest.txt, re-run (takes missing from the cache keep their .ogg, so only the new ones need fetching; dropped takes' files are removed). 2026-12-11: 191 events swapped to the owner's picks from two alternate takes each (one take per swapped event; full-quality sources in project files `audio-options/picked-full/`). Pitches at
  call sites stay near 1.0: the clips are made for their use, unlike the pitched vanilla sounds they replaced.
- Players turn Hellcraft's sounds off by kind: `sound/SoundGroup` (a group per first word of the event name; a new first word needs a place there, `SoundGroupTest` fails otherwise), client `sound/HellMute` + `mixin/SoundEngineMixin` (a muted sound has volume 0 and no subtitle: short ones never start, music and loops run on silently), `settings/SoundSettingsScreen`, `/hellcraft-client sounds [<group>] on|off`; `SoundTest.muting` and `OptionsTest` (`settings_sounds*`) check it.
- Music timing: Hell's biome tracks come back after 30 s to 2 minutes of quiet (`HELL_MUSIC` 600-2400 ticks; Purgatory, Paradiso and
  the Forge likewise in gen_realms; the dimension's default 1200-4800). `SoundTest` stands a minute in the Vestibule and Limbo on a
  dedicated server, logs the channels in use (`SOUNDTEST`), and checks music, client and server-played sounds get a channel; locally
  `ALSOFT_CONF` with `drivers = wave` gives the headless client a sound device that records what it plays.
- `tools/gen_pbr.py` (after gen_textures.py and gen_bosses.py): LabPBR `<name>_n.png` and `<name>_s.png` beside every block, item,
  armour and creature texture, for shader packs (Iris loads them by itself): height from brightness, materials per pixel within a
  texture's profile (`PROFILES` by path: hot rock, iron, gold, blood, plant, infernal steel and brass, creatures; emission from the
  `_glow` texture). Deterministic. The unit test `PbrMapsTest` fails when a texture has no maps: re-run it after any art change.
- `HELLCRAFT_SHOWCASE=all HELLCRAFT_TESTS=ShowcaseTest bash tools/dev/clienttest.sh` takes the showcase pictures (or name groups:
  `hell,court,bosses,realms`; `HELLCRAFT_TESTS` runs only the listed test classes, without touching the manifest in git): no HUD,
  view distance 16, 1920x1080 (`showcase_*`: the regions, the damned, the guardians fighting in their lairs, the realms). Without
  the variable ShowcaseTest does nothing, so CI skips it.

## Code map (`versions/26.4/src/main/java/net/thesmallthings/hellcraft/`; client-only code in `src/client`)
- `blood/`: hearts and lifesteal (`Hearts`, `DeathHandler`, `HellState` = all saved data), Blood Altars and their
  menus, ghosts and revival, prestige (the Seven P's), hell weapons and blood armour, relics, boss spoils
  (`BossSpoils` cooldowns, `Judgement` style-rank rewards), the bounty, `Guide` (the Journal's how-to pages).
- `hazard/`: circle hazards; `BossModel` (boss models: item displays animated through their transformation),
  `BossRules` (boss damage scales with the victim's hearts, arrows weakened), `StyleMeter` (ULTRAKILL-style
  ranks); `guardian/` (the five guardians and Vulcan, `GuardianFight` base class) and `lucifer/` (the fight:
  `LuciferFight` from the ready check to the climb out, `SeraphAttacks`, `EmperorAttacks`, `LuciferArena` the pit and its pillars;
  the bodies are `entity/boss/FallenSeraphEntity`, `EmperorEntity` (hurt only through `EmperorWeakPoint`s he opens)).
- The Forge of Dis (Phase 6, the Nether of an Inferno world): `world/ForgeGeometry` is its one source of shape (the Great
  Forge's mesa, the Slag Sea, four regions; `tools/RenderForge.java` previews it offline), read by `ForgeDensity` and
  `ForgeBiomeSource` (the preset's Nether: `hellcraft:forge` noise settings and biomes from `tools/gen_realms.py`) and by the
  features (`SlagCrustFeature`, `FoundryPillarFeature`, `ChainedIslandFeature`, `CyclopsCampFeature`: each builds only what
  falls in its own chunk, worked out from the geometry). `block/HellBlocks` (the mod's own blocks: `SlagCrustBlock`, its
  art from gen_textures/gen_models), `world/ForgeOfDis` (region tips, `/hellcraft debug test forge`), `GreatForge` (the hall and its
  stairways), client `layer/HeatColumn` and the compass's Forge mode. Vulcan (`VulcanFight`, `entity/boss/VulcanEntity`) and
  the Cyclops (`entity/boss/CyclopsEntity`, a mini-boss that fights on its own clock) are real bodies from tools/art.
  `NetherTest` films it all (`forge_*`, `vulcan_fight_*`, `cyclops_*`).
- Purgatory and Paradiso (Phase 7) are their own dimensions in the Inferno preset (`hellcraft:purgatory`, `hellcraft:paradiso`;
  data from `tools/gen_realms.py`). `world/Purgatory` builds the island in its sea once (its rock and beach are `feature/PurgatoryIslandFeature`, chunk by chunk, so the
  game lights them as they're made; buildOnce adds the stairs, signs and garden) (3.3: seven terraces `TERRACE_WIDTH` 11 deep stepping up
  like a staircase, `greatStair` a flight per terrace straight up the southern face, side `stairway`s round the mountain; each terrace's floor
  `Purgatory.floor` and its sin's dressing `PurgatoryIslandFeature.decorate`, kept off the ways up by `onAWayUp`; `ParadisoTest` films each, `purgatory_terrace_<k>`) and runs the terraces, streams, burrow,
  climb out and gates; `Heaven` holds the Ascent, the Angelic Guard and the Rose's bell. `world/ParadisoGeometry` is Paradiso's
  one source of shape (nine spheres stacked `STEP` apart, centres round a circle so none sits over the one below, columns of
  light halfway between), read by `ParadisoBiomeSource` (sphere by height), `feature/ParadisoIslandFeature` (every island,
  centrepiece and the Rose, chunk by chunk), `Paradiso` (columns lift you, falls caught, spheres open one at a time, gates),
  `ParadisoTrials` (a trial per sphere, `HellState.Soul.spheres`) and the client (`layer/LightColumns`, the compass's
  Paradiso mode). The Seraph is a guardian (`Guardian.SERAPH`, `SeraphFight`, `entity/boss/SeraphEntity`, tools/art/seraph.py)
  whose lair is the Primum Mobile's island. The angels are `entity/npc/Angel` (tools/art/angel.py): the host that `Heaven.host` keeps
  circling each occupied sphere and swarming the Rose (invulnerable, passes through islands), and the Angelic Guard (`Heaven.angels`). The End is vanilla again and the Inferno has no strongholds. `ParadisoTest`
  films it (`purgatory_*`, `paradiso_*`, `seraph_fight_*`, `style_panel`). Since 3.7 each player's trial goes to their client twice a second (`ParadisoTrials.guide`/`payload`, `net/TrialPayload`:
  targets {x, y, z, kind} and a short line, `VENUS + i` moved by the client) and client `layer/TrialLights` draws orbs with beams (golden on pale
  spheres) while `CompassHud` points at the nearest and shows the line (`LABEL_MAX`); Mars's bout starts on any arm of the cross (`onCross`);
  Venus's lights circle `VENUS_RING` over a pink ring every `VENUS_PERIOD`. Paradiso mends itself (`world/ParadisoRestore`: `mixin/LevelChunkMixin`
  and junk entities mark "sphere:cx:cz" in `HellState.paradisoChanged`; a sphere empty `paradisoRestoreMinutes` is put back chunk by chunk by
  diffing against ParadisoIslandFeature run into a recording `WorldGenLevel` proxy (`expected`); `keep` clears columns and mends the bell and
  gates while occupied; `/hellcraft paradiso restore [<sphere>]`, `/hellcraft debug test mending`, smoke test). `ParadisoTrialsTest` plays it (`trial_*`).
- From the 3.0 playtest: a shield raised against a boss's or Hell's monster's blow blocks at once (`BossRules.raisingShieldAgainst`,
  `LivingEntityMixin`); Lust's lovers are stunned by a blocked dive and dive one at a time; Lucifer has his own `luciferTempo`;
  the Fallen Seraph's guard (`SeraphAttacks.guard`: 30% through until a parried slash breaks it, then 160%; trading blows
  draws a riposte); the Emperor's random blows, `BOTH_HANDS`, `DRAG`, `BREATH` (he turns in the ice, `EmperorEntity.turnBy`) and
  icefall throughout; roads with stairs and blended stone (`PilgrimRoadFeature.lookAt`); danger marks over snow; the Wood of the Suicides as a thicket
  (`world/feature/SuicideTreeFeature`, which keeps off the roads, and `block/ThornsBlock`, the `hellcraft:thorns` damage type; `LowerRules.woodTest`); the art
  painters in `tools/art/bbmodel.py` (value noise, tufted fur, metal sheen, `edge_shade` on every face).
- Phase 8 additions: `blood/Loadout` (`/hellcraft give [players] kit [kit]`: journey kits `upper`, `lower`, `lucifer`,
  `paradiso` with about what a player has by then, hearts too, for fair boss tests; `full`/`blood`, everything);
  `hazard/guardian/Arenas` (`/hellcraft goto arena <boss> [lair] [players]`, to the edge of any boss's arena); four lairs per
  guardian of Hell (`InfernoGeometry.LAIRS_EACH`, `Guardian.lairColumn(k)`, one fight at a time in whichever is woken,
  `GuardianManager.awakeIn`; Phlegyas has a landing on every diagonal, out on the water, `Fen.landing(k)`; set-pieces keep out of
  arenas with `InfernoGeometry.nearLair`); eight Rests per circle (`ShrineSites`: four between the roads, not in
  Malebolge); the travel menu has pages; the style
  panel (`StyleMeter` sends `net/StylePayload`, client `StylePanel` draws it; games without the mod keep the boss bar);
  `hazard/guardian/LairLifts` (a beaten guardian's lair keeps a soul-fire lift to the next circle, REVAMP Q2; Plutus's sets you on the deck of Phlegyas's landing on the same diagonal, `ferrymansDeck`;
  `/hellcraft debug test lifts`); `Codex.RUMOURS` (each guardian of Hell says something about Lucifer as it falls, and the
  `emperor` Codex page fills in, REVAMP L1); `ForgeOfDis.chainLifts` (the Foundry pillars' chain-lifts); the relics as real items (`HellItems.relic`).
- 3.1: the title screen (client `title/HellTitle` with `mixin/TitleScreenMixin` (logo, splash, version) and
  `mixin/ScreenMixin` (red glow and embers over every menu's panorama); the logo is `tools/art/title_logo.py`, run by `gen_textures.py` `title_logo` (HELLCRAFT with each letter one circle of Hell in its own shape; two texels a GUI pixel: three layers `hellcraft_back.png`, `hellcraft.png`, `hellcraft_front.png`, each 512x128 per frame, 16 looping frames stacked downward, `HellTitle.LOGO_FRAMES`; per-column random numbers so moving letters don't reshuffle the rest), the
  panorama of Hell is painted by `tools/art/panorama.py` (a ray-marched heightfield of the funnel, Lucifer in the pit) into
  `assets/minecraft/textures/gui/title/background`; `TitleTest` screenshots it, `HELLCRAFT_PANORAMA=1` also films in-game
  panoramas, which came out as fog); boss blows erupt as their mark lands (client `danger/Impacts`, from `DangerMarks.tick`;
  camera shake via `CameraMixin`) and the fights' particles go through `hazard/BossFx.send` (doubled, forced visible);
  `/hellcraft debug danger` and `ImpactTest` (`impact_*`); Limbo without colour (client `layer/LimboGrey` picks one of five
  `hellcraft:limbo_<n>` post effects from `tools/gen_post.py`, added by `mixin/GameRendererMixin`; `LimboTest`).
- The damned (3.1): `entity/npc/Damned` (`hellcraft:damned`, body `tools/art/damned.py`: invulnerable, unpushable, not
  pickable, never saved, gone when nobody is within 72 blocks) suffers one `Damned.Punishment` per circle; the server names
  its looping animation (synched `DATA_BASE`) and plays scream, sigh or flinch over it (`DATA_ACT`); client
  `render/npc/DamnedModel` shows its props by punishment (Greed's weight, the Vestibule leader's banner, Malebolge's gilded
  hood and cloak). `hazard/Torments` brings them out near players every 2 s (`site` per punishment: off roads, lairs and
  Rests), caps cries at one per 3 s per player (`mayCry`, sound events `hellcraft:entity.damned.scream`/`sigh` in
  `assets/hellcraft/sounds.json`), makes the castle's Shades sigh, and has `/hellcraft spawn damned <punishment>`, `/hellcraft debug test damned`; config
  `damnedSouls`. `DamnedTest` films every punishment (`damned_*`).
- 3.1, Minos's judgement: `blood/Sins` works out each soul's worst sin from vanilla statistics (and `HellState.Soul`'s
  `tamedKilled`, `weakKills`), each count over an ordinary pilgrim's share, Limbo below 1; kept in `Soul.judged`/`judgedFact`.
  `MinosFight.judge` wraps his tail once per circle (`MinosAnim.JUDGE` from art/minos.bbmodel, event `count`) for souls
  walking in for the first time or judged differently; `Sins.tick` judges walk-ins while he sleeps; the title in the tab
  list is `mixin/ServerPlayerTabMixin` (`judgementTitles`), the Journal page comes with `MapSync.sendJournal`; `/judge`,
  `/hellcraft player <name> judge`, `/hellcraft debug test judge`. The champions of the circles: `hazard/Champions` (names and monster kinds per circle,
  `Affix`, state kept in entity tags so it survives restarts, spoils to the top damager; `/hellcraft spawn champion [circle]
  [affixes]`, `champions`, `debug test champion`). `JudgementTest` films both (`minos_judgement*`, `champion_*`).
- 3.1: secret ways down (`world/SecretWays`: three per circle from Limbo to Malebolge, 27 sites worked out from geometry alone,
  each a `Kind` of landmark with its mouth and a landing cairn in the next circle at the same angle; the ground round a mouth is
  levelled in `InfernoGeometry.roughness`, and Heresy's tombs keep clear (`Tombs.allowed`); `feature/SecretWayFeature` builds
  them chunk by chunk (in every overworld biome, TOP step, after the roads); `world/SecretWayLift` carries whoever drops into a
  mouth or right-clicks it (a float, then down; no damage), remembers them in `HellState.Soul.secrets` and sends them
  (`net/SecretsPayload`, client `nav/SecretMarks`: the Map of Hell's cyan rings, the Journal's count); `/hellcraft debug secrets
  list|find|forget`, `goto secret`, `debug test secrets`, `SecretWaysTest`). The Pilgrimage (`blood/Pilgrimage`: an optional one-life run from the Gate to
  Purgatory, `Soul.pilgrimTicks`/`pilgrimDeepest`, `HellState.pilgrims` records, Blood Altar travel refused, `pilgrimageHardcore`
  makes a fallen pilgrim a ghost; `/pilgrimage`, `/hellcraft debug test pilgrimage`; `net/PilgrimPayload`, client `PilgrimHud` at the
  top left) and `world/PilgrimStone` (the lectern that starts it, across the road from the Hall, with the fastest and the
  deepest-fallen pilgrims; `HallOfTheDamned.describe` lists them too); the Pilgrim's Shell (`HellItems.PILGRIM_SHELL`).
  `SecretsTest` films it all (`secret_*`, `pilgrimage_hud`).
- 3.2 (beta): onlookers (`hazard/Onlookers`, after the Distant Friends mod: a vanilla mannequin wearing the skin of a soul
  not online, its skin kept in `HellState.Soul.skin`/`skinSignature` on join; it stands 40 to 64 blocks off where the player can
  see it, turns to them, crouches and swings, is gone (no effects) within 20 blocks or after a minute or two; a faint glow:
  `net/OnlookersPayload` tells clients their ids, client `layer/OnlookerGlow` + `mixin/EntityRendererMixin` raise their block
  light to 9; private setters through `mixin/MannequinAccess`; tagged `hellcraft_onlooker`, kept only in memory, strays removed on load; config
  `onlookers`, `onlookerMinutes`; `/hellcraft spawn onlooker`, `/hellcraft debug test onlooker`; `DamnedTest` films one, `onlooker_*`).
- 3.2 (beta): circle soundscapes (client `layer/Soundscape`: a bed for circles without a Nether loop, detail sounds for all,
  `hellcraft:ambient.<circle>.bed|detail` in `sounds.json` made from vanilla events, `LimboTest` checks them); the Unbound
  (`GuardianFight.unbound`: for souls who `slewLucifer`, health x1.5, `pace()` x1.25, `BossRules.UNBOUND_TAG` damage x1.3,
  better spoils; `summon unbound` for tests; config `unboundGuardians`); the Keys of Peter (`blood/KeysOfPeter`: one set,
  `HellState.keys*`, serial in the stack's custom data, old copies crumble; `mixin/SlotMixin` and the item's
  `canFitInsideContainerItems` keep it out of storage; +2 hearts, `TravelMenu` to any Rest; given at Purgatory's seventh
  terrace; `hazard/Glow` + `net/GlowPayload` + client `layer/Glow`: the faint glow of onlookers and the holder); client
  `layer/CameraSway` (Lust's rock, rides lean, via `CameraMixin`, off with View Bobbing); `world/Labyrinth` (per Minotaur lair, built on approach: an arch on the
  surface `ARCH` out from the arena, which teleports whoever walks through it down to a sealed 15x15 maze near the bedrock
  (`DEPTH`), walls/roof/floor/arch unbreakable and mended (`protectedBlock`, `mend`); pads on its landings lift you to the arena
  or back to the arch (`passages`); `HellState.labyrinths` keeps `labyrinth_arch_k:y`; Ariadne's spool, a lodestone at its heart,
  gives `HellItems.ARIADNES_THREAD`, whose holder sees a red trail out (`trails`); `MinotaurFight` stuns him after every charge
  while a fighter carries it, +20% damage in
  `BossRules`; hint bit 62; `WaymarkTest` films it, `labyrinth_*`); `blood/Lessons` (first steps: Virgil's one-at-a-time tips, each with a `due` check polled once a second, queued and spaced by `lessonSeconds`, kept in `HellState.Soul.lessons`/`playSeconds`; souls from before skip all but `feature` lessons; `/lessons`, `/hellcraft debug lessons reset|give`, `debug test lessons`; config `lessons`); `world/Rooms` (the furniture of every room: 14 `Rooms.Kind`s on one 5x4 plan (a -2..2, b -1..2, the front middle always clear), weighted by wall in `pick` (good rooms, `good`: brewery, armoury, enchanting, treasury, 13% on the Gate, 40% on Dis), `furnish` places each plan cell at the one block nearest it (`Ctx.place`, so a frame at an angle doubles nothing), loot from `Loot` (mod tables) in a holder so the geometry runs without the mod loaded; `carpet`, `lantern`); `world/WallRooms` (both walls cut into bays every 10 blocks, built on approach into `HellState.wallRooms` (`gate:k`/`dis:k`): `layout` works out a bay's cells from geometry alone (a bay's frame follows the curve, its room kept inside the wall band; every 8th bay a watch tower, square to the world, 11x11, claiming its square from its neighbours), an axis-aligned 3x3 newel stair (`RING`, half a block a step, 4 blocks a turn) placed where most of its ring opens onto free floor, `stairStart` so each floor's level step is beside free floor; floors every `STOREY` 8 down from 7 under the wall's top; floors open over steps within 4 blocks below; a tower's walk doors cut wherever the wall band meets it, its top an open platform with a watch fire; the wall's top over every bay a walk with a parapet each side; `selfTest` checks every bay offline; `/hellcraft build wallrooms`, `debug test wallrooms`, `WaymarkTest` films it, `wall_*`; the Gate's wall is `GATE_WALL_HALF_THICKNESS` 3.5 like Dis's); `world/Gatehouses` (two round towers per gate of the Gate of Hell and Dis, built on approach, `HellState.gatehouses` (keys `v2:` since the stair holes were widened: floors open over steps within 4 blocks below, `doorWindow` to match): a spiral stair round the inside, its pitch and start chosen in `tower` so it clears the ground door and the wall-walk door, a furnished room per floor (`furnish`); `/hellcraft build gatehouse`, `debug test gatehouse`, `WaymarkTest` films it, `gatehouse_*`); Distant Horizons: `LodTest` (opt-in, `HELLCRAFT_LOD=1`)
  run by `.github/workflows/lod.yml` (by hand, or a commit message with `[lod]`), which downloads it from Modrinth and passes it in
  `HELLCRAFT_EXTRA_MODS` (`-Dfabric.addMods`, since Loom clears the run folder); it works (far terrain to the horizon after four
  minutes); DH hangs closing its databases when the headless game exits, so `LodTest` halts the game after two minutes; the
  pictures go into the log as base64 (`LOD picture` lines; the artifact can't be fetched from here).
- 3.3 (beta): the Map of Hell shows explored ground (client `nav/MapTiles`: every loaded overworld chunk of an Inferno world scanned
  (a few a tick, nearest first, the player's 3x3 again every second), each column's vanilla map colour shaded by slope or depth,
  in 256-block tiles saved gzipped under `<game dir>/hellcraft/maps/<world key>/r.<tx>.<tz>.bin`; a full texture and an 8x smaller
  copy per tile; `MapOfHellScreen` draws them over the painted `MapTexture`, faded with `UNSEEN_FADE`); the map fills the screen
  (a rectangle, `scale()` blocks per pixel, `halfX`/`halfZ`, the key in a sidebar `SIDEBAR` wide on screens 420+ wide, `MAX_ZOOM` 48);
  every lair on the diagonals (`InfernoGeometry.LAIR_PLACES` all at 45 degrees; `LairsTest` checks; Phlegyas's jetty runs outward,
  `Fen.JETTY`). `WaymarkTest` films it (`map_explored*`).
- 3.4 (beta): the Map of Hell kept light (client `nav/MapTiles`: an overview, one cell per 4x4 columns in 1024-block regions
  `o.<rx>.<rz>.bin`, all in memory; detail tiles `r.<tx>.<tz>.bin` read on one background thread and dropped least-recently-used past
  `cap()` (`MIN_CAP` 96, more while the map is open), colours only, file version 2 still reads 3.3's; saved on exit), and sharp zoomed
  in (`nav/MapCloseUp`: the painted map in view repainted at screen resolution in the background once the view settles);
  `WaymarkTest.mapMemory` (`map_unexplored_zoom`, `map_overview`, `map_detail`). Gatehouse towers whose stair blocks the door toward the
  gate get it on the far side (`Gatehouses.Tower.walkDoorAngle`, `farDoor()`, `wallWalk` levels a walk along the wall top; keys `v3:`;
  `gatehouse_far_door`). Lust's wind per world: `world/WindStreams` has a `Layout` per wind seed (`use(seed)`; `LEGACY` 0 = the
  36 streams of older worlds, `plans(seed)` = 72 drawn from the seed, pads clear of roads, lairs, Rests, secret ways and each other;
  `SecretWays` keeps clear of `legacyPads()` so its sites never move); `net/WindSync` picks it on the overworld's `ServerLevelEvents.LOAD`
  (`HellState.windSeed`, absent in old saves = legacy; before any of Lust generates, since pads level the ground) and sends
  `net/WindPayload` on join; `WindStreamsTest`. Rest names: `ShrineSites.Site.place()`/`label()` (each Rest's own name: "Circle II — Lust, east road" or "..., southeast");
  `world/RestNames` (`/rest name [name]` while standing in a Rest, `/rest list`; each player's own, `HellState.Soul.restNames`, sent as
  `net/RestNamesPayload` to `ClientNav.restName`; shown in `TravelMenu` (the Rest's own name in the lore, a name tag in the bottom row
  says how), the Map of Hell's tooltips, the Journal and /circle; `/hellcraft debug test restnames`; `MapTest.restNames` films `rest_*`).
  3.4.1: found altars (`world/FoundAltars`: any Blood Altar outside the Rests and the Gate, ruined (`feature/AltarRuinFeature`) or built,
  is remembered per player on right-click (`BloodAltar.use`), `HellState.Soul.altars` "dim x y z" to name; travel destinations
  `altar:<key>`, checked to still stand (`stands`) and set down by `arrival` (a ruin's chest is at z+2); named with `/rest name` within
  `NAMING_REACH`; `net/FoundAltarsPayload` to `ClientNav.altars` for the map's purple `Shape.ALTAR`; `MapTest.restNames` films `altar_*`).
  Ruined altars are safe camps (`world/RuinedAltars`: each Inferno overworld chunk's surface looked over on `ServerChunkEvents.CHUNK_LOAD`
  for an altar with the ruin's corner pillars or brick floor (`isRuin`; on a chunk's edge it waits in `PENDING` for its neighbours);
  kept in memory per loaded chunk; `Shrines.inside` asks `inside` (`RADIUS` 10), so spawns, hazards and the damned keep off, and
  `tick` throws monsters out; a broken altar stops protecting; `/hellcraft debug test ruins`, `debug ruins`; `MapTest` films `altar_ruin_safe`).
  A block that takes a right-click (altar, brazier, bell) must take it on the client too: its `UseBlockCallback` returns SUCCESS on both sides
  by one shared test (`BloodAltar.takesClick`, `BlockUses.takesClick`; sneaking uses the item), or the client places the held block or uses the
  item by itself; `HudTest.altarTakesTheClick`.
  Hellcraft items' use: `BloodEvents.use` refuses an item on cooldown and starts one after a use (`cooldownTicks`: 10, a candle or
  the Bane 20; the altar's heart shortcuts 10): a right-click on a block reaches the server as a use on the block and again as a
  use in the air, which spent two; `HudTest.doubleUse` checks it. Armour looks: `gen_textures.py` `armour_worn(kind)` paints the worn layers per `ARMOUR_KINDS`
  (`blood`: crimson and bone; `infernal_blood`: blackened steel, brass, molten cracks; equipment assets `BloodArmour.ASSET`/`INFERNAL_ASSET`)
  and `recolour_icon` the infernal icons; `HudTest.armourWorn` films both sets (`armour_*`). Names: every item, block and entity in the lang file
  (`gen_models.py` `ITEM_NAMES`/`BLOCK_NAMES`/`ENTITY_NAMES`; `HudTest.names` fails on a missing one). Purgatory's penitents: `Damned.Punishment.PENANCE_*` (one per terrace, `terrace`, `penitent()`; Pride's
  `bear` animation and `stone` prop in tools/art/damned.py), brought out by `Purgatory.penitents`/`bringOut` near players on a
  terrace (off `onAWayUp`, walkers turn back at stairs), sigh only, paler in `DamnedRenderer`; `ParadisoTest` films them in
  `purgatory_terrace_<k>`. `tools/art/render.py --hide <groups>` leaves out props the game hides.
- 3.5 (beta), Hellcraft's combat (the plan and its state: `docs/COMBAT.md`; on unless `combatOverhaul` is off; since 2026-12-19 only with a hell weapon in the main hand: `Combat.armed`, `WeaponClass.fights`, `Moveset.of(stack)`, the Dash key otherwise Sidestep's dash; guard and parry too (`Guard.guards`), a hell weapon's window `parryTicksHellBonus` longer against monsters and players without a hell weapon (`Guard.parryBonus`); `combatVanillaWeapons` lets them in fully, sent in `CombatPayload`). Server, `combat/`:
  `Combat` (registration, the rules sent to clients as `net/CombatPayload`, `show` a move to watchers (`net/MovePayload`), `feel`
  (`net/FeelPayload`), blood/chips/sparks on a player's blow, `/hellcraft debug test combat`), `Stamina` (in memory; `net/StaminaPayload`),
  `Dodge` (the roll: the Dash key's `net/DashPayload`; the client moves itself, the server takes stamina and decides which blows miss,
  `evading`; Sidestep now only improves it; `blood/LayerEnchants.dash` hands over when combat is on), `Guard` (a weapon's guard is
  vanilla's "using an item" started by `net/GuardPayload`, since Fabric's UseItemCallback only forwards SUCCESS, which swings the arm;
  `block` is called from `mixin/LivingEntityMixin` at the head of `applyItemBlocking`: a share turned, stamina drained, `parried` within
  `parryTicks` of raising (not within `PARRY_LOCK` of the last raise), `broken` out of stamina; `turnedWhole` keeps vanilla from
  flashing and crying on a parry), `WeaponClass` (what guards and how well). Hell weapons: right-click guards, so the Blood Art is the
  attack key from the guard (`net/ArtPayload`, `HellWeapons.art`). Client, `client/combat/`: `CombatClient` (receivers, `afterUse`
  from `mixin/MinecraftMixin` at the tail of `startUseItem`: a right-click vanilla found no use for raises the guard), `RollControl`
  (this player's roll: ten ticks of driven velocity), `StaminaHud`, `HitFeel` (held frames, the view's spring kick, the rig's camera
  bone; through `CameraMixin`), and `anim/`: the animation runtime. **Player moves are animations on a rig**: `tools/art/player_moves.py`
  (key poses with easing curves, limbs slerped, baked to a key a tick; `aim(point, blade)` poses an arm by where it points, `fp_xyz`/
  `fp_aim` the first-person item, `cam` the view) writes `art/player_moves.bbmodel`, and `tools/gen_bosses.py` (`RIGS`: animations
  only, no mesh) makes `PlayerMovesAnimations` and `PlayerMovesAnim`. `anim/Clips` samples those keyframes by hand (Catmull-Rom),
  `PlayerAnimator` (one per player seen) blends a move over a stance with cross-fades from a snapshot, on its own clock between
  ticks, `RigPose` is the weighted pose, and `PlayerRig.apply` puts it on the vanilla model as a real skeleton (root at the hips, the
  body carrying head and arms; `mixin/HumanoidModelMixin` at the tail of `setupAnim`, the pose carried on the render state by
  `mixin/AvatarRendererMixin`, so armour and held items follow); `mixin/FirstPersonHandsMixin` applies the `fp` bone after
  `applyItemArmTransform`. Rotations: the rig is Blockbench space like the bosses; the game holds a sword 10 degrees below a hanging
  arm's forward. `CombatTest` films every move on three mannequins (front, three-quarter, side) with the first-person hand in the
  same picture (`combat_<move>_<tick>`; `HELLCRAFT_COMBAT_FILM=<move,...|all>` films tick by tick) and checks the roll, guard, parry
  and guard break. **Swings (part 2):** `combat/Moveset` (per `WeaponClass`: a chain of light moves and a heavy one; each a rig
  animation whose events `swing`, `hit` and `next` time the wind-up's end, the blow and the combo window, plus damage share, arc,
  reach, shove and lunge; `pace` scales by attack speed), `combat/Swing` (the client's `net/SwingPayload` is checked against the
  chain, the blow lands at the `hit` tick (counted from when the client began it: half the ping, `catchUp`, at most `MAX_CATCH_UP`) on everything in the arc: what is aimed at first, then only what `fightsBack`, with line of
  sight; each through vanilla's `player.attack` under a transient damage modifier, `mixin/PlayerMixin` giving full strength and no
  vanilla sweep while `landing`), client `combat/SwingControl` (from `mixin/MinecraftMixin` at the head of `startAttack`: a press
  plays the heavy's wind-up at once (`previewing`, on this client only) and is told apart when the key comes up (the light move, from
  that pose) or has been held `CHARGE_AT` 5 ticks (the heavy carries on; `SwingPayload.skip` = the ticks already shown, up to `HEAVY_SKIP`,
  so the blow lands a wind-up after the press), so no light move starts first; mid-move it queues; at the `hit` tick `HitFeel.predict` gives the hit-stop at once, a block under the
  crosshair with nothing to fight is left to vanilla; `continueAttack` is cancelled mid-swing) and `mixin/ItemInHandLayerMixin` (the
  rig's `item` bone turns the weapon in the hand). In player_moves.py the swings are shapes (`diagonal`, `backhand`, `thrust`,
  `overhead`) given timing and heft per weapon; `hold(point, blade)` gives an arm and its weapon's turn for an exact blade direction;
  `fp_cut(blade, motion)` turns the first-person blade edge-first. The first-person hand rests at the screen's bottom right corner:
  keep `fp_pos` y above 0 or the blade passes out of sight. **Hell weapons (part 3):** their own `Moveset`s (the Bloodletter's
  four cuts with a `spin` and a finisher, `Move.finisher` read by `HellWeapons` for the deeper bleed through `Swing.landingMove`;
  the Reaper's `pulling` turn; the Tithe Axe's `shaking` slam, `Swing.shockwave`), client `combat/Trails` (a sweep particle as wide
  moves land; a hell weapon's blade traced in blood dust from the pose itself, `blade` and `toWorld` mirroring PlayerRig and the
  renderer), and each Blood Art shows a move (`HellWeapons.unleash`). **After the playtest:** the Blood Art key (`DashKey.BLOOD_ART`, R,
  `net/ArtPayload`, `HellWeapons.art` without a guard; `/hellcraft give <players> charge` fills it for tests); `BossRules.overhead` (a blow
  from close above counts as faced, for shields and weapon guards; `Lovers` judges a dive by `diveFrom` too); `StyleMeter` scores per
  move (`Swing.landingMove`, `Moveset.label`) and by named feats, each raising the flow multiplier (`raise`, x1 to x2, reset by a hit,
  ebbing; sent in `StylePayload.flow`, drawn by `StylePanel`), `onParry(timed)` (`Guard.turnedWhole` or the boss's parry window),
  `onHit(..., punish)` for broken posture, `openingTip`; dodges reach Lucifer's meters through `LuciferManager.dodged`. **The Fallen Seraph
  reworked:** `SeraphAttacks` picks strings of blows by distance (`choose`; `STARS` on a timer and at the snap), each attack with its
  own animation in tools/art/fallen_seraph.py (flurry, feint, dive, crescent, counter, riposte, blink, broken), its own `hazard/Cue`
  timed by `hazard/gen/CueTimes`, and marks sent `Danger.quietly` where its own cue replaces the colour's; `cut` is the shared white
  blade blow; `epoch` cancels scheduled blows when he is cut short. His wing guard is replaced by `hazard/lucifer/Posture` (a second
  boss bar; `add`/`addShare`, `breakNow`, `brokenFor`; drains when left alone): `hurtBy` (heavy and finishers 1.5x, double while
  `openUntil`), `parried` (a third; a flurry's three parries break it), `dodged`; broken he takes `BROKEN` 1.5x and blows are
  punishes (`LuciferFight.punishable`). `/hellcraft boss lucifer attack <name>` takes every attack; `LuciferManager.breakPosture` for tests;
  `HELLCRAFT_BOSSES=lucifer` makes BossTest film only Lucifer's bodies. **The Emperor reworked:** `EmperorAttacks` adds
  `SWAT` (white wedge, a parried swat stuns the hand: `swatting`), `CLAP` (red circle in front, both hands open after) and a slam
  `shockwave` (purple ring, hurts the grounded); his own `Posture` (`hurtBy` from `LuciferFight.afterDamage` on hits through weak
  points, parries and dodges add shares; broken he plays `SLUMP`, faces and hands open); `epoch`/`alive` cancel blows when he slumps;
  after half health `string` chains a second blow; icefall only after `STANDOFF` with everyone beyond his reach; new tips once a fight
  (`tellOnce`, no hint bits left but 63). `luciferTempo` is 1.0 (config version 5). **Getting about:** every player seen gets a
  `PlayerAnimator` (unless `/hellcraft-client animations off`, client `anim/Settings`, config/hellcraft-client.json): `anim/Locomotion`
  (walk/run/sneak clips sampled at vanilla's walk position over `CYCLE`, cross-faded by sprint, reversed backwards; idle, jump, fall,
  land by eased weights; lean from body yaw rate; arms left to vanilla when an arm pose isn't EMPTY/ITEM or a swing runs, ITEM arms
  18 degrees forward and half the swing), item stances in `PlayerAnimator.items` (BOW_DRAW by draw ticks, EAT, DRINK, SHIELD_BRACE; releases
  BOW_RELEASE, THROW, CROSSBOW_FIRE as moves; SHIELD_HIT from the server's `LivingEntityMixin.shieldHit`), `sampleBody` (locomotion
  under the combat layers, a move's legs kept by its `legs`), `anim/PoseSmoother` (eases vanilla's pose switches, keyed by crouch,
  arm poses, item use, riding; run last in `HumanoidModelMixin`) and the eased crouch drop (`AvatarRendererMixin.getRenderOffset`).
  Additive clips (`Clips.ADDITIVE`, `RigPose.additive`) lie over vanilla's aiming arms. Clips in player_moves.py "getting about" and
  "bows, shields, food" (before `sword_1`: CombatTest treats every move from SWORD_1 on as a swing). `MotionTest` (`motion_*`, and
  `motion_fp_*` in first person). **First person:** `python3 tools/art/fp_preview.py <move> [--times ...]` draws the first-person sword
  through a move offline exactly as the game places it (vanilla's arm place, the fp bone, the handheld display, 70 degree view): tune
  fp keys there, keep the blade on screen and above the hotbar; it draws each move with its weapon's sprite. Each weapon has its own first-person
  keys (`restyle` with `fp_chop`, `fp_pound`, `fp_reap`, `fp_flick` and kin; the sword's are the shapes' own), and the mace and the Reaper their own guards (`guard_mace`, `guard_reaper`). The locomotion clips carry fp keys too (`Locomotion.sampleFirstPerson`,
  `PlayerAnimator.sampleFirstPerson`, only with View Bobbing on). `combat/FirstPersonEase` (from `FirstPersonHandsMixin`'s wrap of
  `ItemStackRenderState.submit`) eases a hand's switch of use (bow loosed, shield raised, food) by blending its last drawn matrix, a
  shield's two display transforms folded in. **Guard cancels:** a guard cuts a swing (client `CombatClient.raiseGuard`, server `Guard`'s receiver with `Swing.cancel`), except a
  heavy weapon's (`WeaponClass.heavy`) recovery once its blow lands (`Swing.committed`, client `SwingControl.committed`; braced meanwhile,
  `Swing.brace` x0.75 from `LivingEntityMixin`), and a roll from `Dodge.guardFrom` (its "recover" and past the safe ticks, Sidestep too; the
  server sends `dodgeInvulnerable` in `CombatPayload` so client `RollControl.guardReady` (on `age`, the server's 12-tick roll; `busy()`) agrees);
  a press too early is kept `GUARD_BUFFER` ticks while the key is held and the weapon unchanged (`tickGuard`); a guard the server refuses
  gets `net/GuardRefusedPayload` and comes down on the client; after a guard cuts a landed swing, `SwingControl.fresh` holds a click until
  the server's combo window; `PlayerAnimator.cut` freezes the move and fades it into the guard on the tick the guard goes up, for every
  viewer; `CombatTest.guardCutsIn`. **The roll's hitbox:** `combat/RollShape` (0.9 high, eyes 0.75, for `TICKS`; started by
  `Dodge.roll`, `RollControl`, and `CombatClient.move` for others; `mixin/AvatarMixin` on `getDefaultDimensions`; CombatTest checks both sides). Preview a move offline first: `python3 tools/art/render.py player_moves --anim roll --times 0,0.1,... --views side`. **Mob health bars:** client `layer/MobHealthBars` (over hurt mobs or the one under the crosshair within 24 blocks, drawn in COLLECT_SUBMITS like the danger marks; not bosses, players, armour stands, the damned, Shades, angels or a hiding mimic; `anim/Settings.healthBars` above/side/off, `/hellcraft-client healthbars`); `HudTest.healthBars` films `health_bars_above`/`_side`.
- 3.6.1, the HUD (client `client/hud/`): `HudLayout` places every Hellcraft HUD element each frame (an `Anchor` each, `HudSlots` the one list
  of who goes where and in what order; vanilla's boss bars, effects, sidebar, hotbar, hearts and food reserved; an element that would
  overlap slides along its anchor, then inward, else hides; `box(id)` eased, `clear()` the overlap check `HudTest.newHud` asserts in
  its `hud_chaos` shot). Each element gives a `measure` (size or null) and draws at its box: `StaminaHud` and `OathMeter` (ABOVE_FOOD),
  `DialogueHud` (BOTTOM_CENTER), `StylePanel` (TOP_RIGHT), `CompassHud` (TOP_CENTER), `PilgrimHud` (TOP_LEFT), `Minimap` (its corner).
  Style: `Judgement.Grade.HELLISH` (410) above SSS (`top()`, `stepsFromS()`), `StylePanel` restyled (`preview` for tests);
  `hazard/RankBonus` gives transient speed, attack speed and reach modifiers per rank from S (`styleRankBonuses`,
  `style*PerRank` in HellConfig; `describe` goes to the panel through `StylePayload.perks`). Blood Arts: `net/BloodPayload`
  (`HellWeapons.sync`: charge, oath, cooldown) to client `hud/BloodClient`; `BloodAura` draws the aura on hotbar slots of a ready
  hell weapon (no glint any more; `HellWeapons.refresh` strips old glints); `OathMeter`. The minimap: `hud/Minimap` (keys Z, X, B,
  Y; CPU-composited texture, circle or square, rotating or north up, dots, places), `MinimapScan` (per-chunk column colours, surface
  or cave view), `MinimapScreen` (settings), prefs in `anim/Settings.MapPrefs` (`minimap` in hellcraft-client.json). HudTest films
  `hud_blood_aura`, `hud_oath_meter`, `hud_style_*`, `hud_minimap_*`, `hud_chaos`. 3.6.2: texel-perfect (the texture is one texel per
  screen pixel, `ZOOMS` in blocks per screen pixel, north up snapped to the texel; `MinimapScan.fill` copies chunks into a grid, with 2x2
  and 4x4 averaged copies for zoomed out; `Minimap.texelCheck` for the test), block colours from each state's top-face texture averaged
  and tinted (`MinimapColours`: the quad's sprite and tint index found by reflection on `BakedQuad.materialInfo()`, the PNG read from
  the resource manager), relief from the north and west neighbours, and heads while the player list key is held (`MobHeads`: the
  model's `head` part at rest, its front faces placed and drawn from the renderer's texture; `hud_minimap_heads`, `hud_minimap_close`).
- 3.7 tuning (2026-12-07): `blood/FarmDecay` (a hostile mob's fragment chance divided by the killer's recent kills, everywhere and per
  24-block spot, ebbing over `farmMemoryMinutes`; `farmIndirectShare` for world kills; in memory; `/hellcraft debug farm`, `debug test farm`, smoke test);
  `Guard.counter` (a parry strikes back: `parryCounterShare` of attack damage + `parryReflectShare` of the blow, at most `parryCounterMax`,
  half on players; once a tick, never re-entrant; also from the boss parry windows in `GuardianFight`/`LuciferFight`; CombatTest checks it; since 2026-12-13 1.0/0.5/30, bosses also `parryBossHealthShare` of max health up to `parryBossMax` (`Guard.counterDamage`), the boss's hurt cooldown reset around it, the Emperor through `hurtThrough`, the fights pass vanilla's `base` blow and open before countering; `/hellcraft debug parry <guardian>`, smoke test; `parryTicksPlayers` 3 against players' blows; `Combat.struck` cuts the hurt cooldown after any player melee blow to `playerHitCooldownTicks` (4, vanilla 10) so combos land; config version 8);
  the Emperor's weak points ride his bones (`tools/art/hitboxes.py` "emperor" bakes `EmperorShape`, no BossParts: `EmperorEntity.bone`,
  `EmperorWeakPoint.follow`, `BossEntity.partOffset`; a part may name `cubes`), and `Swing.fightsBack`/`SwingControl.somethingToFight`
  count weak points and BossParts; the Seraph Wings' rush throws a ring of wind and trails off the wingtips (`Relics.windBurst`/`windTrail`).
- 3.7 attacks (2026-12-09): a light blow lands on the tick its press reaches the server (`Moveset.lead` skips the wind-up, `window()` the
  combo window; `MovePayload.start` plays the rest), heavies x1.25; the Minotaur ignores cobwebs (`makeStuckInBlock`). Every boss pulses
  red or purple while it winds up a red or purple blow (`BossEntity.Warning.RED`, client `BossTint`; `Danger.watch` finds the soonest mark,
  `GuardianFight.telegraph`, `EmperorAttacks.strike`). `tools/art/attack_anims.py` (idempotent, run then gen_bosses) adds animations to
  existing .bbmodels: Phlegyas `hands`, Plutus `coins`, Vulcan `seams`, the Emperor's `icefall` and his combined ones (`combined`: some
  bones from one animation, the rest from another, shifted; events merged, names never clash). The Emperor's two-at-once blows
  (`CLAP_WINGS`, `SLAM_WINGS`, `SLAM_WEEP`, `BITE_SLAM`: `twoAtOnce` runs both blows, each timed by its own events through `use`), and
  `tell`/`drawIn` stream particles from the bone about to strike (`EmperorEntity.bone`, wings too: `RIGHT_WING`, `LEFT_WING`).
- Boss balance (3.7, 2026-12-11, after Lucifer fell to half health against iron; research and per-boss table in `docs/BOSS_BALANCE.md`):
  `hazard/BossBalance` (wrath stacks per boss UUID: `landed` from the fights' afterDamage when the body's blow lands, `calm` on a parry or broken
  posture, `wrath()` multiplies in `BossRules.adjust`; `recover` heals to the top of the current tenth (`notchTop`) when nobody has hurt it for
  `RECOVER_AFTER`; `playerBlow` = `FORGED_TAG` bodies (Lucifer's forms, Vulcan, the Seraph) take `luciferMortalWeapons` from anything but a Hell
  weapon, then `bossHitCap`; `hellfire` = Lucifer's blows x`pierce(toughness)`; `/hellcraft debug test balance`, smoke test). `GuardianFight`: `desperate()`
  below `LAST_STAND` 0.25 (`beginLastStand`, cooldowns x0.8, `lastStandTip`/`lastStandLine` per fight, `onLanded` hook: Cerberus heals). `LuciferFight`:
  health x `GuardianFight.crowd(partySize())` in `applyVeteranScaling`; traitor wards (`raiseWard` at 2/3 and 1/3, `warded()` blocks `allowDamage`,
  status `warded=`/`wards=`; smoke test damages him 400 and kills the traitors); `seraphDesperate`/`emperorDesperate`; `watchPerches`; no building in
  the pit (`LuciferManager`, `underway()`). Config version 7 (health 700/900, `luciferDamage` 1.0, `bossTempo` 0.7).
- Boss design (3.7, 2026-12-11, from the report "Crafting the Perfect Boss"; each boss's exam, performance and three acts in `docs/BOSS_DESIGN.md`).
  `GuardianFight` gives every fight three acts (`act()`: I above `ACT_TWO` 2/3, II to `LAST_STAND` 1/3 (was 0.25), III below; act I pauses
  x`ACT_ONE_PAUSE`), openings (`open(body, ticks)`: gold sparks, damage x`OPEN_DAMAGE`, heavies/finishers/Blood Arts x`OPEN_HEAVY_DAMAGE`
  (`heavyBlow`); a parry opens for `PARRY_OPENING`; `damageTaken` -> `taken(...)` hook, reached from `BossRules.adjust` via
  `GuardianManager.bossDamageTaken`), strings (`chain(gap, attack)` queues follow-ups, `breakChain` on parry/last stand; `pick(name, weight, ...)`
  never repeats `lastAttack`), no keeping away (`gapCloser()`/`gapRange()`: after `FAR_TICKS` with everyone out of range the fight uses it;
  `watchRetreat`), `onDodged`, `onLastStand` (returns a delay; Geryon's false death), and the finishing blow (`allowDeath` from Fabric's
  `ALLOW_DEATH`: the first fatal blow leaves it at 1 health, `kneel`, "FINISH IT", `FINISH_TICKS` before it rises at `RISE_SHARE`; not for
  bypass-invulnerability damage; config `bossFinishingBlow`; `StyleMeter.onFinishingBlow`; log `Guardian <id> kneels for the finishing blow`,
  smoke test). Lucifer: `LuciferFight.allowDeath` breaks the Emperor's posture and he kneels for one blow (`emperorKnelt`, heals to 8% after
  `EmperorAnim.SLUMP`); `SeraphAttacks.choose` keeps the Fallen Seraph honest (no feints) above `HONEST_UNTIL` 0.8.
- Quieter, faster, livelier bosses (3.7, 2026-12-13, the playtest): `hazard/BossChatter` (per fight: `say` is a remark, at most one per
  `bossChatterSeconds` and none within 8 s of a declaration, dropped not queued; `declare` always speaks: entrance, turns, last stand, fall,
  Minos's verdicts; `tip` once a fight per text; in `GuardianFight` and `LuciferFight`; `/hellcraft debug test chatter`, smoke test). The client's
  `DialogueHud` drops speech waiting over 10 s and keeps at most one older line per speaker behind its newest (`MAX_WAITING` 4). Lucifer: the
  Emperor's gaps 10/6/3 and chains from full health (`EmperorAttacks.tick`), the Fallen Seraph closer and quicker (`KEEP`, `GLIDE`), 12/3 tick
  gaps (enraged 7/1), longer strings, honest only above 0.9. **Faces:** `tools/art/face_rig.py` regroups each boss's brow, jaw and ear cubes
  into `face_*` bones (`FACES`), adds eyelids (a cube of the face's own skin set inside the head over each glowing painted eye, slid forward
  to close) and keys every animation by its kind (blink, knit, roar, wince, daze, die; keys marked with colour 6 so a re-run replaces them;
  old jaws only get keys in animations that never moved them). `tools/art/expressive.py` scales each animation's rotations from rest
  (`FACTORS`, eased in and out) and adds a follow-through key after a blow's moment; originals kept in the .bbmodel's `hellcraft_expressive`
  (not Antaeus, intros, the Emperor's blows or combined animations). Order: remake script -> attack_anims.py -> expressive.py -> flow_anims.py -> face_rig.py
  -> gen_bosses.py -> gen_holidays.py. `tools/art/face_preview.py <model> --anim <a> --times ...` draws only the head offline. gen_bosses
  builds any animation over 6,000 characters in its own method (the Furies' grew past Java's 64 KB initialiser). Client `render/boss/Flinch`
  plays each boss's own `hurt` animation over whatever it does while its red flash lasts (`AnimatedBossRenderer.flinch(index)`, and the four
  custom models).
- 3.1: the Journal as an open book (client `nav/JournalScreen`: contents on the left page in sections with a ribbon on the
  open page, the page on the right, Back/Next and arrow keys; every page has item pictures, `nav/JournalIcons`, by Guide title
  or Codex id: an icon in the contents and a plate of them under the title) and the Map of Hell on parchment (`MapPainter`
  grain and hillshade, a leather frame, circle names, a compass rose and scale bar) and waymarks (`world/Waymarks`: kept in `HellState.waymarks`,
  each player sent their own and the shared ones, `net/WaymarksPayload`; placed and changed with `net/WaymarkEditPayload`;
  client `nav/ClientWaymarks` holds them and which is followed, `MapOfHellScreen` places them (right-click, a panel with
  widgets drawn over the map) and draws pins, `CompassHud` points to the followed one; `/hellcraft debug test waymarks`,
  `WaymarkTest` films it all: `journal_*`, `waymark_*`).
- No signs (3.7): `util/Inscriptions` puts every landmark's words in the world as vanilla text displays (tag `hellcraft_inscription`, no hit box, full bright, no panel, shadowed): `carve` hangs them over a block, turning to face the viewer (VERTICAL billboard), `erase` takes them away (needs the entities loaded: `watched`), `fixed` sets them flat into a wall and works in worldgen; since 3.7 they sit on a faint dark plate (`PLATE`) with no shadow, so they read on a bright sky and under shader packs, and `onLoad` restyles older ones (the Gate of Hell's inscription, `GateWallFeature` at `InfernoGeometry.gateInscriptionSpot`). Private setters through `mixin/DisplayAccess` and `mixin/TextDisplayAccess`. `/hellcraft debug test inscriptions` (smoke test); `MapTest` films `inscription_gate`, `inscription_altar`. Never place a sign block for the mod's own text.
- World options (2026-12-19): `world/WorldOptions` (`circle_size`, `roads`, `ground` own|classic, `altar_ruins`, `wind` own|classic, `secret_ways`, `tomb_fire`, `wall_rooms`) are kept with the world in
  the overworld biome source's `options` field (`InfernoBiomeSource`, level.dat); the preset (gen_worldgen `INFERNO_GENERATOR26`) writes
  `DEFAULT`, a biome source without the field is a world from before (`OLDER`: roads on). `net/WindSync.choose` puts them in use on the
  overworld's LOAD (`WorldOptions.use`, log `Inferno world options: ...`; `wind` classic = `WindStreams.LEGACY` for a new world) and sends
  `net/WorldOptionsPayload` on join; `/hellcraft debug test worldoptions` (smoke test). Client `world/InfernoOptionsScreen` is the Inferno type's
  Customize screen (vanilla's editor map is fixed: `mixin/WorldCreationUiStateMixin`; `updater(options)` builds the new overworld generator).
  `InfernoGeometry.roads()` replaces the old `ROADS` constant: off, `PilgrimRoadFeature` and `RoadClearance` do nothing, `roadFactor`/`onRoad`/
  `nearRoad`/`roadLevel` answer no road, the rivers keep their causeways, `onRoadLine` is the line itself; text built once at class load says
  what is true either way (`Circle`, `Codex`, `Lessons`), the rest picks `roads() ? old : new` (`JournalHelp` rebuilds when it changes).
  Ground classic: every `world/terrain/*Terrain.inside` asks `Recipes.on()`, so terrain, materials and recipe features step aside together.
  `AltarRuinFeature` asks `altarRuins()`. `secret_ways` off: `SecretWays.on()` false, so `SecretWayFeature` builds nothing and `SecretWayLift` carries nobody, but the sites are still worked out (whatever keeps clear of them stays put; the Guide drops the page). `tomb_fire` off: `LowerRules` runs no tomb blasts and `Tombs.blastingAt` answers none (the tombs and chests stay: Steadfast is found there). `wall_rooms` off: `WallRooms.tick` and `Gatehouses.tick` build nothing (the commands still can). Lust's wind layout `WindStreams.VERSION` 3 (new worlds) keeps streams inside Lust's wobbling edges (`effectiveRadius`) at any size; 1 and 2 only ever met the default size. `OptionsTest` (client) drives the screen and makes a world with every option changed (`world_options_*`).
  Circle size = `InfernoGeometry.SCALE`, per world since 2026-12-19 (`world/MapScale`: any size `MIN` 1.5 to `MAX` 3.0 in `STEP`s of 0.05, `clamp`ed on reading; `SIZES` 1.5/2.0/2.5/3.0 are the named ones (`label`: "Large", "Custom 2.35x"); unit tests failed at 1.0, 1.25, 3.5 and 4.0; the Customize screen's slider; `DEFAULT` 2.5; `use(size)` sets SCALE
  and calls every class's `rescale()` (fields once `static final` worked out from the size, now set there and in a `static { rescale(); }` at the
  class's end) and `forget()` (places worked out the first time they're needed), and `MapMemo.forgetAll()` (per-thread caches: `MapMemo`, `ColumnCache`).
  A new class with a value worked out from the map's size must join `MapScale.use`; the unit test `MapScaleTest` loads every class afresh at each
  size and compares every static field and the world/terrain functions' answers with a change of size, so it fails on any value left behind.
  A world saved without `circle_size` keeps `HellState.mapScale` (`WindSync.settle`). Client caches check the size themselves (`MapTexture`,
  `MapOfHellScreen.prepareLabels`). `./gradlew test -Dhellcraft.mapScale=1.5` runs the unit tests at another size.
- Client settings screen (2026-12-19): `client/settings/HellcraftSettingsScreen` (every `combat/anim/Settings` choice: animations, health bars,
  holidays, `screenShake` (CameraMixin skips the wingbeat, impact and HitFeel kicks), `limboGrey` (`LimboGrey.effect`), minimap + its screen),
  opened by Mod Menu (`client/compat/ModMenuEntry`, `modmenu` entrypoint; compile-only `modmenu_version`, put in the .mrpack and the mods zip by
  `scripts/package-singleplayer.sh`) and `/hellcraft-client settings`. `OptionsTest` films `settings_screen` and checks Mod Menu's button when
  Mod Menu is in `HELLCRAFT_EXTRA_MODS`.
- Open roads and the wind your way (3.7, 2026-12-07): `world/RoadClearance` clears everything over the roads' paving and trees
  and growth `PADDING` 3 either side, on a chunk's first load after generation (noted in `CHUNK_LOAD`, cleared next tick, since
  neighbours' features can reach in after the road is paved); `keep` spares the walls' bands, the Noble Castle and the Rests;
  `/hellcraft debug test road`, `build roads` (smoke test). Set pieces keep `InfernoGeometry.ROAD_PADDING` (+ their size) off the road with
  `nearRoad`. Lust's wind: `WindStreams.VERSION` 2 (new worlds, `HellState.windVersion`) throws each stream's direction (in or
  out, either way round; `Plan.reversed`); `HellState.windEdits` holds an operator's streams (`/hellcraft wind` in `net/WindSync`:
  list, near, reverse, from, to, bend, height, add, remove, reroll, reset; `debug test wind`), sent in `WindPayload` with the seed and version;
  the ground's levelled pads stay the seed's own (`Layout.groundPads`).
- Vulcan's forges and Vulcan's Anvil (3.7, 2026-12-09): a structure throughout the Nether, however far it goes (the owner's wish): one forge per
  `ForgeGeometry.FORGE_CELL` (448) cell, `vulcanForgeAt(i, j)` (none within `FORGE_KEEP_OUT` of the Great Forge), lair numbers `vulcanLair(i, j)`
  / `vulcanCell(k)` (0 the Great Forge), `nearestVulcanForge`/`nearestOuterForge`, `vulcanForgeFloor(x, z)` (a plain Nether: `PLAIN_FORGE_FLOOR`).
  `feature/VulcanForgeFeature` (`hellcraft:vulcan_forge`, in every Forge of Dis region and every reshaped vanilla Nether biome, gen_realms
  `VULCAN_FORGE`) builds each chunk's part through `GreatForge.Mason` (`hall`, `vulcanAnvil`; `anvilWords` and `VulcanForges.words` are fixed
  inscriptions, put up by the anvil's chunk). `world/VulcanForges`: `centre(nether, k)`, `stands` (its unbreakable anvil is there), `ensure` (for
  commands: loads the chunks, builds it if the ground predates it; logs `Vulcan's forge k at ... (generated)`), `tick` builds forges on ground explored
  before them; `check()` in the forge test; `/hellcraft goto vulcan` (the nearest). `GuardianManager` wakes Vulcan per lair like the guardians of
  Hell (`summon`, `Arenas` and the commands' `lairFor`: from outside the Nether, lair 0); the forges are landmarks (`Protection`).
  `HellState.vulcanForges` only remembers the Great Forge's anvil (`great:anvil`). Vulcan's Anvil: `block/VulcanAnvilBlock`
  (`HellBlocks.VULCAN_ANVIL`, unbreakable; an item for creative since 3.7.2; model in gen_models `use_blocks`) and `blood/VulcanAnvil` (a 9x3 chest menu of buttons on the
  blood armour carried or worn: infernal, trim with a vanilla template and material (`ArmorTrim`, materials hard-coded), untrim, mend). Blood armour
  left `trimmable_armor` (gen_models `GEAR_TAGS`) and its item definitions select a trim overlay (`trimmed_armour`); the Hellforge refuses real
  blood armour. Chainlands bridges: wall-post railings (`ChainedIslandFeature.bridge`). Maps: `ClientNav.realm` (minimap tag, Map of Hell banner
  and the ring above you in the Nether). Style panel: `StyleMeter` resends every second; `HudLayout.register(..., fallback)` and
  `StylePanel.measureCompact` (rank and meter only) when the full plate finds no room; `place` also tries sideways from each height it passed.
- After 3.7.0 (2026-12-22): `blood/Censer` (the Warding Censer: `wards` asked by `mixin/MobMixin` at the head of `Mob.canAttack`, which every way a mob
  picks or keeps a target goes through; `tick` backs mobs off and burns it; `lesser` says which kinds); `entity/monster/Thief` takes `share` of a
  `stealable` stack, glows, flees under sprint speed, `ROBBED` grace; `/hellcraft debug test censer` (smoke test). The damned on the minimap
  (`MapPrefs.damned`) are drawn from `textures/gui/damned_head.png`, made with Xaero's Minimap's icon for them (`assets/xaerominimap/entity/icon`) by
  `tools/gen_map_icons.py` (after gen_bosses). `ThievesTest` films it all (with Xaero's jar in `HELLCRAFT_EXTRA_MODS`, `minimap_xaero` too; locally
  run it with `SDL_VIDEO_FORCE_EGL=1`).
- Crypts and mess rooms set right (after 3.7.0): `BloodCryptFeature`'s hall was built with height and depth swapped (its lambdas are `(a, b, y)`: height last);
  now upright, a tomb's skulls look into the room (`RotationSegment.convertToSegment(d)` makes a skull look the way opposite `d`, `convertToDirection` gives
  the way it looks). In `Rooms`, what stands on a table stands on a `board` (a top slab), never over a `table`'s pressure plate. `world/OldRooms` mends
  both in worlds made before, as chunks load (`onItsSide`/`setRight`, `candleOverPlate`/`standCandle`; it goes by the blocks, nothing is saved).
  `outOfPlace` (loose things, skulls facing a wall) is in `/hellcraft debug test crypt`; `CryptTest` films `crypt_new|old|mended_*`.
- Holidays (3.7, looks only): `holiday/Holiday` (the calendar: windows, Easter, each holiday's accessories, `selfTest`), `holiday/Holidays`
  (the server's date or an operator's pin, `/hellcraft holiday <name>|auto|none`, `debug test holiday`, `net/HolidayPayload` on join and on change, config
  `holidayAccessories`, `holidayBosses`), client `holiday/ClientHoliday` (`/hellcraft-client holidays on|off`, `anim/Settings.holidays`) and
  `holiday/HolidayLayer` (a RenderLayer added by every Hell renderer with `HolidayLayer.of(this, context, name)` plus `extract` in
  extractRenderState for the per-monster pick: poses the parent model, walks root and head bones, places the accessory at the fit).
  `HolidayTest` films every holiday (`holiday_*`); the smoke test runs `/hellcraft debug test holiday`.
- Shader packs (3.7, 2026-12-12; Iris 1.12.4 + Sodium 0.9.4 exist for 26.4): client `compat/Shaders.active()` (Iris's API by
  reflection); `render/FxQuads.submit` draws every flat coloured world effect (danger marks, light and heat columns, LayerFx,
  Colossus, soul flocks, mob health bars) as vanilla debug quads without a pack and through `RenderTypes.eyes(fx_white)` (the
  emissive entity layer packs light) with one, since Iris draws debug quads with a pack's "basic" program; never submit
  `debugQuads()` directly. `compat/mixin/IrisBlockIdsMixin` (`hellcraft.iris.mixins.json`, @Pseudo, optional) gives Hellcraft's
  blocks the pack's id of a vanilla look-alike (`compat/ShaderLookAlikes`: thorns as short grass so they wave, slag and brimstone as
  magma, the brazier as a campfire, Blood Ore as redstone ore, the anvil and bell as theirs); thorns are in `#minecraft:saplings`
  too. Hell's light: the timeline `hellcraft:hell_light` (gen_worldgen `HELL_LIGHT26`, after `minecraft:day`) raises the night's
  sky-light factor to 0.42 with an ember tint, and the dimension's ambient light is `#181214` (looks only, light levels unchanged).
  Packs light the world by the sun (Iris reads the `sun_angle` attribute), so hell_light also holds `sun_angle`/`moon_angle` at
  `HELL_SUN` 74 (16 degrees over the horizon) from tick 11800 to dawn: packs draw a bright low-sun dusk while the clock, light levels,
  spawning and burning stay at 13400; `compat/mixin/IrisWorldTimeMixin` tells packs that read `worldTime` it is 11750 in the Inferno.
  `ShaderTest` (opt-in: `HELLCRAFT_EXTRA_MODS=<folder with iris and sodium jars> HELLCRAFT_SHADERPACK=<pack zip>`) films blocks
  and marks with the pack off and on (`shader_*`); run it with `SDL_VIDEO_FORCE_EGL=1` (Xvfb's GLX has no visual the game accepts; EGL gives Mesa's
  software OpenGL 4.5, which Iris needs; apt `mesa-utils libgl1-mesa-dri libglx-mesa0`).
- `world/`: worldgen glue and landmarks: Gate of Hell, Virgil's Rests (`Shrines`, sites in `ShrineSites`), the
  Spines, Purgatory, the Great Forge, Paradiso and Heaven, the Hall of the Damned, the white room, villages.
  `InfernoGeometry` is the one source of the map's shape (bands, roads, ramps, rivers, walls); `Navigation` (the
  next way down) and `MapPainter` (the Map of Hell's colours, shared with `tools/RenderMap.java`) work from it
  alone, so the client draws the compass and the map without asking the server.
- `world/SpawnGround` (after 3.7.0): the earth under trees for the landmarks by the spawn (the heightmaps count trunks and huge mushroom caps:
  use `SpawnGround.floor`, not `getHeight`, in the Dark Wood); `prepare` cuts trees and lays a footing; `settle` moves a Hall, Pilgrims' Stone, Gate
  altar (with the respawns set there) or spawn point that hangs in the air in an older world, once per server run when their chunks and entities
  are loaded. `/hellcraft debug test spawnground` (smoke test).
- `music/BossMusic`: Lucifer's tracks, shipped in the mod (made with ElevenLabs since 2026-11-19, see tools/audio).
- `net/`: `Dialogue` (every line of text on a player's screen: one message box above the hotbar, `client/dialogue/DialogueHud`,
  one style for all; kinds `SPEECH` (`say`), `TIP` (`tip`, paced by `mayTip`: never mid-fight (`Lessons.inFight`, any realm via
  `GuardianManager.fighting`) or in a cutscene, `tipSeconds` apart), `NOTICE`, `HEADLINE` (`headline`, in place of vanilla titles) and
  `STATUS` (`status`, in place of `sendOverlayMessage`: a slim line under the box, replaced at once). The client queues by kind (headline,
  speech, then tips and notices), drops repeats (`REPEAT_AFTER`) and stale lines, keeps at most `MAX_WAITING`; circle cards are
  `LayerCard` headlines. `CircleHazards.hintOnce` isn't spent while a tip may not come (`hintNow` for the few a fight needs). Don't call
  `sendOverlayMessage` or title packets directly; chat keeps server-wide news and longer records (spoils, a ghost's how-to). `MapTest.dialogueBox`
  films every kind, `dialogue_*`), `JoinCheck` (version handshake while joining), `HudSync` (tells the client the Blood Heart HUD state and
  prestige rank), `MapSync` (whether the world is the Inferno, the Rests found, the bosses beaten, and the Guide's
  pages for the Journal). No resource pack is sent any more: all art ships in the jar.
- `entity/`: Hellcraft's own mobs (`HellEntities`); `TestRig` is the animated test dummy. `entity/boss/`: bosses with
  real bodies: `BossEntity` (plays the animation the server names, shows the danger warnings, plays its own death),
  `MinosEntity`; `boss/gen/` is generated (tools/gen_bosses.py).
- Multi-part hit boxes (3.5 beta): the game hard-wires parts to the Ender Dragon, so a boss whose body reaches past its main box
  has `entity/boss/BossPart`s, entities of their own (`hellcraft:boss_part`, invisible, never saved, `NoopRenderer`) that its
  `BossEntity.shape()` places every tick on both sides (`updateParts`, from the animation last started, `poseAnim`, at its speed;
  idle otherwise; parts with a `gaze` turn with the head). The shape is baked by `tools/gen_bosses.py` from the parts listed in
  `tools/art/hitboxes.py` (group, size, gaze; keep its `scale` in step with the renderer's) into `entity/boss/gen/<Boss>Shape`
  (`BossShape`: each part's centre per tick per animation, model frame, `toWorld` by body yaw). A part passes any hurt on to its
  boss (not the boss's own); `AttackEntityCallback` turns a player's attack on a part into one on the boss, and `Swing.targets`
  strikes the boss once through any of its boxes (`BossPart.body`). Cerberus (heads, necks, tail), Geryon (head, body, tail,
  sting) and Minos (tail); `/hellcraft debug test hitbox` (smoke test). Add a boss: list its parts, re-run gen_bosses, override `shape()`.
- `hazard/Danger`: the danger language (red = get out, white = block now, a parry staggers, purple = can't be
  blocked); marks on the ground, sent to clients (`client/danger/DangerMarks` draws them), and the unblockable
  `hellcraft:judgement` damage type. `GuardianFight` gives real-bodied guardians an intro, a parry window
  (`openParry`, `onParried`) and invulnerable spells (`shield`).
- Hint bits (`CircleHazards.hintOnce`, 64 of them in `HellState.Soul.hints`): 0-31 upper Hell, 32-38 lower Hell
  (36 is Malacoda's one-time trick, spent with `spendHint`), 39 the Dash, 40 an unlit brazier, 41 the wingbeat,
  42 the Emperor's open hand, 43 his wingbeat in the fight,
  44 the Slag Sea's crust, 45-50 the Forge of Dis's regions (ForgeOfDis.TIPS), 51-60 Paradiso's spheres (their trials),
  61 the Emperor's frozen breath, 62 the first look at a Labyrinth.
- Boss pacing: `GuardianFight` runs each fight on its own clock at `bossTempo`, stretching its `Danger` marks to match
  (`Danger.stretched`), and `BossEntity.tempo` slows the model's blows (`speedOf`: not its idle, walk, flinch, intro or
  death, nor Lucifer's SNAP, REVEAL and DORMANT). `LuciferFight` has the same clock (`update` per real tick, `step` per
  fight tick; `realTicks` converts). Time new fights with `schedule` and anim events as usual.
- Blood gear (3.0): real items in `HellItems` (and `infernal_*` forms the Hellforge makes); `BloodArmour.of` and
  `HellWeapons.of` also accept pieces made before 3.0 (vanilla items with custom data). The circles' enchantments:
  `tools/gen_enchants.py` (data), `tools/gen_loot.py` (`circle_book`, where each is found), `blood/LayerEnchants`
  (Sidestep's dash, Steadfast, Judgement; client `DashKey`).
- `cutscene/`: `Cutscene` (camera shots in the anchor's frame, captions, shakes, a name card), `Cutscenes` (by id),
  `CutsceneManager` (plays one, keeps the player from harm, remembers it was seen so it can be skipped). Client:
  `client/cutscene/CutscenePlayer` + the `CameraMixin`, `HudMixin`, `KeyboardInputMixin` and `MouseHandlerMixin`.
  Flashback (the replay mod) plays recordings through its own ReplayServer inside the client, replaying every packet, ours too:
  `util/Replay` wraps every server tick, join, entity-load, chunk-load, level-load and start-up handler (`Replay.tick(...)` etc.) so
  Hellcraft's server side does nothing in a replay; register new ones through it. Client `FlashbackCompat.watching()`: recorded
  cutscenes are ignored, `CameraMixin` leaves the camera alone (no shakes), and every Hellcraft HUD element (register them
  wrapped in `FlashbackCompat.hud(...)`) and the mob health bars draw nothing during a replay.
- Guests (2026-12-21, the groundwork for Bedrock players; `docs/BEDROCK.md`): config `guests` off (default) | bedrock (Geyser players, told by
  Floodgate) | all (any plain client). `guest/Guests` admits them (`JoinCheck`, Fabric's registry sync skipped) and marks the connection
  (a `PacketContext` key); `Guests.writing()` is true only while a packet is encoded for a guest, and every translation in `mixin/guest/` asks it
  first, so players with the mod get the same bytes as before. `StandIns` (blocks, items, sounds; loaded lazily, never a static `Items.X`
  there), `GuestEntities` (creature -> vanilla one, scaled; only data values both classes inherit are sent, learnt at the head of
  `ServerEntity.sendPairingData`; a right-click on a boss's further hit box uses the item in hand), `GuestMarks` (danger marks as dust),
  `GuestJournal` (`/guide [page]` as a written book). **A new block or creature needs a stand-in**: `/hellcraft debug test guests` (smoke test) fails
  without one. Text that names a key needs a guest's wording (`Guests.is(player)`). Tested with a plain client and, through Geyser 2.13 on 26.4.1, with a scripted Bedrock client; not yet on a real Bedrock device. An entity event of our own must not reach a guest (`mixin/guest/ClientboundEntityEventPacketMixin`): Geyser fails on it.
- `codex/Codex`: the boss entries (who, how to fight, a quote); opened on meeting a boss (`MapSync.unlockCodex`) and
  read in the Journal.
- Phase 3 (Upper Hell): `blood/Fairness` (sanctuary, newcomer grace, Cain's Mark); `hazard/LayerRules` (Lust's wind,
  Gluttony's mud, Wrath's sullen; the geometry is `world/WindStreams` and `world/Sullen`, the client side
  `client/layer/LayerFx`), `hazard/Hoarders` (Greed) and `hazard/LayerMonsters` (brings out the lovers, gluttons and
  wrathful: `entity/monster/SoulMonster` and kin, one generic client renderer `render/monster/SoulMonsterRenderer`);
  `world/NobleCastle` (+ `feature/NobleCastleFeature`, its own `noble_castle` biome) and `world/Shades` (the castle's
  NPCs, `entity/npc/Shade`); `world/Fen` (watchtowers, boardwalks, Phlegyas's landing) and `world/Ferries` (beacons call
  the ferry, `entity/Ferry`); set-piece features in `world/feature` (rotting trees, bloated fungus, feast tables, coin
  hills, vaults, scales, reeds, boardwalks, watchtowers); `client/layer/SoulFlocks` (Lust's sky). Cerberus, Plutus
  (with `entity/boss/RollingCoin`) and Phlegyas are real-bodied guardians like Minos.
- Flowing fights (3.7.3, 2026-12-22, `docs/BOSS_FLOW.md`): client `render/boss/PoseFlow` blends every boss's poses across animation changes, `BossRig` (paths into
  the generated meshes: a wrong one crashes the client at start, FlowTest or any client test catches it) hangs cloaks and tails on springs and gives blades a `render/Ribbon`;
  server `hazard/Footwork` (`glide`, `strafe`; times are the fight's clock, ticked in real ticks) and `GuardianFight.flow(body, target, anim, Blow...)` (strings of blows timed by the
  animation's events, `onBlow` hook), `prowl`, `hop`, `anyBehind`; animations from `tools/art/flow_anims.py` (marked `hellcraft_flow`; run after expressive.py, before face_rig.py).
  Client `danger/Cracks` (cracks and thrown blocks from red and purple marks). **Every boss's blows look and sound its own**: `hazard/BlowStyle` (sent with
  each mark inside `Danger.styled`; a guardian's from `GuardianFight.style()`), drawn by client `danger/StyledShapes`, with its own dust and sound (`Impacts.own`), crack glow and streak
  (`render/Ribbon.Form` in `BossRig`); `/hellcraft debug danger <style>`, `ImpactTest` (`impact_style_*`). No two bosses share a melee's shape, rhythm or answer (table in `docs/BOSS_FLOW.md`). Player: `combat/LockOn` (V; never players), `RollControl.tryRush` + `Dodge.rush` (`DashPayload.target`),
  `combat/AfterImages`, `Trails.render` (streaks). A new attack goes in the fight's `attacks()`, its `pick` weights and the smoke test's `ATTACKS`. `FlowTest` films it (`HELLCRAFT_FLOW=<guardians|player|all>`, `flow_*`; `HELLCRAFT_TEST_PORT=<port>` lets it, LuciferTest, NetherTest and ParadisoTest run beside
  the smoke test's server, which holds 25565). Taking a screenshot lets two or three ticks pass, so film times are rough. `HELLCRAFT_FLOW_VIDEO=1` takes no
  pictures, for `ffmpeg -f x11grab -draw_mouse 0` to record it live (about 15 frames a second here); its FLOWVIDEO lines give each part's start. `LockOn.atArmsLength` keeps held forward from walking through the locked foe.
- The recipe book and worn tools (after 3.7.0): vanilla's book leaves damaged, enchanted and renamed items out of its count (`Inventory.isUsableForCrafting`);
  for recipes taking Blood Fragments or Hearts `blood/WornTools` counts them too (`mixin/StackedItemContentsMixin` on both sides, `ServerPlaceRecipeMixin` lays
  the recipe out, plainest tool first). `RecipeBookTest` checks every hell weapon (`recipe_book_worn`).
- Farmable circle enchantments (3.7.2, from PR #1): the circles' monsters drop their book (`tools/gen_loot.py`), `GuardianFight.circleBook` gives it on a B or better (`guardianCircleBooks`).
  Outpost watchtowers: `Fen.Outposts` (by chance per 128-block cell from the world seed, clear of lanes, causeways, lairs, Rests), built by `WatchtowerFeature` with
  the floor at the ground by the door (`outpostBase`); `FenTest`, `MapTest` films `layer_fen_outpost_*`.
- Creative menu: `HellItems.register` lists the Hellcraft tab in order and adds any `hellcraft:` item it doesn't name at the end; every block needs a
  `blockItem` (`HudTest.creativeTab` fails otherwise). Keys of Peter taken in creative become the real set if nobody has them (`KeysOfPeter.tick`).
- `blood/HellItems`: the registered items (Blood Heart, Fragment, Bane, Vigil Candle, Soul Anchor, the hell weapons and
  blood armour, Paradiso's relics) and the creative tab. The relics (`blood/Relics`: the Halo, Seraph Wings, Beatrice's
  Rose) are real items since Phase 8, with their own worn looks (equipment assets `halo`, `seraph_wings`); `Relics.of`
  still accepts relics made before (vanilla items with custom data).
- Client (`src/client/.../client/`): `HellcraftClient`, `BloodHud` + `mixin/HeartTypeMixin` (blood hearts and rank
  rims, textures in `assets/hellcraft/textures/gui/sprites/hud/heart`), `nav/` (finding the way: `LayerCard` circle
  cards, `CompassHud`, `MapOfHellScreen` on M, `JournalScreen` on J, `NavKeys`; `ClientNav` holds what the server
  sent; the client test `MapTest` screenshots them all as `nav_*`), `render/` (entity models and renderers:
  `TestRigModel` + `TestRigAnimation` show the pattern bosses will follow: jointed parts animated by
  `AnimationDefinition` keyframes).
- Commands (tidied 2026-12-14, Morhaf's approved map: no aliases for old names). Players: `/hearts`, `/withdraw`, `/circle`, `/guide`, `/judge`,
  `/revive`, `/mercy`, `/ghost`, `/rest`, `/pilgrimage`, `/lessons`, `/lucifer reward`, `/company`, `/cc`, `/contract`, `/duel`, `/ward`, `/steed`,
  `/side` (`/sides` gone), `/bazaar` (`sell|remove|buy`; `/stall` gone), `/chronicle` (`firsts`; `/firsts` gone). Staff: `/hellcraft` is grouped
  by topic, each module hanging its nodes on the tree with `command/Tree` (`under(node, path...)`, `player(node)` for `player <name> ...`,
  `test(name, check)` for `debug test <name>`, `build(name, ...)`); groups `player`, `give`, `revive`, `boss`, `spawn`, `goto`, `build`, the
  world's words (`bounty`, `malebranche`, `holiday`, `wind`, `keys`, `hall`, `rests`, `champions`, `paradiso`, `whiteroom`, `wingbeat`), the
  server's (`help`, `staff`, `config`, `reload`, `perf`, `where`, `protect`, `discord`) and `debug` (every self-check as `debug test <name>`,
  `bots`, `danger`, `parry`, ...). `command/CommandHelp` is `/hellcraft help [topic]` (one line per command; a new top word needs a line,
  `debug test commands` checks, smoke test); `command/Staff` sets each path's level (`DEFAULTS` by path of words, `commandLevels` in the config
  the same way, e.g. `"player hearts"`) by rebuilding the tree. `command/HellCommands`: player commands and most of the staff tree. `/hellcraft boss respawn <boss|all>` / `boss list` (`GuardianManager.respawn`/`resting`: clears `HellState.guardianNext` per lair and `luciferNextSpawn`).
- `config/HellConfig`: every tunable; `/hellcraft config <key> [value]` reads and sets them live.

## State at handover (2.0.3, released)
Recent work: boss textures fixed, animated boss models, anti-cheese boss rules, style ranks for spoils, a
plain-language pass over all text, and End cities and guidance in Paradiso. None of it had been playtested yet:
the style numbers, the heart scaling (`bossHeartScaling`) and the animation directions (forward = +Z in the
display transformation) are educated guesses waiting on feedback.

## The 3.0 revamp
The plan is `docs/REVAMP.md`, approved on 2026-10-13. The owner marks it up in a commentable Claude Docs copy
(https://claude.ai/code/artifact/4b8ddced-e5ed-48a4-9b7f-3bafdffe313d); keep the two in step. Its section 15
holds the answers: bosses never block the way down, no PvP in the Dark Wood and Limbo, the Seraph is Paradiso's
boss, music ships in the mod, and Claude makes all the art. Layer themes must be Hellcraft's own, not ULTRAKILL's:
ULTRAKILL is only the model for turning Dante's punishments into things to play with instead of debuffs.
Decided first (2026-10-12):
- Fresh world, so the map is rebuilt from scratch.
- **A client mod is now required.** The "vanilla client, no blocks, no items" rule is gone: real blocks, items,
  mobs, models, cutscenes and HUD. Bosses use Minecraft's own keyframe animation system (no GeckoLib).
- Medium world: radius about 3,500; since the 3.0 playtest every distance across the map is drawn at that size and
  multiplied by `InfernoGeometry.SCALE` (1.5: radius 5,250; 2.0 since 3.7 for a server of 50 to 100 players: radius 7,000, a new world; 2.5 (radius 8,750) since the owner asked for wider circles on 2026-12-07;
  each world's own since 2026-12-19, its circle size option: `world/MapScale`; `HellState.mapScale` remembers it for worlds made before) with `InfernoGeometry.scaled(...)`.
  The smoke test reads the default size (`MapScale.DEFAULT`) from the source and writes places at the first size (`sc`). Lucifer's pit, arenas, cliffs,
  ramps and roads keep their size; tests and the smoke test use scaled coordinates too.
- Keep lifesteal and ghosts, blood weapons and armour, style ranks and spoils, and the P's, Hall and Journey.
- 1.21.1 is dropped for now (done: out of CI, `versions/26.4` self-contained, version 3.0.0).

**Phase 0 (foundations) is done** (2026-10-13): 26.3 stands alone, the client side and join check, real blood
items, no resource-pack server, the animated test rig, client tests in CI. **Phase 1 (the new map) is built**
(2026-10-14): the geometry and terrain at radius 3,500, the four Pilgrim Roads (`PilgrimRoadFeature`), a way down
every 30 degrees on every cliff, Rests beside the roads (a third of the way into each circle; four more between them since Phase 8), the guardians' lairs (spread round the funnel since
3.0's playtest: `InfernoGeometry.LAIRS`, four per guardian since Phase 8, each in its own circle, checked by `LairsTest`),
circle cards, the compass, the Map of Hell (M) and the Journal (J). It needs a fresh world. **Phase 2 (boss tech,
proven on Minos) is built** (2026-10-14): the model pipeline (tools/art, tools/gen_bosses.py), Minos's real body
and fight in the danger language, cutscenes (his entrance), the Codex, level lair arenas; the written guide book is
gone (the Journal holds it). Multi-part hitboxes came later (3.5: `BossPart`, see the code map). Not done: boss music
(none sent yet). **Phase 3 (Upper Hell) is built** (2026-10-15): the fairness
rules, a rule to play with in each upper circle, the Noble Castle and its shades, set-pieces in every circle, Cerberus,
Plutus and Phlegyas on real bodies (Phlegyas is called by the east watchtower's beacons; any watchtower's beacons call
his ferry to Dis), and a new monster per circle. **Phase 4 (Lower Hell) is built** (2026-10-15): a rule in each lower
circle (`hazard/LowerRules`, `world/Tombs`, `hazard/Frauds`, `world/FraudSites`), their monsters (`hazard/LowerMonsters`;
`entity/monster` Heretic, Centaur, Harpy, Mimic, Thief, Malebranche, Malacoda), and the Furies with Medusa, Farinata,
the Minotaur and Geryon on real bodies. Later bosses use the generic `entity/boss/AnimatedBoss` and
`client/render/boss/AnimatedBossRenderer` (no per-boss entity or renderer code beyond the fight). Danger marks lie on the
ground near the mark's own height (`DangerMarks.ground`), not the heightmap (the Nether's roof, Paradiso's stacked spheres). Geryon, beaten, becomes
`GeryonCarrier` (rides down the great cliff); `world/AntaeusCleft` places `AntaeusEntity`, whose hand carries riders
along the same path its animation follows (keep the `LOWER_PATH` and `RAISE_PATH` of `tools/art/antaeus.py` and `AntaeusEntity` in step); riders of
either can't be hurt (`entity/Carrier`). **Phase 5 (Lucifer) is built** (2026-10-16): Cocytus's cold, braziers and
wingbeat (`hazard/Wingbeat`, client `layer/WingbeatFx` and the `Colossus` windmill), the ready check, the Fallen Seraph's
duel and the Emperor on real bodies, three cutscenes (descent, reveal, the climb out with a camera roll), the burrow at
his back. **Phase 6 (the Nether) is built** (2026-10-16): the Forge of Dis
(see the code map), Vulcan and the Cyclopes on real bodies. **Phase 7 (Purgatory and Paradiso) is built** (2026-10-16):
Purgatory's own sea, Paradiso's nine stacked spheres with their columns of light and trials, the Seraph on a real body,
the Rose on top, no strongholds, the story arc in the Journal. **Phase 8 (polish) is under way** (2026-10-17): the
loadout command, the style panel, the guardians' lifts and lines about Lucifer, the chain-lifts, the relics as real items, journey kits, four lairs per guardian and eight Rests per circle, the arena teleport. Still to come: balance
from the play session, boss music (none sent yet), in later 3.0 updates. **3.0.0 was released** on 2026-10-19 at the owner's request, **3.7.3 was released** on 2026-12-25 at the owner's request (the flowing boss redesign, a melee and effects per boss, lock-on and rush; no new world needed), **3.7.2 was released** on 2026-12-22 at the owner's request (everything in the creative menu, farmable circle enchantments, the Fen's outpost watchtowers; no new world needed), **3.7.1 was released** on 2026-12-22 at the owner's request (fixes after 3.7.0, the picked sound effects, sound switches, gentler champions and thieves, the Warding Censer; no new world needed), **3.6.2 was released** on 2026-11-20 at the owner's request (the sharper minimap: texel-perfect, block textures with biome tints, relief, mob heads while Tab is held; no new world needed), **3.6.1 was released** on 2026-11-20 at the owner's request (the HELLISH rank and rank bonuses, the restyled style panel, the blood aura, the oath meter, the minimap and the HUD layout; no new world needed), **3.4.0 was released** on 2026-11-12 at the owner's request (penitents on Purgatory, Rest names, Lust's wind per world, Minos and the lovers remade in Blender, the lighter Map of Hell, gatehouse far doors; no new world needed except for the new wind), **3.3.0 was released** on 2026-11-09 at the owner's request (the explored Map of Hell, lairs on the diagonals, worn roads, Purgatory's Great Stair and terraces, plainer prestige; needs a new world), **3.2.0 was released** on 2026-11-07 at the owner's request (the 3.2 notes in the code map: onlookers, soundscapes, the Unbound, the Keys of Peter, lessons, the Labyrinth, the walls lived in, gatehouses), and **3.1.0 was released** on 2026-10-28 at the owner's request (begun 2026-10-20: title screen, boss impacts, the damned, grey Limbo, Minos's judgement, champions, secret ways, the Pilgrimage, ideas from comparing other Inferno mods; then waymarks, the Journal as a book with item pictures, the Map on parchment, and the README's showcase screenshots); later stable releases bump `mod_version` and add a "New in" block as usual. Each phase ships as a test build for a play session before the next.

Local environment notes: the Ubuntu package `openjdk-25-jdk-headless` provides JDK 25 (the container ships
21). Maven Central sometimes answers 429; re-run (or retry with a pause). Docker works (start it with `dockerd &`), but Modrinth is
blocked and containers can't reach the proxy: `bash tools/dev/smokelocal.sh` runs the smoke test locally anyway (Fabric
API from maven.fabricmc.net, the server on the host network through the proxy). `./gradlew genSources` decompiles Minecraft into
`versions/26.4/.gradle/loom-cache/minecraftMaven/.../*-sources.jar`: read the real code instead of guessing.
