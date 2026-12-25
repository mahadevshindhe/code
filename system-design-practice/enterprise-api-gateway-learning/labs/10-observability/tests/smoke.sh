#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack. Needs jq.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api/v1
compose="docker compose -f ../docker-compose.yml"
id=smoke-$(date +%s)-$RANDOM
query() { curl -sG http://localhost:9090/api/v1/query --data-urlencode "query=$1" | jq -r '.data.result[0].value[1] // "none"'; }
logs() { $compose logs --no-log-prefix --since 5m "$1" | grep -c "$2"; }

expect "order" 200 "$(status -H "X-Correlation-Id: $id" -H 'Authorization: Bearer smoke-secret' "$api/orders/1001")"
expect "N1 no metrics on the public port" 404 "$(status "$GATEWAY/actuator/prometheus")"
sleep 1
expect "P3 correlation ID in the gateway log" '[1-9]' "$(logs gateway-service "$id")"
expect "N2 no token in the log" 0 "$(logs gateway-service smoke-secret)"
sleep 16 # one scrape
expect "P1 all targets are up" 3 "$(query 'sum(up)')"
before=$(query 'sum(spring_cloud_gateway_requests_seconds_count{routeId="orders"})')
series=$(query 'count(spring_cloud_gateway_requests_seconds_count{routeId="orders"})')
curl -s -o /dev/null "$api/orders/1001?n=[1-100]"
sleep 16
expect "P2 100 requests are counted" $((before + 100)) "$(query 'sum(spring_cloud_gateway_requests_seconds_count{routeId="orders"})')"
curl -s -o /dev/null "$api/orders/[2000-2999]"
sleep 16
expect "N3 1,000 different paths add at most one series (status 404)" "$series|$((series + 1))" \
  "$(query 'count(spring_cloud_gateway_requests_seconds_count{routeId="orders"})')"
finish
