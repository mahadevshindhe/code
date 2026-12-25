#!/usr/bin/env bash
# Exercise 5: sends the given percentage of /promo/v1/offers to v2, without a restart. Needs jq.
#   ./apisix/split.sh 50
set -euo pipefail
cd "$(dirname "$0")"
set -a && source ../.env && set +a

percent=${1:?usage: split.sh <0-100>}
if [[ ! $percent =~ ^(100|[1-9]?[0-9])$ ]]; then
  echo "The percentage must be between 0 and 100" >&2
  exit 1
fi
jq --argjson v2 "$percent" \
  '.plugins["traffic-split"].rules[0].weighted_upstreams |= (.[0].weight = $v2 | .[1].weight = 100 - $v2)' \
  resources/routes/offers.json |
  curl -sS --fail-with-body -o /dev/null -X PUT http://localhost:9180/apisix/admin/routes/offers \
    -H "X-API-KEY: $APISIX_ADMIN_KEY" -H 'Content-Type: application/json' -d @-
echo "v2 receives $percent% of the traffic."
