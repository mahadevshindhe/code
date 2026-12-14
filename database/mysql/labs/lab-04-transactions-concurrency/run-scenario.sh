#!/usr/bin/env bash
# Runs a two-session scenario: setup, then sessions A and B in parallel (timed with SLEEP).
#   ./run-scenario.sh 01-dirty-read        (or: ./run-scenario.sh all)
# Needs the lab container from labs/docker-compose.yml (name: mysql-lab).
set -euo pipefail
dir="$(cd "$(dirname "$0")/scenarios" && pwd)"

session() {  # $1 = scenario, $2 = A|B
  docker exec -i mysql-lab mysql -uroot -proot -t --unbuffered shop < "$dir/$1.$2.sql" 2>&1 \
    | grep --line-buffered -v "Using a password" | sed -u "s/^/[$2] /"
}

run() {
  echo "=================== $1 ==================="
  docker exec -i mysql-lab mysql -uroot -proot shop < "$dir/setup.sql" 2>&1 | grep -v "Using a password" || true
  session "$1" A & session "$1" B & wait
}

if [ "${1:-}" = all ]; then
  for f in "$dir"/*.A.sql; do n=$(basename "$f" .A.sql); run "$n"; done
else
  run "${1:?usage: $0 <scenario-name>|all}"
fi
