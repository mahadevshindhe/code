#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack.
cd "$(dirname "$0")" && source ../../_lib/check.sh
quotes=$GATEWAY/api/v1/quotes
compose="docker compose -f ../docker-compose.yml --profile app"
instances() { curl -s -o /dev/null -D - "$quotes?n=[1-30]" | tr -d '\r' | awk '/^X-Gateway-Instance/ { print $2 }' | sort -u | wc -l | tr -d ' '; }

expect "P1 all instances receive traffic" 3 "$(instances)"
# One quota: 100 + 50 per second. Three separate quotas would accept at least 300 of 400.
expect "P3 one combined quota" '1[0-9][0-9]|2[0-4][0-9]' \
  "$(curl -s -Z --parallel-max 50 -o /dev/null -w '%{http_code}\n' -H 'X-Client-Id: quota-test' "$quotes?n=[1-400]" | grep -c 200)"
expect "POST" 202 "$(status -X POST "$GATEWAY/api/v1/exports")"
expect "actuator is not reachable" 404 "$(status "$GATEWAY/actuator/health")"
expect "N1 no gateway publishes a port" "" "$($compose ps --format '{{.Publishers}}' gateway-service | grep -o '127.0.0.1' | head -1)"

if [[ $1 == --with-failures ]]; then
  $compose stop redis
  sleep 20 # longer than the time in which a container becomes unhealthy
  expect "F3 all gateways stay healthy without Redis" 3 "$($compose ps gateway-service | grep -c '(healthy)')"
  expect "F3 requests are served" 200 "$(status "$quotes")"
  $compose start redis
  $compose stop gateway-service
  expect "no gateway: static problem body" application/problem+json "$(header Content-Type "$quotes")"
  $compose start gateway-service
fi
finish
