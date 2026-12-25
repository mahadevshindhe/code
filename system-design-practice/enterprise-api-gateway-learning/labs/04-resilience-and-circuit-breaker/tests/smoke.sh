#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api/v1
admin=http://localhost:8090/__admin

# recommendations <Started|slow|error>: changes the behaviour of the stub
recommendations() { curl -s -X PUT "$admin/scenarios/recommendations/state" -H 'Content-Type: application/json' -d "{\"state\":\"$1\"}"; }
pay() { status "$api/payments" -H 'Content-Type: application/json' -d "{\"amount\":\"$1\"}"; }

curl -s -X POST "$admin/scenarios/reset"
curl -s -X DELETE "$admin/requests" > /dev/null

expect "P1 recommendations" 200 "$(status "$api/recommendations")"
expect "P1 not degraded" "" "$(header X-Degraded "$api/recommendations")"
expect "P1 payment" 201 "$(pay 42.50)"
expect "P2 one 503, then success" 200 "$(status "$api/orders/flaky")"
expect "N1 400 passes unchanged" 400 "$(status "$api/orders/invalid")"

curl -s -X DELETE "$admin/requests" > /dev/null
expect "N2 payment timeout" 504 "$(pay 20.00)"
expect "N2 exactly one downstream call" 1 "$(curl -s "$admin/requests/count" -H 'Content-Type: application/json' \
  -d '{"method":"POST","urlPath":"/payments"}' | tr -dc 0-9)"

recommendations error
curl -s -o /dev/null "$api/recommendations?n=[1-12]"
expect "F1 degraded instead of failed" true "$(header X-Degraded "$api/recommendations")"
expect "F1 open breaker answers at once" '0\.0[0-9]+' "$(curl -s -o /dev/null -w '%{time_total}' "$api/recommendations")"

recommendations Started
sleep 6
curl -s -o /dev/null "$api/recommendations?n=[1-5]"
expect "F4 recovered" "" "$(header X-Degraded "$api/recommendations")"
expect "fallbacks are not reachable from outside" 404 "$(status "$GATEWAY/fallback/payments")"
finish
