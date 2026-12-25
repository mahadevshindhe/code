#!/usr/bin/env bash
# Changes the behaviour of the canary: none | errors (10%) | slow (+300 ms)
set -euo pipefail
cd "$(dirname "$0")/.."
case ${1:-} in
  none) state=Started ;;
  errors) state=errors-1 ;;
  slow) state=slow ;;
  *) echo "usage: canary-fault.sh none|errors|slow" >&2 && exit 2 ;;
esac
docker compose exec -T pricing-canary curl -sf -X PUT -H 'Content-Type: application/json' \
  -d "{\"state\":\"$state\"}" http://localhost:8080/__admin/scenarios/canary/state
echo "Canary fault: $1"
