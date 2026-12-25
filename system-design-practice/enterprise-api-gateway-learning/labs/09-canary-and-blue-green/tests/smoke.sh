#!/usr/bin/env bash
# Test cases of the lab that need no long observation. Ends with 0% canary traffic.
cd "$(dirname "$0")" && source ../../_lib/check.sh
prices=$GATEWAY/api/v1/prices/sku-1
compose="docker compose -f ../docker-compose.yml"
set_weight() { $compose run --rm -T rollout set "$1" > /dev/null && sleep 1; }

./canary-fault.sh none > /dev/null
set_weight 5
expect "P1 canary share of 1,000 requests is 3% to 7%" yes "$(
  canary=$(curl -s -o /dev/null -D - "$prices?n=[1-1000]" | grep -c 'pricing-canary')
  ((canary >= 30 && canary <= 70)) && echo yes || echo "$canary of 1000")"
expect "forced canary" pricing-canary "$(header X-Served-By -H 'X-Canary: always' "$prices")"
expect "forced stable" pricing-stable "$(header X-Served-By -H 'X-Canary: never' "$prices")"
expect "N1 weight change without credentials" 401 "$($compose exec -T gateway-service sh -c \
  'wget -S -O /dev/null --header "Content-Type: application/json" --post-data "{\"weight\":50}" http://localhost:9000/actuator/canary 2>&1' |
  awk '/HTTP\// { print $2; exit }')"
expect "the endpoint is not on the public port" 404 "$(status "$GATEWAY/actuator/canary")"
set_weight 100
expect "exercise 6: switch to green" pricing-canary "$(header X-Served-By "$prices")"
set_weight 0
expect "exercise 6: switch back to blue" pricing-stable "$(header X-Served-By "$prices")"
finish
