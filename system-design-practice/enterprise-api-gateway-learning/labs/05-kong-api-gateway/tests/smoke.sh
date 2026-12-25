#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack.
cd "$(dirname "$0")" && source ../../_lib/check.sh
set -a && source ../.env && set +a
api=http://localhost:8000/merchant/v1
a="apikey: $MERCHANT_A_KEY"
b="apikey: $MERCHANT_B_KEY"
json='Content-Type: application/json'
compose="docker compose -f ../docker-compose.yml"

$compose exec -T redis redis-cli flushall > /dev/null
expect "P1 valid key" 200 "$(status -H "$a" "$api/orders/1001")"
expect "P2 writer creates an order" 201 "$(status -H "$a" -H "$json" -d '{}' "$api/orders")"
# The stub answers 500 if the key or X-Internal-Debug arrives.
expect "P3 tier is set by Kong, not by the client" premium \
  "$(header X-Received-Tier -H "$b" -H 'X-Merchant-Tier: gold' -H 'X-Internal-Debug: 1' "$api/orders/1001")"
expect "public status" 200 "$(status "$api/status")"
expect "N1 no key" 401 "$(status "$api/orders/1001")"
expect "N1 key in the query string" 401 "$(status "$api/orders/1001?apikey=$MERCHANT_A_KEY")"
expect "N2 reader creates an order" 403 "$(status -H "$b" -H "$json" -d '{}' "$api/orders")"
expect "N4 unknown path" 404 "$(status "http://localhost:8000/unknown")"
expect "N3 the quota of plan basic ends" '[1-9]|1[0-5]' \
  "$(curl -s -o /dev/null -w '%{http_code}\n' -H "$a" "$api/orders/1001?n=[1-15]" | grep -c 429)"
expect "N3 merchant-b is not affected" 200 "$(status -H "$b" "$api/orders/1001")"

expect "F3 invalid configuration" 400 "$(status -F 'config=services: [{name: broken}]' http://localhost:8001/config)"
expect "F3 the old configuration is still active" 200 "$(status -H "$b" "$api/orders/1001")"

if [[ $1 == --with-failures ]]; then
  $compose stop orders-a
  expect "F1 one target stopped" 200 "$(status -H "$b" "$api/orders/1001")"
  $compose stop orders-b
  sleep 6
  expect "F2 all targets stopped" 503 "$(status -H "$b" "$api/orders/1001")"
  $compose start orders-a orders-b
fi
finish
