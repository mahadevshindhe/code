#!/usr/bin/env bash
# Changes the behaviour of a service. The endpoint is not reachable through the gateway.
#   ./tests/fault.sh payment-service 0.2 0      20% errors
#   ./tests/fault.sh order-service 0 400        400 ms delay
#   ./tests/fault.sh payment-service 0 0        normal
set -euo pipefail
cd "$(dirname "$0")/.."
service=${1:?usage: fault.sh <order-service|payment-service> <error rate 0-1> <delay in ms>}
[[ $service == order-service ]] && port=8082 || port=8083
docker compose exec -T "$service" wget -q -O - --header 'Content-Type: application/json' \
  --post-data "{\"errorRate\":${2:?error rate},\"delayMs\":${3:?delay}}" "http://localhost:$port/lab/faults"
echo
