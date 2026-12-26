#!/usr/bin/env bash
# Load test for a server of 50 to 100 players: starts itzg/minecraft-server with Hellcraft (an Inferno world, view distance
# 10 like a real server), then walks more and more load-test bots round Hell (/hellcraft debug bots, fake players that load chunks
# and are seen by every Hellcraft system like real ones) and prints /hellcraft perf for each crowd: the whole server's tick
# and each Hellcraft system's share. Prints only; it fails just if the server won't start.
# Usage: scripts/load-test.sh <dir-containing-hellcraft-jar> [crowds, default "10 25 50 100"]
set -uo pipefail
MODS_DIR=$(cd "${1:-build/libs}" && pwd)
rm -f "$MODS_DIR"/*-sources.jar
CROWDS=${2:-10 25 50 100}
NAME=hellcraft-load
MC_IMAGE=${MC_IMAGE:-itzg/minecraft-server:java25}
docker rm -f "$NAME" >/dev/null 2>&1 || true
docker run -d --name "$NAME" \
  -e EULA=TRUE -e TYPE=FABRIC -e VERSION=26.4.1 \
  -e MODRINTH_PROJECTS=fabric-api \
  -e LEVEL_TYPE=hellcraft:inferno \
  -e ONLINE_MODE=FALSE -e MEMORY=${MEMORY:-10G} -e ENABLE_RCON=true -e RCON_PASSWORD=loadtest \
  -e VIEW_DISTANCE=${VIEW_DISTANCE:-10} -e SIMULATION_DISTANCE=${SIMULATION_DISTANCE:-6} -e MAX_PLAYERS=200 \
  -e PAUSE_WHEN_EMPTY_SECONDS=0 \
  -v "$MODS_DIR":/mods:ro \
  "$MC_IMAGE" > /dev/null
rcon() { timeout 120 docker exec "$NAME" rcon-cli "$@" 2>&1; }
for i in $(seq 1 120); do
  docker logs "$NAME" 2>&1 | grep -q 'Done (' && break
  sleep 5
done
docker logs "$NAME" 2>&1 | grep -q 'Done (' || { docker logs "$NAME" 2>&1 | tail -50; echo "The server didn't start"; exit 1; }
echo "Server up"
sleep 20
echo "== no players"
rcon "hellcraft perf reset" > /dev/null; sleep 30; rcon "hellcraft perf"
total=0
for n in $CROWDS; do
  rcon "hellcraft debug bots $((n - total))" > /dev/null
  total=$n
  # a minute for the crowd to spread out and its chunks to generate, then a minute measured
  sleep 60
  rcon "hellcraft perf reset" > /dev/null
  sleep 60
  echo "== $n bots"
  rcon "hellcraft debug bots status"
  rcon "hellcraft perf"
  docker stats --no-stream --format "memory {{.MemUsage}}, cpu {{.CPUPerc}}" "$NAME"
done
rcon "hellcraft debug bots stop" > /dev/null
rcon "stop" > /dev/null || true
sleep 20
docker logs "$NAME" 2>&1 | grep -E "Can't keep up|OutOfMemory|ERROR\]" | head -20 || true
docker rm -f "$NAME" > /dev/null 2>&1 || true
