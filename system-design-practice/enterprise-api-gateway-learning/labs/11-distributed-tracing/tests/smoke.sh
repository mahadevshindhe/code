#!/usr/bin/env bash
# Test cases of the lab against the running Compose stack. Needs jq.
cd "$(dirname "$0")" && source ../../_lib/check.sh
compose="docker compose -f ../docker-compose.yml"
external=4bf92f3577b34da6a3ce929d0e0e4736

# order <correlation ID> [curl arguments]: creates an order, prints status and seconds
order() {
  curl -s -o /dev/null -m 15 -w '%{http_code} %{time_total}' "$GATEWAY/api/v1/orders" -H 'Content-Type: application/json' \
    -H "X-Correlation-Id: $1" "${@:2}" -d '{"customerId":"c-1","amount":"42.50","currency":"GBP"}'
}
# trace <correlation ID>: polls Jaeger, because spans arrive asynchronously
trace() {
  for _ in {1..20}; do
    result=$(curl -sG http://localhost:16686/api/traces --data-urlencode service=gateway-service \
      --data-urlencode "tags={\"correlation.id\":\"$1\"}")
    if [[ $(jq '[.data[]?.processes[]?.serviceName] | unique | length' <<< "$result") -ge 3 ]]; then break; fi
    sleep 1
  done
  echo "$result"
}
payment_fault() {
  $compose exec -T payment-service wget -q -O - --header 'Content-Type: application/json' \
    --post-data "{\"errorRate\":$1,\"delayMs\":$2}" http://localhost:8083/lab/faults > /dev/null
}

id=smoke-$RANDOM$RANDOM$RANDOM
expect "order" '201 .*' "$(order "$id" -H "traceparent: 00-$external-00f067aa0ba902b7-01" -H 'Authorization: Bearer smoke-secret')"
result=$(trace "$id")
expect "P1, P2 one trace with three services" "1 gateway-service,order-service,payment-service" \
  "$(jq -r '"\(.data | length) \([.data[].processes[].serviceName] | unique | join(","))"' <<< "$result")"
trace_id=$(jq -r '.data[0].traceID' <<< "$result")
expect "the external trace ID is not used" yes "$([[ $trace_id != "$external" ]] && echo yes)"
expect "P3 trace ID in the log of the last service" '[1-9]' "$($compose logs payment-service | grep -c "$trace_id" | head -c1)"
expect "N2 no credentials in spans" 0 "$(grep -c smoke-secret <<< "$result")"
expect "N1 invalid traceparent" '201 .*' "$(order "$id-2" -H 'traceparent: invalid')"

payment_fault 1 0
expect "F1 failed payment" '502 .*' "$(order "$id-3")"
expect "F1 error span" yes "$(trace "$id-3" | jq -r 'if [.data[].spans[].tags[] | select(.key == "error" and .value == true)] | length > 0 then "yes" else "no" end')"
payment_fault 0 2000
expect "F2 slow payment" '201 [2-3]\..*' "$(order "$id-4")"
expect "F2 the payment span contains the delay" yes "$(trace "$id-4" | jq -r '.data[0] as $t
  | [$t.spans[] | select($t.processes[.processID].serviceName == "payment-service") | .duration] | if max >= 2000000 then "yes" else "no" end')"
payment_fault 0 0

if [[ $1 == --with-failures ]]; then
  $compose stop otel-collector
  expect "F3 requests are unaffected without the collector" '201 0\..*' "$(order "$id-5")"
  $compose start otel-collector
fi
finish
