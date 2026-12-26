#!/usr/bin/env bash
# Starts itzg/minecraft-server with Hellcraft, generates chunks across every circle and checks the log.
# Usage: scripts/smoke-test.sh <dir-containing-hellcraft-jar>
# MC_VERSION / MC_IMAGE pick the Minecraft version and Java image (default 26.4.1 on java25; 1.21.1 is frozen).
set -euo pipefail
MODS_DIR=$(cd "${1:-build/libs}" && pwd)
rm -f "$MODS_DIR"/*-sources.jar
MC_VERSION=${MC_VERSION:-26.4.1}
MC_IMAGE=${MC_IMAGE:-itzg/minecraft-server:java25}
NAME=hellcraft-smoke
# How many times its first size the map of Hell is drawn (a new world's circle size, MapScale.DEFAULT): places across the map below are written
# at the first size (radius 3,500) and scaled with sc; Lucifer's pit, the spines' decks and the arenas keep their size.
SCALE=$(grep -oP 'public static final double DEFAULT = \K[0-9.]+' "$(dirname "$0")/../versions/26.4/src/main/java/net/thesmallthings/hellcraft/world/MapScale.java")
[ -n "$SCALE" ] || { echo "Can't read MapScale.DEFAULT"; exit 1; }
sc() { awk -v r="$1" -v s="$SCALE" 'BEGIN { printf "%d", r * s }'; }
# the smoke test's spot in Lust: a way down at 30 degrees, off the road
LUST_X=$(awk -v s="$SCALE" 'BEGIN { printf "%d", 2500 * s * cos(3.14159265 / 6) }')
LUST_Z=$(sc 1250)
LOG=smoke-server.log
docker rm -f "$NAME" >/dev/null 2>&1 || true

CONFIG_DIR=$(mktemp -d)
mkdir -p "$CONFIG_DIR/hellcraft/music"
PORTS=()
if [ "$MC_VERSION" = "1.21.1" ]; then
  # the frozen 1.21.1 build still serves a resource pack with boss music: a short generated track
  echo '{"musicPackHost": "localhost"}' > "$CONFIG_DIR/hellcraft.json"
  if command -v ffmpeg >/dev/null; then
    ffmpeg -loglevel error -f lavfi -i "sine=frequency=220:duration=3" -c:a libvorbis "$CONFIG_DIR/hellcraft/music/duel.ogg"
  fi
  PORTS=(-p 25566:25566)
else
  # a config written by 1.0.0 (old balance defaults, no configVersion, an old pack setting): it must be moved
  # to the new defaults
  echo '{"musicPackHost": "localhost", "monsterCapMultiplier": 1.75, "mobHealthPerDepth": 0.06, "fragmentChanceBase": 0.02}' > "$CONFIG_DIR/hellcraft.json"
fi
chmod -R a+rwX "$CONFIG_DIR"

if [ "$MC_VERSION" != "1.21.1" ]; then
  # the art ships in the mod (the client loads it from the jar)
  JAR=$(ls "$MODS_DIR"/hellcraft-*.jar | head -1)
  # grep reads a process substitution, not a pipe: grep -q stops early, and under pipefail the SIGPIPE it
  # sends unzip would count as a missing file
  for f in assets/hellcraft/items/blood_heart.json assets/hellcraft/models/item/lucifer_morning_star.json \
           assets/hellcraft/models/item/lucifer_emperor.json assets/hellcraft/textures/item/boss/lucifer_emperor.png \
           assets/hellcraft/textures/item/tithe_axe.png assets/hellcraft/items/vigil_candle.json assets/hellcraft/items/soul_anchor.json \
           assets/hellcraft/equipment/blood.json assets/hellcraft/textures/entity/equipment/humanoid/blood.png \
           assets/hellcraft/textures/entity/equipment/humanoid_leggings/blood.png \
           assets/hellcraft/textures/entity/holiday.png assets/hellcraft/textures/entity/holiday_glow.png \
           assets/hellcraft/textures/gui/sprites/hud/heart/full.png assets/hellcraft/textures/gui/sprites/hud/heart/rank_3/container.png \
           hellcraft.client.mixins.json; do
    grep -q "$f" <(unzip -l "$JAR") || { echo "The mod jar is missing $f"; exit 1; }
  done
  # every sound in sounds.json (cues from tools/gen_sounds.py, the rest from tools/audio/build_sounds.py) has its .ogg
  # in the jar, and none plays a vanilla file any more
  python3 - "$JAR" <<'CUES' || exit 1
import json, sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
names = set(z.namelist())
sounds = json.loads(z.read("assets/hellcraft/sounds.json"))
cues = [k for k in sounds if k.startswith("cue.")]
missing = [k for k in sounds for s in sounds[k]["sounds"]
           if "assets/hellcraft/sounds/" + s["name"].split(":", 1)[1] + ".ogg" not in names]
if not cues or missing:
    sys.exit("Sounds missing from the jar: %s (of %d)" % (missing, len(sounds)))
print("Cue sounds: %d, all in the jar" % len(cues))
print("Hellcraft sounds: %d events, all in the jar" % len(sounds))
CUES
  # item models (the boss models included) can only use textures stitched into the item or block atlas,
  # anything else draws as the black and magenta missing texture
  python3 - "$JAR" <<'PY' || exit 1
import json, sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
names = set(z.namelist())
bad = []
for n in sorted(names):
    if n.startswith("assets/hellcraft/models/") and n.endswith(".json"):
        for key, tex in json.loads(z.read(n)).get("textures", {}).items():
            if tex.startswith("#"):
                continue
            ns, path = tex.split(":", 1) if ":" in tex else ("minecraft", tex)
            # vanilla's armour trim overlays are stitched into the item atlas too (its paletted permutations)
            if not path.startswith(("item/", "block/")) and not (ns == "minecraft" and path.startswith("trims/items/")):
                bad.append(f"{n}: {key} = {tex} is outside the item and block atlases")
            elif ns == "hellcraft" and f"assets/hellcraft/textures/{path}.png" not in names:
                bad.append(f"{n}: {key} = {tex} is not in the jar")
print("\n".join(bad) if bad else "Every model texture is in the jar and an atlas")
sys.exit(1 if bad else 0)
PY
fi

docker run -d --name "$NAME" \
  -e EULA=TRUE -e TYPE=FABRIC -e VERSION="$MC_VERSION" \
  -e MODRINTH_PROJECTS=fabric-api \
  -e LEVEL_TYPE=hellcraft:inferno \
  -e ONLINE_MODE=FALSE -e MEMORY=3G -e ENABLE_RCON=true -e RCON_PASSWORD=smoketest \
  -e VIEW_DISTANCE=4 -e SIMULATION_DISTANCE=4 \
  -e PAUSE_WHEN_EMPTY_SECONDS=0 \
  -v "$MODS_DIR":/mods:ro \
  -v "$CONFIG_DIR":/config:ro \
  "${PORTS[@]}" \
  "$MC_IMAGE"

cleanup() {
  status=$?
  docker logs "$NAME" > "$LOG" 2>&1 || true
  if [ "$status" != 0 ]; then
    echo "---- server log (warnings, errors, Hellcraft) ----"
    grep -iE 'WARN|ERROR|Exception|hellcraft|lucifer|summon|display|paradiso|forge|vulcan|seraph|hall|prestige|ascend|advancement' "$LOG" | grep -v 'Marked chunk' | tail -80 || true
  fi
  docker rm -f "$NAME" >/dev/null 2>&1 || true
}
trap cleanup EXIT

echo "Waiting for the server to start..."
# grep a snapshot of the log: piping `docker logs` into `grep -q` trips pipefail (SIGPIPE) when grep exits early
started=0
for i in $(seq 1 180); do
  docker logs "$NAME" > "$LOG" 2>&1 || true
  if grep -q 'Done (' "$LOG"; then started=1; break; fi
  if [ "$(docker inspect -f '{{.State.Running}}' "$NAME")" != "true" ]; then
    tail -150 "$LOG"; echo "Server exited during startup"; exit 1
  fi
  sleep 5
done
[ "$started" = 1 ] || { tail -150 "$LOG"; echo "Server did not start in time"; exit 1; }

# rcon that fails fast (with a thread dump and the log tail) if the server's main thread stops answering
rcon() {
  local out
  if ! out=$(timeout 60 docker exec "$NAME" rcon-cli "$@" 2>&1) || echo "$out" | grep -q "i/o timeout"; then
    if echo "$out" | grep -q "i/o timeout" || [ -z "$out" ]; then
      echo "RCON did not answer '$*' - the server thread is stuck. Thread dump:"
      docker exec "$NAME" sh -c 'kill -3 $(pgrep -f "java" | head -1)' || true
      sleep 3
      docker logs "$NAME" 2>&1 | grep -A40 '"Server thread"' | head -80 || true
      docker logs "$NAME" 2>&1 | grep -v "^\s" | tail -60
      exit 1
    fi
  fi
  echo "$out"
}

rcon "hellcraft where"
rcon "hellcraft give nobody bane" || true  # needs a player; checks the command is registered
if [ "$MC_VERSION" != "1.21.1" ]; then
  help=$(rcon "revive")
  echo "$help"
  echo "$help" | grep -q "How to revive a ghost" || { echo "/revive does not explain reviving"; exit 1; }
  echo "$help" | grep -q "Gate of Hell at" || { echo "/revive does not say where the starter altar is"; exit 1; }
fi

if [ "$MC_VERSION" = "1.21.1" ] && [ -f "$CONFIG_DIR/hellcraft/music/duel.ogg" ]; then
  curl -fsS -o music-pack.zip http://localhost:25566/hellcraft-music.zip || { echo "Music pack not served"; exit 1; }
  unzip -l music-pack.zip
  unzip -l music-pack.zip | grep -q 'assets/hellcraft/sounds.json' || { echo "Pack has no sounds.json"; exit 1; }
  unzip -l music-pack.zip | grep -q 'assets/hellcraft/sounds/music/duel.ogg' || { echo "Pack has no track"; exit 1; }
  curl -s -o /dev/null -w '%{http_code}' http://localhost:25566/anything-else | grep -q 404 || { echo "Web server serves more than the pack"; exit 1; }
fi
rcon "hellcraft goto judecca" || true  # needs a player; checks the command is registered
if [ "$MC_VERSION" != "1.21.1" ]; then
  weapon=$(rcon "hellcraft give nobody weapon bloodletter" || true)
  echo "$weapon"
  echo "$weapon" | grep -qi "unknown or incomplete command" && { echo "/hellcraft give ... weapon is not registered"; exit 1; }
  armour=$(rcon "hellcraft give nobody armour" || true)
  echo "$armour"
  echo "$armour" | grep -qi "unknown or incomplete command" && { echo "/hellcraft give ... armour is not registered"; exit 1; }
  item=$(rcon "hellcraft give nobody item vigil" || true)
  echo "$item"
  echo "$item" | grep -qi "unknown or incomplete command" && { echo "/hellcraft give ... item is not registered"; exit 1; }
  cfg=$(docker exec "$NAME" cat /data/config/hellcraft.json)
  for want in '"configVersion": 9' '"championHealth": 90.0' '"championDamage": 1.25' '"parryCounterShare": 1.0' '"parryTicksPlayers": 3' '"playerHitCooldownTicks": 4' '"lessonSeconds": 120' '"tipSeconds": 30' '"bossHeartScaling": 0.5' '"monsterCapMultiplier": 1.0' '"mobHealthPerDepth": 0.03' '"fragmentChanceBase": 0.05' '"pveDeathsCostHearts": false' '"bindCostHearts": 0'; do
    echo "$cfg" | grep -qF "$want" || { echo "$cfg"; echo "Config was not migrated: missing $want"; exit 1; }
  done
  ghost=$(rcon "ghost" || true)
  echo "$ghost"
  echo "$ghost" | grep -q "Ghost powers" || { echo "/ghost does not explain the ghost powers"; exit 1; }
fi
rcon "locate biome hellcraft:judecca"
rcon "locate biome hellcraft:limbo"

# Force-generate one chunk in every ring along the east road, from the rim down to Lucifer's pit (the Walls of Dis'
# east gate at 1395 at the first size), and one off the road (a way down at 30 degrees, in Lust)
for r in 3450 3300 3080 2980 2770 2425 2100 1800 1530 1395 1240 1065 970 855 640 450 265 55 0; do
  rcon "forceload add $(sc $r) 0"
done
rcon "forceload add $LUST_X $LUST_Z"
echo "Generating..."
sleep 60
rcon "forceload query" || true
if [ "$MC_VERSION" != "1.21.1" ]; then
  # every Hellcraft system's time per tick, for admins of a big server
  perf=$(rcon "hellcraft perf" || true)
  echo "$perf"
  echo "$perf" | grep -q "Hellcraft tick: .* ms/tick on average over [0-9]* systems" || { echo "/hellcraft perf does not report tick times"; exit 1; }
  # load-test bots: fake players walking the circles, seen by Hellcraft's systems like real ones
  rcon "hellcraft debug bots 4"
  sleep 10
  bots=$(rcon "hellcraft debug bots status" || true)
  echo "$bots"
  echo "$bots" | grep -q "Bots test: 4 walking, 4 seen by the overworld" || { echo "The load-test bots are not in the world"; exit 1; }
  rcon "hellcraft perf" || true
  rcon "hellcraft debug bots stop"
fi
if [ "$MC_VERSION" != "1.21.1" ]; then
  # the Emperor's Spines: bone walkways over Cocytus at all four points of the compass, bent off the straight
  for p in "400 0" "0 400" "-400 0" "0 -400" "60 0"; do
    read -r px pz <<< "$p"
    rcon "forceload add $(( px - 16 )) $(( pz - 16 )) $(( px + 16 )) $(( pz + 16 ))" > /dev/null
  done
  spines=$(rcon "hellcraft debug test spine")
  echo "$spines"
  echo "$spines" | grep -q "Spine test OK" || { echo "The Emperor's Spines are not where they should be"; exit 1; }
  rcon "summon minecraft:zombie 402 -12 0"
  sleep 2
  zombie=$(rcon "execute if entity @e[type=minecraft:zombie,x=402,y=-12,z=0,distance=..8]" || true)
  echo "Zombie on the spine: $zombie"
  echo "$zombie" | grep -q "Test failed" || { echo "A monster survived on the Emperor's Spine"; exit 1; }
  rcon "summon minecraft:zombie 0 -12 -402"
  sleep 2
  zombie=$(rcon "execute if entity @e[type=minecraft:zombie,x=0,y=-12,z=-402,distance=..8]" || true)
  echo "Zombie on the north spine: $zombie"
  echo "$zombie" | grep -q "Test failed" || { echo "A monster survived on the north spine"; exit 1; }
  objectives=$(rcon "scoreboard objectives list")
  echo "$objectives"
  echo "$objectives" | grep -q "\[Hearts\]" || { echo "No hearts in the player list"; exit 1; }
  guide=$(rcon "guide" || true)
  echo "$guide"
  echo "$guide" | grep -qi "unknown or incomplete command" && { echo "/guide is not registered"; exit 1; }

  # Virgil's Rests: build Limbo's eight (one beside each road, four between), then check the altar, the safe ring and every new loot table
  rests=$(rcon "hellcraft build rests limbo")
  echo "$rests"
  echo "$rests" | grep -q "Built 8 Virgil's Rest" || { echo "Limbo's Virgil's Rests were not built"; exit 1; }
  read -r _ _ rx ry rz <<< "$(echo "$rests" | grep -oE 'limbo_east at -?[0-9]+ -?[0-9]+ -?[0-9]+')"
  rcon "forceload add $rx $rz" > /dev/null
  altar=$(rcon "execute if block $rx $ry $rz minecraft:respawn_anchor" || true)
  echo "Rest altar at $rx $ry $rz: $altar"
  echo "$altar" | grep -q "Test passed" || { echo "No Blood Altar at Virgil's Rest limbo_east"; exit 1; }
  rcon "summon minecraft:zombie $rx $((ry + 1)) $((rz + 3))"
  sleep 2
  zombie=$(rcon "execute if entity @e[type=minecraft:zombie,x=$rx,y=$ry,z=$rz,distance=..10]" || true)
  echo "Zombie at the Rest: $zombie"
  echo "$zombie" | grep -q "Test failed" || { echo "A monster survived inside Virgil's Rest"; exit 1; }
  for t in chests/virgils_rest_upper chests/virgils_rest_middle chests/virgils_rest_lower chests/heretic_tomb chests/altar_ruin \
           chests/feast_table chests/vault chests/fen_cache gameplay/guardian_spoils; do
    drop=$(rcon "loot spawn $rx $((ry + 2)) $rz loot hellcraft:$t" || true)
    echo "$t: $drop"
    echo "$drop" | grep -q "Dropped" || { echo "Loot table hellcraft:$t does not work"; exit 1; }
  done
  rcon "kill @e[type=minecraft:item]" > /dev/null || true
  cane=$(rcon "place feature hellcraft:sugar_cane $rx $((ry + 1)) $rz" || true)
  echo "Sugar cane: $cane"
  echo "$cane" | grep -qiE "unknown|can't find|invalid" && { echo "The sugar cane feature is missing"; exit 1; }
  # the Seven P's: a throwaway soul climbs all seven terraces, and the eighth is refused
  prest=$(rcon "hellcraft debug test prestige" || true)
  echo "$prest"
  echo "$prest" | grep -q "7 P's burned" || { echo "The Seven P's do not climb"; exit 1; }
  echo "$prest" | grep -q "the eighth refused" || { echo "An eighth P was burned"; exit 1; }
  # the Hall of the Damned beside the spawn: five pillars, each with its top three in glowing words (written while
  # someone is near: the smoke test has nobody, so it checks the words themselves with the inscriptions test)
  hall=$(rcon "hellcraft build hall" || true)
  echo "$hall"
  hpos=$(echo "$hall" | grep -oE -- '-?[0-9]+, -?[0-9]+, -?[0-9]+' | head -1 | tr -d ',')
  [ -n "$hpos" ] || { echo "The Hall of the Damned was not built"; exit 1; }
  read -r hx hy hz <<< "$hpos"
  rcon "forceload add $hx $hz" > /dev/null
  words=$(rcon "hellcraft debug test inscriptions" || true)
  echo "$words"
  echo "$words" | grep -q "Inscriptions OK" || { echo "Hellcraft's inscriptions (the words in place of signs) don't work"; exit 1; }
  # the landmarks by the spawn stand on the earth, not on a tree, and ones an older version left in the air come down
  rcon "forceload add $((hx - 16)) $((hz - 16)) $((hx + 32)) $((hz + 32))" > /dev/null
  sleep 5
  spawnground=$(rcon "hellcraft debug test spawnground" || true)
  echo "$spawnground"
  echo "$spawnground" | grep -q "Spawn ground OK" || { echo "The landmarks by the spawn don't stand on the ground"; exit 1; }
  rcon "forceload remove $((hx - 16)) $((hz - 16)) $((hx + 32)) $((hz + 32))" > /dev/null
  rcon "forceload add $hx $hz" > /dev/null
  board=$(rcon "hellcraft hall" || true)
  echo "$board"
  for heading in "MOST HEARTS" "TOP PRESTIGE" "LUCIFER SLAIN" "GUARDIANS SLAIN" "MOST DAMNED"; do
    echo "$board" | grep -q "$heading" || { echo "The Hall has no $heading board"; exit 1; }
  done
  # keeping the mighty in check: boss spoils once per cooldown, live settings, the bounty
  spoils=$(rcon "hellcraft debug test spoils" || true)
  echo "$spoils"
  echo "$spoils" | grep -q "Spoils test: FIRST TOO_SOON AGAIN" || { echo "Boss spoils can be farmed"; exit 1; }
  echo "$spoils" | grep -q "Style test: D B S SSS HELLISH" || { echo "Style ranks are wrong"; exit 1; }
  echo "$spoils" | grep -q "Rank bonus test: steps 00001234" || { echo "Style rank bonuses are wrong"; exit 1; }
  echo "$spoils" | grep -q "Boss animation test: feet=true lunge=true topple=true" || { echo "Boss models don't animate right"; exit 1; }
  ceiling=$(rcon "hellcraft config heartCeiling" || true)
  echo "$ceiling"
  echo "$ceiling" | grep -q "heartCeiling = 40" || { echo "The heart ceiling is not 40"; exit 1; }
  set=$(rcon "hellcraft config bountyMinHearts 30" || true)
  echo "$set"
  echo "$set" | grep -q "bountyMinHearts = 30" || { echo "Settings can't be changed live"; exit 1; }
  rcon "hellcraft config bountyMinHearts 25" > /dev/null
  bad=$(rcon "hellcraft config noSuchThing" || true)
  echo "$bad" | grep -q "No such setting" || { echo "Unknown settings are not refused"; exit 1; }
  bounty=$(rcon "hellcraft bounty now" || true)
  echo "$bounty"
  echo "$bounty" | grep -q "Nobody online has enough hearts" || { echo "The bounty marked somebody on an empty server"; exit 1; }
  for cmd in "hellcraft player nobody" "hellcraft player nobody bonus 0" "hellcraft player nobody reset" "hellcraft player nobody strip"; do
    out=$(rcon "$cmd" || true)
    echo "$cmd: $out"
    echo "$out" | grep -qi "unknown or incomplete command" && { echo "/$cmd is not registered"; exit 1; }
  done
  # the white room: a spare cell papered with white maps, then taken down again
  white=$(rcon "hellcraft debug test whiteroom" || true)
  echo "$white"
  echo "$white" | grep -q "1806/1806 frames, lit=true, white map=true, frames left after release=0" || { echo "The white room is not right"; exit 1; }
  for cmd in "hellcraft goto send nobody gate" "hellcraft player nobody unlock rests all" "hellcraft player nobody prestige" "hellcraft player nobody whiteroom" "hellcraft player nobody whiteroom release"; do
    out=$(rcon "$cmd" || true)
    echo "$cmd: $out"
    echo "$out" | grep -qi "unknown or incomplete command" && { echo "/$cmd is not registered"; exit 1; }
  done
  # the Forge of Dis: generate some of the reshaped Nether, then check its features and loot
  for p in "0 0" "300 0" "0 300" "-300 -300"; do
    read -r nx nz <<< "$p"
    rcon "execute in minecraft:the_nether run forceload add $nx $nz" > /dev/null
  done
  sleep 15
  for f in forge_ruin slag_heap chain_pillar vulcan_forge; do
    out=$(rcon "execute in minecraft:the_nether run place feature hellcraft:$f 0 80 0" || true)
    echo "Nether $f: $out"
    echo "$out" | grep -qiE "unknown|can't find|invalid" && { echo "Nether feature hellcraft:$f is missing"; exit 1; }
  done
  # 3.7: the forge of Vulcan nearest the middle, a structure generated with the Nether (the forge test then checks Vulcan's Anvil in it)
  vf=$(rcon "hellcraft goto vulcan")
  echo "$vf"
  echo "$vf" | grep -q "Vulcan's forge stands at" || { echo "No forge of Vulcan near the middle of the Nether"; exit 1; }
  # the Forge of Dis's own map (Phase 6): each region where ForgeGeometry puts it, crust on the Slag Sea's causeways
  forge=$(rcon "hellcraft debug test forge")
  echo "$forge"
  echo "$forge" | grep -q "Forge test OK" || { echo "The Forge of Dis is not laid out as it should be"; exit 1; }
  # a Cyclops on the mesa beside the Forge, against a dummy: each of his blows
  out=$(rcon "execute in minecraft:the_nether positioned 0 70 30 run hellcraft spawn cyclops")
  echo "$out"
  echo "$out" | grep -q "A Cyclops stands" || { echo "No Cyclops could be summoned"; exit 1; }
  rcon "execute in minecraft:the_nether run summon minecraft:villager 4 70 30 {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"smoke_dummy\"]}"
  for a in smash boulder quake combo; do
    out=$(rcon "execute in minecraft:the_nether positioned 0 70 30 run hellcraft debug cyclops $a")
    echo "$out"
    echo "$out" | grep -q "The Cyclops uses $a" || { echo "The Cyclops could not use $a"; exit 1; }
    sleep 4
  done
  rcon "execute in minecraft:the_nether run kill @e[type=hellcraft:cyclops]"
  rcon "execute in minecraft:the_nether run kill @e[tag=smoke_dummy]"
  drop=$(rcon "loot spawn $rx $((ry + 2)) $rz loot hellcraft:chests/forge_ruin" || true)
  echo "$drop" | grep -q "Dropped" || { echo "$drop"; echo "The forge ruin loot table does not work"; exit 1; }
  rcon "kill @e[type=minecraft:item]" > /dev/null || true
  # Purgatory and Paradiso (Phase 7): their own dimensions; the Ascent on Purgatory's summit, every sphere's island,
  # the gates and Beatrice's bell; the angels; the relics
  rcon "execute in hellcraft:purgatory run forceload add 0 0 0 8" > /dev/null
  sleep 2
  gate=$(rcon "execute in hellcraft:purgatory if block 0 131 8 minecraft:end_gateway" || true)
  echo "The Ascent: $gate"
  echo "$gate" | grep -q "Test passed" || { echo "The Ascent is not on Purgatory's summit"; exit 1; }
  paradiso=$(rcon "hellcraft debug test paradiso" || true)
  echo "$paradiso"
  echo "$paradiso" | grep -q "Paradiso test OK" || { echo "Paradiso is not laid out as it should be"; exit 1; }
  mending=$(rcon "hellcraft debug test mending" || true)
  echo "$mending"
  echo "$mending" | grep -q "Paradiso restore test OK" || { echo "Paradiso doesn't put itself back as it was made"; exit 1; }
  angels=$(rcon "execute in hellcraft:paradiso positioned 49 66 0 run hellcraft spawn angels" || true)
  echo "$angels"
  echo "$angels" | grep -qE "[1-9][0-9]* angels descend" || { echo "No angels came"; exit 1; }
  rcon "execute in hellcraft:paradiso run kill @e[tag=hellcraft_angel]" > /dev/null || true
  # the host: angels wheeling round every sphere, and the swarm round the Rose
  host=$(rcon "hellcraft spawn host" || true)
  echo "$host"
  echo "$host" | grep -qE "([6-9]|[1-9][0-9]+) angels join the host" || { echo "The heavens have no host of angels"; exit 1; }
  rcon "execute in hellcraft:paradiso run kill @e[type=hellcraft:angel]" > /dev/null || true
  # the guardians' lifts down to the next circle (REVAMP Q2)
  lifts=$(rcon "hellcraft debug test lifts" || true)
  echo "$lifts"
  echo "$lifts" | grep -q "Lifts test OK" || { echo "A guardian's lift lands in the wrong place"; exit 1; }
  # Hellcraft's combat: stamina, the dodge roll's cost and safe ticks, the guard's facing, every move's timing
  combat=$(rcon "hellcraft debug test combat" || true)
  echo "$combat"
  echo "$combat" | grep -q "Combat self-test OK" || { echo "The combat self-test failed"; exit 1; }
  # farming blood thins it: a casual hunt keeps most of its fragment chance, a mob farm almost none
  farm=$(rcon "hellcraft debug test farm" || true)
  echo "$farm"
  echo "$farm" | grep -q "Farm decay test OK" || { echo "The blood farming decay is wrong"; exit 1; }
  # the boss rules (2026-12-11): notches, hellfire through iron, wrath, the hit cap, Lucifer's party health
  balance=$(rcon "hellcraft debug test balance" || true)
  echo "$balance"
  echo "$balance" | grep -q "Boss balance test OK" || { echo "The boss balance rules are wrong"; exit 1; }
  # bosses' hit boxes beyond their main one (Cerberus's heads, Geryon's and Minos's tails): they follow the model and pass blows on
  hitbox=$(rcon "hellcraft debug test hitbox" || true)
  echo "$hitbox"
  echo "$hitbox" | grep -q "Boss hit box test OK" || { echo "The bosses' hit boxes are wrong"; exit 1; }
  # the secret ways down: sites off the roads, lairs and Rests, each landing in the next circle; the first one built
  secrets=$(rcon "hellcraft debug test secrets" || true)
  echo "$secrets"
  echo "$secrets" | grep -q "Secrets test OK" || { echo "The secret ways down are wrong or not built"; exit 1; }
  # the Pilgrimage: set out, reach a circle, die (the Stone remembers), set out again and finish; the hardcore rule
  pilgrim=$(rcon "hellcraft debug test pilgrimage" || true)
  echo "$pilgrim"
  echo "$pilgrim" | grep -q "Pilgrimage test OK" || { echo "The Pilgrimage does not keep its rules"; exit 1; }
  # the arena teleport (an op command: no players here, so it can only fail to find one)
  arena=$(rcon "hellcraft goto arena minos 2 @a" || true)
  echo "$arena"
  echo "$arena" | grep -qi "unknown or incomplete command\|incorrect argument" && { echo "/hellcraft goto arena is not registered"; exit 1; }
  # the testing loadout (an op command, for single player with cheats and servers alike)
  kit=$(rcon "hellcraft give nobody kit" || true)
  echo "$kit"
  echo "$kit" | grep -qi "unknown or incomplete command" && { echo "/hellcraft give ... kit is not registered"; exit 1; }
  # the relics are real items (3.0): an unknown one fails to parse; a known one finds no player to give it to
  for r in halo seraph_wings beatrices_rose; do
    out=$(rcon "hellcraft give nobody item $r" || true)
    echo "$out" | grep -qi "unknown item" && { echo "Relic $r is unknown"; exit 1; }
    out=$(rcon "give @a hellcraft:$r" || true)
    echo "$out" | grep -qi "unknown item" && { echo "hellcraft:$r is not a registered item"; exit 1; }
  done
  # no strongholds in the Inferno: the only way into Paradiso is from Purgatory's summit
  stronghold=$(rcon "locate structure minecraft:stronghold" || true)
  echo "$stronghold"
  echo "$stronghold" | grep -qi "nearest" && { echo "There is a stronghold in the Inferno"; exit 1; }
  list=$(rcon "hellcraft rests")
  echo "$list" | grep -q "heresy_east" || { echo "/hellcraft rests does not list the Rests"; exit 1; }
fi

if [ "$MC_VERSION" != "1.21.1" ]; then
  layers=$(rcon "hellcraft debug test maplayers")
  echo "$layers" | grep -q "golden apple; stall|1|-2|A/B|c" || { echo "The Map of Hell's layers are wrong: $layers"; exit 1; }
  altarscreen=$(rcon "hellcraft debug test altarscreen")
  echo "$altarscreen"
  echo "$altarscreen" | grep -q "gate group=The Gate of Hell; rest group=.*; fields=9; on=true" || { echo "The Blood Altar screen's places are wrong"; exit 1; }
  blocks=$(rcon "hellcraft debug test blocks")
  echo "$blocks"
  echo "$blocks" | grep -q "brazier fed=true guards near=true far=false gone=false; snare=true; bell=0 again=-1; vent=9; items=true" || { echo "The new blocks are wrong"; exit 1; }
  censer=$(rcon "hellcraft debug test censer")
  echo "$censer"
  echo "$censer" | grep -q "thief=true harpy=true zombie=true malacoda=false warden=false cow=false; thief takes bread=true sword=false heart=false fragment=true of64=8 of5=3 of1=1" || { echo "The Warding Censer or the thieves are wrong"; exit 1; }
  prot=$(rcon "hellcraft debug test protect")
  echo "$prot"
  echo "$prot" | grep -q "gate=true gate deep=false dis=true lair=true castle=true wilds=false" || { echo "Landmark protection is wrong"; exit 1; }
  staff=$(rcon "hellcraft staff")
  echo "$staff" | grep -q "moderator: player, bounty, hall, help, staff, perf, where, protect" || { echo "Staff levels are wrong: $staff"; exit 1; }
  echo "$staff" | grep -q "admin: player hearts, player bonus, player prestige, player reset, player strip, revive, give, malebranche, keys, config, reload, discord, debug bots" \
    || { echo "Admin staff levels are wrong: $staff"; exit 1; }
  # the command tree: every /hellcraft word has a help line, and /hellcraft help lists the topics
  cmds=$(rcon "hellcraft debug test commands")
  echo "$cmds"
  echo "$cmds" | grep -q "Commands test OK" || { echo "The /hellcraft commands and their help disagree: $cmds"; exit 1; }
  help=$(rcon "hellcraft help")
  echo "$help" | grep -q "bosses" || { echo "/hellcraft help does not list the topics: $help"; exit 1; }
  help=$(rcon "hellcraft help debug")
  echo "$help" | grep -q "Self-checks: .*wallrooms" || { echo "/hellcraft help debug does not list the self-checks: $help"; exit 1; }
  # a Blood Crypt built deep under Lust: its altar, spawner, chests and Blood Ore
  crypt=$(rcon "hellcraft debug test crypt")
  echo "$crypt"
  echo "$crypt" | grep -q "altar=true spawners=1 chests=3 ores=true; blood ore item=true; loose=0 astray=0" || { echo "The Blood Crypt or Blood Ore is wrong"; exit 1; }
  # fair play: no PvP in the Dark Wood, the Shore and Limbo; killing a soul with under half your hearts takes nothing
  fair=$(rcon "hellcraft debug test fairness")
  echo "$fair"
  echo "$fair" | grep -q "dark_wood=true limbo=true lust=false; 10 vs 25 bullying=true, 15 vs 25 bullying=false; repeat first=false again=true later=false; lost at 15=1 at 16=2 at 1=1; gain at 15=0 at 16=4; giant 10 vs 15=true 10 vs 14=false" || { echo "The fairness rules are wrong"; exit 1; }
  # Limbo's Noble Castle: its walls stand, and its nine shades are home
  rcon "forceload add $(( $(sc 2760) - 56 )) -56 $(( $(sc 2760) + 56 )) 56" > /dev/null
  sleep 3
  castle=$(rcon "hellcraft debug test castle")
  echo "$castle"
  echo "$castle" | grep -q "standing=true; shades=9/9; Shades test: 9 shades, misplaced: none" || { echo "The Noble Castle or its shades are missing"; exit 1; }
  rcon "forceload remove $(( $(sc 2760) - 56 )) -56 $(( $(sc 2760) + 56 )) 56" > /dev/null
  # the upper circles' rules: Lust's wind streams, Gluttony's mud, Greed's hoarders, Wrath's sullen
  layers=$(rcon "hellcraft debug test layers")
  echo "$layers"
  echo "$layers" | grep -q "mud soft=true roots soft=false stone soft=false; 72 wind streams (this world's own), in Lust=true; sullen spots on a line across the Styx=true" \
    || { echo "The layer rules are wrong"; exit 1; }
  echo "$layers" | grep -q "4 ingots draw 0, 20 draw 1, a stack of blocks (576) draws 6; a gold block is worth 9 ingots" || { echo "Greed's hoarders are wrong"; exit 1; }
  # open sky over the roads (3.7.1): nothing stands over the paving along the east road, the walls and castle aside
  road=$(rcon "hellcraft debug test road")
  echo "$road"
  echo "$road" | grep -q "covered=0" || { echo "Something hangs over the Pilgrim Road"; exit 1; }
  # (new worlds have no roads since 2026-12-17, a world option: the test then says so instead of counting columns)
  echo "$road" | grep -qE "Road test: ([1-9][0-9]* columns|the roads are switched off)" || { echo "The road test found no road to check"; exit 1; }
  # the Inferno world's options (create-world screen's Customize, kept in level.dat): a fresh world from the preset has its defaults
  options=$(rcon "hellcraft debug test worldoptions")
  echo "$options"
  echo "$options" | grep -q "World options test OK: circles large (radius 8750), roads off, ground own, ruined altars on, Lust's wind own, secret ways on, tomb fire on, wall rooms on" || { echo "The world options are wrong"; exit 1; }
  docker logs "$NAME" > "$LOG" 2>&1 || true
  grep -q "Inferno world options: circles large (radius 8750), roads off" "$LOG" || { echo "The world options weren't put in use as the overworld loaded"; exit 1; }
  # Lust's wind can be reshaped by operators (3.7): reverse, move and add streams, sent intact
  wind=$(rcon "hellcraft debug test wind")
  echo "$wind"
  echo "$wind" | grep -q "Wind edit test OK" || { echo "Lust's wind can't be reshaped"; exit 1; }
  # holiday accessories (looks only): the calendar's windows and Easter, and an operator can pin a holiday
  holiday=$(rcon "hellcraft debug test holiday")
  echo "$holiday"
  echo "$holiday" | grep -q "Holiday test OK" || { echo "The holiday calendar is wrong"; exit 1; }
  pinned=$(rcon "hellcraft holiday halloween")
  echo "$pinned"
  echo "$pinned" | grep -q "It's Halloween" || { echo "/hellcraft holiday can't pin a holiday"; exit 1; }
  rcon "hellcraft holiday auto" > /dev/null
  rcon "summon hellcraft:hoarder $LUST_X 200 $LUST_Z {NoAI:1b,Tags:[\"smoke_hoarder\"]}"
  hoarder=$(rcon "execute if entity @e[type=hellcraft:hoarder,tag=smoke_hoarder]" || true)
  echo "Hoarder: $hoarder"
  echo "$hoarder" | grep -q "Test passed" || { echo "A hoarder could not be summoned"; exit 1; }
  rcon "kill @e[type=hellcraft:hoarder,tag=smoke_hoarder]" > /dev/null || true
  # Hell's own monsters, upper and lower
  # Lower Hell's rules: the tombs, the Sands' rhythm, the centaurs' posts by the fords, Malebolge's lies
  lower=$(rcon "hellcraft debug test lower")
  echo "$lower"
  echo "$lower" | grep -q "=false" && { echo "Lower Hell's rules are wrong"; exit 1; }
  echo "$lower" | grep -q "16 centaur posts" || { echo "The fords have no centaur posts"; exit 1; }
  echo "$lower" | grep -q "thicket=true, road clear=true" || { echo "The Wood of the Suicides is no thicket (or its trees block the road)"; exit 1; }
  echo "$lower" | grep -q "thorns carried=true, branches=true" || { echo "The Wood's thorns have no item, or breaking its branches would bring no harpies"; exit 1; }
  echo "$lower" | grep -q "8 fake Rests" || { echo "Malebolge has no fake Rests"; exit 1; }
  for m in lovers glutton wrathful heretic centaur harpy mimic thief malebranche malacoda; do
    rcon "summon hellcraft:$m $LUST_X 200 $LUST_Z {NoAI:1b,Tags:[\"smoke_monster\"]}" > /dev/null
    there=$(rcon "execute if entity @e[type=hellcraft:$m,tag=smoke_monster]" || true)
    echo "$m: $there"
    echo "$there" | grep -q "Test passed" || { echo "A $m could not be summoned"; exit 1; }
  done
  rcon "kill @e[tag=smoke_monster]" > /dev/null || true
  # the damned in their torments: one soul of each circle's punishment, struck with everything the circles have, unhurt
  damned=$(rcon "hellcraft debug test damned")
  echo "$damned"
  echo "$damned" | grep -q "Damned test: 18 punishments, all invulnerable=true, fireproof=true, unpushable=true, sounds=true" \
    || { echo "The damned are missing, or can be hurt or pushed"; exit 1; }
  # the blood gear is real items, and the circles' own enchantments loaded
  gear=$(rcon "hellcraft debug test gear")
  echo "$gear"
  echo "$gear" | grep -q "real items=true, old ones count=true; 5 circle enchantments" || { echo "The blood gear or the circle enchantments are broken"; exit 1; }
  # Antaeus stands in the ice below the Well, his hand on the rim, and the cleft below it is open
  antaeus=$(rcon "hellcraft debug test antaeus")
  echo "$antaeus"
  echo "$antaeus" | grep -q "Antaeus OK" || { echo "Antaeus's ride is broken"; exit 1; }
  # Cocytus: braziers stand on the ice (unlit), and Lucifer's wings beat across Hell
  brazier=$(rcon "hellcraft debug test brazier")
  echo "$brazier"
  echo "$brazier" | grep -q "Brazier OK" || { echo "No brazier on the ice of Cocytus"; exit 1; }
  # 26.4: crevasses under brittle ice open in the lake, never by a brazier
  crevasse=$(rcon "hellcraft debug test crevasse")
  echo "$crevasse"
  echo "$crevasse" | grep -q "Crevasse OK" || { echo "The crevasses of Cocytus are wrong"; exit 1; }
  rcon "hellcraft wingbeat" > /dev/null
  # the Fen's ferry: lighting a watchtower's beacons calls it
  ferry=$(rcon "hellcraft debug test ferry")
  echo "$ferry"
  echo "$ferry" | grep -q "called to tower 1" || { echo "The ferry could not be called"; exit 1; }
  # the dialogue box (what characters say goes there, not in chat)
  dialogue=$(rcon "hellcraft debug test dialogue")
  echo "$dialogue"
  echo "$dialogue" | grep -q "Dialogue OK" || { echo "The dialogue test failed"; exit 1; }
  # bosses don't talk over themselves: passing remarks are spaced out and dropped, never queued
  chatter=$(rcon "hellcraft debug test chatter")
  echo "$chatter"
  echo "$chatter" | grep -q "Boss chatter OK" || { echo "The boss chatter test failed"; exit 1; }
  # Seraph Wings: one pair per Seraph kill, to the best fighter ranked S or better, once per soul
  wings=$(rcon "hellcraft debug test wings")
  echo "$wings"
  echo "$wings" | grep -q "Wings test OK" || { echo "The Seraph Wings test failed"; exit 1; }
  # Minos's judgement: made-up souls are judged by what they've done (the enchanter is a Heretic, six turns of the tail)
  judge=$(rcon "hellcraft debug test judge")
  echo "$judge"
  echo "$judge" | grep -q "Judgement test OK" || { echo "Minos's judgement is wrong"; exit 1; }
  # the champions of the circles: one of each brought out, its name, affixes, health and glow checked, then taken away
  champ=$(rcon "hellcraft debug test champion")
  echo "$champ"
  echo "$champ" | grep -q "Champion test OK" || { echo "The champions of the circles are wrong"; exit 1; }
  # waymarks on the Map of Hell: placed, renamed, shared, guarded from others and removed
  # every Rest has a name of its own, and a player's name for one is kept, cleaned and seen only by them
  restnames=$(rcon "hellcraft debug test restnames")
  echo "$restnames"
  echo "$restnames" | grep -q "Rest names test: 76 Rests, all named apart=true (Circle II.*Lust, southeast); kept=true private=true shortened=true undone=true; altars: Blood Altar in Gluttony named=true undone=true" \
    || { echo "Naming Rests is wrong"; exit 1; }
  # a ruined altar is a small Rest: its ring keeps monsters and hazards off, and stops when the altar is broken
  ruins=$(rcon "hellcraft debug test ruins")
  echo "$ruins"
  echo "$ruins" | grep -q "Ruined altars test: found=true protects=true outside=true broken stops=true" || { echo "Ruined altars don't protect"; exit 1; }
  waymarks=$(rcon "hellcraft debug test waymarks")
  echo "$waymarks"
  echo "$waymarks" | grep -q "Waymarks test OK" || { echo "Waymarks don't work"; exit 1; }
  # the Labyrinths beside the Minotaur's lairs: one way through each maze, to his arena
  maze=$(rcon "hellcraft debug test labyrinth")
  echo "$maze"
  echo "$maze" | grep -q "Labyrinth test OK" || { echo "The Labyrinth is broken"; exit 1; }
  # the gatehouses: a stair that can be walked from the ground to the roof of every tower, clear of its doors
  gatehouse=$(rcon "hellcraft debug test gatehouse")
  echo "$gatehouse"
  echo "$gatehouse" | grep -q "Gatehouse test OK" || { echo "The gatehouses are broken"; exit 1; }
  # the walls: rooms built into the Gate of Hell's wall and the Walls of Dis, each inside its wall
  walls=$(rcon "hellcraft debug test wallrooms")
  echo "$walls"
  echo "$walls" | grep -q "Wall rooms test OK" || { echo "The wall rooms are broken"; exit 1; }
  # first steps: Virgil's lessons for new souls
  lessons=$(rcon "hellcraft debug test lessons")
  echo "$lessons"
  echo "$lessons" | grep -q "Lessons test OK" || { echo "Virgil's lessons are broken"; exit 1; }
  # the Keys of Peter: one real set, old copies crumble, fireproof
  keys=$(rcon "hellcraft debug test keys")
  echo "$keys"
  echo "$keys" | grep -q "Keys test OK" || { echo "The Keys of Peter are broken"; exit 1; }
  # the onlookers: a shade in a soul's skin stands still, can't be hurt, fades, and a stray from before a restart is cleared
  onlooker=$(rcon "hellcraft debug test onlooker")
  echo "$onlooker"
  echo "$onlooker" | grep -q "Onlookers test OK" || { echo "The onlookers are broken"; exit 1; }
  # the danger language: red and purple blows can't be blocked (hellcraft:judgement is in minecraft:bypasses_shield)
  danger=$(rcon "hellcraft debug test danger")
  echo "$danger"
  echo "$danger" | grep -q "bypasses shields: true" || { echo "Unblockable boss blows can be blocked"; exit 1; }
  # guests (docs/BEDROCK.md): every block, item, sound and creature of ours has a vanilla stand-in for players without the mod
  guests=$(rcon "hellcraft debug test guests")
  echo "$guests"
  echo "$guests" | grep -q "Guests OK (setting: off;" || { echo "Something of Hellcraft's has no vanilla stand-in for guests"; exit 1; }
  # the circle guardians: wake each one, give it something to fight, run every attack, then slay it
  declare -A ATTACKS=([minos]="strike tail sentence coil verdict rend" [cerberus]="bite maws filth howl charge heads pounce maul lash" [plutus]="fist gold lunge pape coins pummel backhand" \
                      [phlegyas]="oar sweep wave grab hands backwash flurry" \
                      [furies]="talons shriek lash tear cross medusa" [farinata]="disdain pyres exile prophecy scorn" [minotaur]="gore charge stomp frenzy rush kick leap" \
                      [geryon]="sting falseface coil dive feint passes" [vulcan]="strike hammerfall molten chains forgeborn seams stoke anvil whirl" \
                      [seraph]="wings fire coal gloria host turning dance")
  # a guardian woken Unbound (as for a soul who has beaten Lucifer): its name, its tag, then it's put back to sleep
  out=$(rcon "hellcraft boss minos summon unbound")
  echo "$out"
  echo "$out" | grep -q "Minos Unbound awakens" || { echo "Minos could not be woken Unbound"; exit 1; }
  sleep 3
  unb=$(rcon "execute if entity @e[tag=hellcraft_unbound,tag=hellcraft_guardian_body]" || true)
  echo "Unbound body: $unb"
  echo "$unb" | grep -q "Test passed" || { echo "The Unbound guardian has no Unbound body"; exit 1; }
  rcon "hellcraft boss minos stop"
  sleep 3
  # 3.7: a guardian wakes in each of its lairs on its own (two fights of Cerberus at once, in opposite quarters)
  one=$(rcon "execute positioned 3000 100 3000 run hellcraft boss cerberus summon")
  two=$(rcon "execute positioned -3000 100 -3000 run hellcraft boss cerberus summon")
  again=$(rcon "execute positioned -3000 100 -3000 run hellcraft boss cerberus summon")
  echo "$one / $two / $again"
  echo "$one" | grep -q "awakens" && echo "$two" | grep -q "awakens" || { echo "A guardian can't fight in two lairs at once"; exit 1; }
  echo "$again" | grep -q "already awake in lair" || { echo "A guardian woke twice in one lair"; exit 1; }
  sleep 3
  rcon "hellcraft boss cerberus stop"
  rcon "hellcraft boss cerberus stop"
  sleep 3
  for g in minos cerberus plutus phlegyas furies farinata minotaur geryon vulcan seraph; do
    out=$(rcon "hellcraft boss $g summon")
    echo "$out"
    echo "$out" | grep -q "awakens" || { echo "Guardian $g could not be summoned"; exit 1; }
    sleep 3
    # its fight music (music/BossTheme): the first phase's track, read from the jar with its length
    docker logs "$NAME" > "$LOG" 2>&1 || true
    grep -qE "Boss music: ${g}_1 \([1-9][0-9]* s\)" "$LOG" || { echo "Guardian $g has no fight music"; exit 1; }
    rcon "execute at @e[tag=hellcraft_guardian_body,limit=1] run summon minecraft:villager ~4 ~ ~ {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"smoke_dummy\"]}"
    # every guardian has a real body (animated on the client)
    if [ "$g" = furies ]; then
      shown=$(rcon "execute if entity @e[type=hellcraft:fury,tag=hellcraft_guardian_body]" || true)
    else
      shown=$(rcon "execute if entity @e[type=hellcraft:$g,tag=hellcraft_guardian_body]" || true)
    fi
    echo "$g's model: $shown"
    echo "$shown" | grep -q "Test passed" || { echo "Guardian $g has no model"; exit 1; }
    for a in ${ATTACKS[$g]}; do
      out=$(rcon "hellcraft boss $g attack $a")
      echo "$out"
      echo "$out" | grep -q " uses $a" || { echo "Guardian $g could not use $a"; exit 1; }
      sleep 3
    done
    rcon "hellcraft boss $g status"
    rcon "hellcraft boss $g slay"
    # a real body plays its death (Minos's takes 3.5 s) before it goes
    sleep 6
    left=$(rcon "execute if entity @e[tag=hellcraft_guardian_body]" || true)
    echo "$g left behind: $left"
    echo "$left" | grep -q "Test failed" || { echo "Guardian $g's body was left behind"; exit 1; }
    if [ "$g" = furies ]; then
      gone=$(rcon "execute if entity @e[type=hellcraft:medusa]" || true)
      echo "Medusa after the Furies: $gone"
      echo "$gone" | grep -q "Test failed" || { echo "Medusa outlived the Furies"; exit 1; }
    fi
    if [ "$g" = geryon ]; then
      # beaten, Geryon stays at the brink to fly souls down
      # (by the log: the lair's chunks unload once the fight is over, so a selector can miss him)
      sleep 1
      docker logs "$NAME" > "$LOG" 2>&1 || true
      grep "Geryon perches at the brink" "$LOG" || { echo "Geryon did not stay to carry souls down"; exit 1; }
    fi
    rcon "kill @e[tag=smoke_dummy]"
  done
  # the finishing blow (docs/BOSS_DESIGN.md): a guardian's first fatal blow leaves it kneeling; the next blow ends it
  rcon "hellcraft boss minos summon"
  # past his entrance (he can't be hurt while he rises)
  sleep 12
  # a parry strikes a boss back, a boss-sized share, even just after he was struck (Guard.counter); a spell may shield him, so try thrice
  parried=""
  for try in 1 2 3; do
    parried=$(rcon "hellcraft debug parry minos" || true)
    echo "$parried"
    echo "$parried" | grep -q "Parry test OK" && break
    sleep 2
  done
  echo "$parried" | grep -q "Parry test OK" || { echo "A parry doesn't strike Minos back: $parried"; exit 1; }
  rcon "damage @e[tag=hellcraft_guardian_body,limit=1] 100000 minecraft:generic" || true
  sleep 2
  docker logs "$NAME" > "$LOG" 2>&1 || true
  grep -q "Guardian minos kneels for the finishing blow" "$LOG" || { echo "Minos didn't kneel for the finishing blow"; exit 1; }
  knelt=$(rcon "hellcraft boss minos status")
  echo "$knelt"
  echo "$knelt" | grep -q " 1/" || { echo "Minos kneeling isn't on his last sliver of health: $knelt"; exit 1; }
  rcon "damage @e[tag=hellcraft_guardian_body,limit=1] 5 minecraft:generic" || true
  sleep 6
  docker logs "$NAME" > "$LOG" 2>&1 || true
  [ "$(grep -c "Guardian slain: minos" "$LOG")" -ge 2 ] || { echo "The finishing blow didn't end Minos"; exit 1; }
  # /hellcraft boss respawn: a beaten guardian needn't sleep guardianRespawnMinutes
  rest=$(rcon "hellcraft boss list" || true)
  echo "$rest"
  echo "$rest" | grep -q "Minos, lair" || { echo "/hellcraft boss list doesn't show Minos resting: $rest"; exit 1; }
  back=$(rcon "hellcraft boss respawn minos" || true)
  echo "$back"
  echo "$back" | grep -q "Back now.*Minos" || { echo "/hellcraft boss respawn didn't wake Minos: $back"; exit 1; }
  rest=$(rcon "hellcraft boss list" || true)
  echo "$rest" | grep -q "Minos, lair" && { echo "Minos still rests after /hellcraft boss respawn: $rest"; exit 1; }
  rcon "hellcraft boss respawn all" | grep -q "can already be fought\|Back now" || { echo "/hellcraft boss respawn all failed"; exit 1; }
  # the Chronicle (net/News): the server's news kept with the world, guardians slain among it; Discord webhooks recognised
  chron=$(rcon "chronicle" || true)
  echo "$chron"
  echo "$chron" | grep -q "slew" || { echo "The Chronicle didn't record the guardians slain"; exit 1; }
  disc=$(rcon "hellcraft discord check" || true)
  echo "$disc"
  echo "$disc" | grep -q "webhook=true discordapp=true other sites=false" || { echo "Discord webhooks aren't recognised"; exit 1; }
  contracts=$(rcon "hellcraft debug test contracts" || true)
  echo "$contracts"
  echo "$contracts" | grep -q "stranger paid 0, hunter paid 4, open after false; bounty pays a stranger 3; about 350 m northeast; close by; 347 m northeast, at 1234 -567" || { echo "Contracts don't pay their hunters"; exit 1; }
  firsts=$(rcon "chronicle firsts" || true)
  echo "$firsts"
  echo "$firsts" | grep -qE "Nobody has been first|Named by the first" || { echo "/chronicle firsts is not registered"; exit 1; }
  duels=$(rcon "hellcraft debug test duels" || true)
  echo "$duels"
  echo "$duels" | grep -q "even +16, favourite +8, underdog +24; rated yyyn" || { echo "Duel ratings are wrong"; exit 1; }
  hunt=$(rcon "hellcraft debug test malebranche" || true)
  echo "$hunt"
  echo "$hunt" | grep -q "10 demons led by Barbariccia; Lower Hell is circles 6,7,8,9; hunt on: false" || { echo "The Malebranche hunt is wrong"; exit 1; }
  steeds=$(rcon "hellcraft debug test steeds" || true)
  echo "$steeds" | grep -q "steeds cost 3 fragments for 20 min; hired now: 0" || { echo "Steeds are wrong: $steeds"; exit 1; }
  bazaar=$(rcon "hellcraft debug test bazaar" || true)
  echo "$bazaar" | grep -q "tithe 1->0 10->9 64->57; in Fraud true" || { echo "The Bazaar is wrong: $bazaar"; exit 1; }
  comp=$(rcon "hellcraft debug test companies" || true)
  echo "$comp" | grep -q "tags HELL=true ab=true A=false TOOLONG=false D1S=true; a coloured, bracketed name -> 'Dis'" || { echo "Companies are wrong: $comp"; exit 1; }
  sides=$(rcon "hellcraft debug test sides" || true)
  echo "$sides" | grep -q "holds 3=guelph 5=none 7=none" || { echo "Sides are wrong: $sides"; exit 1; }
  ward=$(rcon "ward" || true)
  echo "$ward" | grep -q "player is required" || { echo "/ward is not registered: $ward"; exit 1; }
  nohook=$(rcon "hellcraft debug discord" || true)
  echo "$nohook" | grep -q "No Discord webhook is set" || { echo "/hellcraft debug discord doesn't say how to set a webhook"; exit 1; }
fi

# Lucifer: run the whole fight against a dummy target in the pit (between the Emperor's body and the ice pillars)
rcon "summon minecraft:villager 20 -50 4 {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b}"
rcon "hellcraft boss lucifer summon"
second=$(rcon "hellcraft boss lucifer summon")
echo "$second"
echo "$second" | grep -q "already fighting" || { echo "A second Lucifer could be summoned"; exit 1; }
sleep 18
# the pit must stay loaded (and Lucifer alive, not 'defeated') even if every chunk is unloaded
rcon "forceload remove all"
sleep 8
status=$(rcon "hellcraft boss lucifer status")
echo "$status"
echo "$status" | grep -q "phase=DUEL" || { echo "Fight advanced on its own after the chunks were unloaded"; exit 1; }
echo "$status" | grep -q "avatar=present" || { echo "Lucifer went missing after the chunks were unloaded"; exit 1; }
echo "$status" | grep -q "trueForm=present" || { echo "The Emperor isn't asleep in the pit during the duel"; exit 1; }
echo "$status" | grep -q "awake=false" || { echo "The Emperor woke too early"; exit 1; }
seraph=$(rcon "execute if entity @e[type=hellcraft:fallen_seraph,tag=hellcraft_lucifer]" || true)
echo "The Fallen Seraph in the duel: $seraph"
echo "$seraph" | grep -q "Test passed" || { echo "The Fallen Seraph is missing from the duel"; exit 1; }
for a in slash sweep stars lunge flurry feint dive crescent dance rush; do
  out=$(rcon "hellcraft boss lucifer attack $a")
  echo "$out"
  echo "$out" | grep -q "The Seraph uses" || { echo "The Seraph could not use $a"; exit 1; }
  sleep 4
done
rcon "hellcraft boss lucifer skip"   # -> enraged
sleep 8
rcon "hellcraft boss lucifer attack lunge"
sleep 3
rcon "hellcraft boss lucifer skip"   # -> the Seraph breaks, the Emperor wakes
sleep 16
status=$(rcon "hellcraft boss lucifer status")
echo "$status"
echo "$status" | grep -q "phase=TRUE_FORM" || { echo "The Emperor's fight did not start"; exit 1; }
echo "$status" | grep -q "awake=true" || { echo "The Emperor did not wake"; exit 1; }
echo "$status" | grep -q "avatar=none\|avatar=missing" || { echo "The Fallen Seraph outlived his break"; exit 1; }
floor=$(echo "$status" | sed -n 's/.*floor=\(-\{0,1\}[0-9]*\).*/\1/p')
out=$(rcon "hellcraft boss lucifer attack slam")
echo "$out"
echo "$out" | grep -q "The Emperor uses" || { echo "The Emperor could not slam"; exit 1; }
# the hand that lands stays down, glowing: the only place he can be hurt
opened=""
for i in 1 2 3 4 5 6 7 8; do
  sleep 1
  opened=$(rcon "execute if entity @e[type=hellcraft:emperor_weak_point]" || true)
  echo "$opened" | grep -q "Test passed" && break
done
echo "Weak point after the slam: $opened"
echo "$opened" | grep -q "Test passed" || { echo "The Emperor's hand never opened a weak point"; exit 1; }
sleep 4
# icefall, then two blows at once on combined animations (tools/art/attack_anims.py)
for a in bite wingbeat weep both_hands drag breath swat clap icefall clap_wings slam_wings slam_weep bite_slam hammer; do
  out=$(rcon "hellcraft boss lucifer attack $a")
  echo "$out"
  echo "$out" | grep -q "The Emperor uses" || { echo "The Emperor could not use $a"; exit 1; }
  sleep 6
done
# his posture broken: he slumps, and blows on him are punishes
out=$(rcon "hellcraft boss lucifer posture")
echo "$out"
echo "$out" | grep -q "posture breaks" || { echo "The Emperor's posture would not break"; exit 1; }
sleep 6
frozen=$(rcon "execute if entity @e[type=hellcraft:emperor,tag=hellcraft_lucifer,x=0.5,y=$floor,z=0.5,distance=..2]" || true)
echo "Emperor at the centre: $frozen"
echo "$frozen" | grep -q "Test passed" || { echo "The Emperor left the centre of the pit"; exit 1; }
# blow a hole in the pit floor: it must freeze back
rcon "setblock 20 $((floor - 1)) 0 minecraft:air"
sleep 2
healed=$(rcon "execute unless block 20 $((floor - 1)) 0 minecraft:air" || true)
echo "Pit floor healed: $healed"
echo "$healed" | grep -q "Test passed" || { echo "The pit floor did not heal"; exit 1; }
# at two thirds of his health he spits out Judas, Brutus and Cassius and can't be hurt until they fall
rcon "damage @e[type=hellcraft:emperor,tag=hellcraft_lucifer,limit=1] 400 minecraft:generic_kill" || true
sleep 3
status=$(rcon "hellcraft boss lucifer status")
echo "$status"
echo "$status" | grep -q "warded=true" || { echo "The Emperor raised no traitors at two thirds of his health"; exit 1; }
traitors=$(rcon "execute if entity @e[type=minecraft:wither_skeleton,tag=hellcraft_lucifer,name=Judas]" || true)
echo "Judas out of his mouth: $traitors"
echo "$traitors" | grep -q "Test passed" || { echo "Judas did not come out"; exit 1; }
rcon "kill @e[type=minecraft:wither_skeleton,tag=hellcraft_lucifer]" > /dev/null
sleep 3
status=$(rcon "hellcraft boss lucifer status")
echo "$status"
echo "$status" | grep -q "warded=false" || { echo "The Emperor stayed sealed after his traitors died"; exit 1; }
rcon "hellcraft boss lucifer skip"   # -> defeat: he freezes, the climb out
sleep 20
leftover=$(rcon "execute if entity @e[tag=hellcraft_lucifer]" || true)
echo "leftover Lucifer entities: $leftover"
echo "$leftover" | grep -q "Test failed" || { echo "Lucifer entities left behind after the fight"; exit 1; }
# the way out: the burrow in the ice at the Emperor's back (LuciferFight.burrowAt: 16 blocks west of the centre),
# and the Gate of Return on Purgatory's summit
rcon "forceload add -16 0" > /dev/null
burrow=$(rcon "execute if block -16 $floor 0 minecraft:end_gateway" || true)
echo "Burrow in the pit: $burrow"
echo "$burrow" | grep -q "Test passed" || { echo "No burrow opened behind Lucifer"; exit 1; }
rcon "execute in hellcraft:purgatory run forceload add 0 0" > /dev/null
sleep 2
summit=$(rcon "execute in hellcraft:purgatory if block 0 131 0 minecraft:end_gateway" || true)
echo "Gate of Return on the summit: $summit"
echo "$summit" | grep -q "Test passed" || { echo "The Mountain of Purgatory has no Gate of Return"; exit 1; }
# the Great Stair: its first step on the shore, at the foot of the southern face
rcon "execute in hellcraft:purgatory run forceload add 0 96 0 98" > /dev/null
sleep 2
stair=$(rcon "execute in hellcraft:purgatory if block 0 67 97 minecraft:stone_brick_stairs" || true)
echo "Great Stair's first step: $stair"
echo "$stair" | grep -q "Test passed" || { echo "Purgatory has no Great Stair"; exit 1; }
# a world that lost its stairs and garden gets them back: take away the first flight and the Gate of Return, then repair
rcon "execute in hellcraft:purgatory run forceload add -2 90 2 98" > /dev/null
rcon "execute in hellcraft:purgatory run fill -2 67 90 2 74 97 minecraft:air" > /dev/null
rcon "execute in hellcraft:purgatory run fill -1 130 -1 1 131 1 minecraft:air" > /dev/null
repaired=$(rcon "hellcraft build purgatory" || true)
echo "Purgatory repair: $repaired"
echo "$repaired" | grep -q "flight 1" || { echo "/hellcraft build purgatory did not put back the Great Stair"; exit 1; }
echo "$repaired" | grep -q "the garden" || { echo "/hellcraft build purgatory did not put back the garden"; exit 1; }
stair=$(rcon "execute in hellcraft:purgatory if block 0 67 97 minecraft:stone_brick_stairs" || true)
echo "$stair" | grep -q "Test passed" || { echo "The Great Stair's first step was not put back"; exit 1; }
summit=$(rcon "execute in hellcraft:purgatory if block 0 131 0 minecraft:end_gateway" || true)
echo "$summit" | grep -q "Test passed" || { echo "The Gate of Return was not put back"; exit 1; }
again=$(rcon "hellcraft build purgatory" || true)
echo "$again" | grep -q "all stand" || { echo "Purgatory repair found something missing right after repairing: $again"; exit 1; }
purgatory=$(rcon "hellcraft goto purgatory" || true)
echo "$purgatory"
echo "$purgatory" | grep -qi "unknown or incomplete command" && { echo "/hellcraft goto purgatory is not registered"; exit 1; }
rcon "hellcraft revive"
rcon "stop" || true
sleep 15

docker logs "$NAME" > "$LOG" 2>&1 || true
echo "---- hellcraft log lines ----"
grep -i 'hellcraft\|inferno\|Gate of Hell\|Lucifer\|Reliquary\|Arena' "$LOG" || true

fail=0
grep -q "Lust's wind: 72 streams (this world's own" "$LOG" || { echo "This world didn't get its own wind streams in Lust"; fail=1; }
grep -q 'The Gate of Hell stands' "$LOG" || { echo "Landmarks were not built (is the overworld an Inferno world?)"; fail=1; }
grep -q "Could not place the inscription" "$LOG" && { echo "Dante's inscription could not be set over a gate of Hell"; fail=1; }
grep -q "Spawn eggs: 11 creatures" "$LOG" || { echo "Hellcraft's spawn eggs were not registered"; fail=1; }
grep -qE 'Gate wall: [1-9][0-9]* blocks' "$LOG" || { echo "The Gate of Hell wall was not generated"; fail=1; }
for phase in INTRO DUEL ENRAGE_TRANSITION ENRAGED TRUE_FORM_TRANSITION TRUE_FORM DEFEAT DONE; do
  grep -qE "Lucifer phase: ${phase}(\s|\r|$)" "$LOG" || { echo "Lucifer never reached phase $phase"; fail=1; }
done
grep -q 'Lucifer rewards:' "$LOG" || { echo "No reward hand-out"; fail=1; }
if [ "$MC_VERSION" = "1.21.1" ] && [ -f "$CONFIG_DIR/hellcraft/music/duel.ogg" ]; then
  grep -q 'Music pack ready: 1 track' "$LOG" || { echo "Music pack was not built"; fail=1; }
fi
grep -q 'Arena unsealed' "$LOG" || { echo "Arena never unsealed"; fail=1; }
if [ "$MC_VERSION" != "1.21.1" ]; then
  grep -q 'Boss music: ' "$LOG" || { echo "Boss music was not set up"; fail=1; }
  grep -q "The Emperor's Spine runs from" "$LOG" || { echo "The Emperor's Spine was not laid"; fail=1; }
  grep -q "The Hall of the Damned at" "$LOG" || { echo "The Hall of the Damned was never raised"; fail=1; }
  grep -q "The Pilgrims' Stone at" "$LOG" || { echo "The Pilgrims' Stone was never raised"; fail=1; }
  grep -q "Villager clock running" "$LOG" || { echo "The villagers' own clock is missing, so they would never idle or breed"; fail=1; }
  adv=$(grep -oE 'Hellcraft advancements: [0-9]+' "$LOG" | tail -1 | grep -oE '[0-9]+$' || echo 0)
  [ "${adv:-0}" -ge 45 ] || { echo "Only ${adv:-0} Dante's Journey advancements loaded"; fail=1; }
  grep -qE "Hellcraft recipes: 15; take Blood Hearts: 3; take Blood Fragments: 14(\s|\r|$)" "$LOG" || { grep "Hellcraft recipes" "$LOG"; echo "Real blood items don't fit the recipes"; fail=1; }
  grep -q "Hellcraft config updated from version 0 to 9" "$LOG" || { echo "Config migration was not logged"; fail=1; }
  [ "$(grep -c "Virgil's Rest (limbo_" "$LOG")" -ge 3 ] || { echo "The Virgil's Rests were not logged"; fail=1; }
  grep -q "The Great Forge of Dis at" "$LOG" || { echo "The Great Forge of Dis was not built"; fail=1; }
  grep -qE "Vulcan's forge [0-9]+ at .*\(generated\)" "$LOG" || { grep "Vulcan's forge" "$LOG"; echo "Vulcan's forge out in the Nether was not generated with its ground"; fail=1; }
  grep -q "Guardian slain: vulcan" "$LOG" || { echo "Vulcan was never slain"; fail=1; }
  grep -q "Guardian slain: seraph" "$LOG" || { echo "The Seraph was never beaten"; fail=1; }
  grep -q "The Ascent opens on the summit" "$LOG" || { echo "The Ascent was not built"; fail=1; }
  grep -q "The Mountain of Purgatory rises" "$LOG" || { echo "Purgatory was not raised"; fail=1; }
  grep -q "The burrow opens" "$LOG" || { echo "The burrow never opened"; fail=1; }
  # the true form is killed with real damage: its death must reach the fight (the event, or the fight's own watch)
  grep -E "Lucifer's true form is (slain|dead)" "$LOG" || { echo "Lucifer's death never reached the fight"; fail=1; }
  grep -q "Antaeus stands in the ice at" "$LOG" || { echo "Antaeus was not placed"; fail=1; }
  grep -q "Lucifer's wings beat" "$LOG" || { echo "Lucifer's wingbeat never came"; fail=1; }
  for g in minos cerberus plutus phlegyas furies farinata minotaur geryon; do
    # all four of its lairs, each with its ring of braziers
    for k in 1 2 3 4; do
      grep -q "Lair $k of $g at" "$LOG" || { echo "$g's lair $k was not built"; fail=1; }
    done
    grep -q "Guardian slain: $g" "$LOG" || { echo "Guardian $g was never slain"; fail=1; }
  done
fi
# (vanilla's own dungeons sometimes overlap, and the second one's spawner lands on the first one's chest: vanilla logs
# "Failed to fetch mob spawner entity", nothing of Hellcraft's; the server's seed is random, so it comes and goes)
if grep -nE 'ERROR\]|Exception|Caused by|Feature order cycle' "$LOG" | grep -vE 'rcon|RCON|Failed to fetch mob spawner entity' ; then
  echo "Errors found in server log"; fail=1
fi
exit $fail
