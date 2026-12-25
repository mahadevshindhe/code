#!/usr/bin/env bash
# Replaces all gateways one by one: start a new one, check it, then drain an old one.
# The first new instance that fails a check stops the rollout; the old instances keep running.
#   ./tests/rolling-update.sh [--build]
set -euo pipefail
cd "$(dirname "$0")/.."
compose="docker compose --profile app"
[[ ${1:-} == --build ]] && $compose build gateway-service

mapfile -t old < <($compose ps -q gateway-service | tr -d '\r')
count=${#old[@]}
if ((count == 0)); then
  echo "No gateway is running." >&2
  exit 1
fi

check() { # check <container>: ready, and able to serve a real request
  local state
  for _ in {1..60}; do
    state=$(docker inspect -f '{{.State.Status}}/{{.State.Health.Status}}' "$1" | tr -d '\r')
    case $state in
      running/healthy)
        docker exec "$1" wget -q -T 5 -O - http://localhost:8080/api/v1/quotes > /dev/null
        return
        ;;
      running/starting) sleep 2 ;;
      *) break ;;
    esac
  done
  echo "Not healthy: $state" >&2
  return 1
}

for container in "${old[@]}"; do
  before=$($compose ps -aq gateway-service | tr -d '\r')
  $compose up -d --no-deps --no-recreate --scale gateway-service=$((count + 1)) gateway-service
  new=$($compose ps -aq gateway-service | tr -d '\r' | grep -vxF "$before")
  if ! check "$new"; then
    docker logs --tail 20 "$new" >&2
    docker rm -f "$new" > /dev/null
    echo "ROLLOUT STOPPED. The remaining instances are unchanged." >&2
    exit 1
  fi
  # SIGTERM: the instance accepts no new connections and finishes running requests.
  docker stop -t 30 "$container" > /dev/null
  docker rm "$container" > /dev/null
  echo "Replaced ${container:0:12} by ${new:0:12}"
done
echo "Rollout complete."
