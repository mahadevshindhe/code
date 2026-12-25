#!/usr/bin/env bash
# End-to-end test cases against the running Compose stack. Needs jq.
cd "$(dirname "$0")" && source ../../_lib/check.sh
api=$GATEWAY/api
compose="docker compose -f ../docker-compose.yml --profile app"
alice="Authorization: Bearer $(token alice)"
bob="Authorization: Bearer $(token bob)"
carol="Authorization: Bearer $(token carol)"
run=$(date +%s)-$RANDOM

# pay <key> <order> <amount> [curl arguments]; the pause keeps the test within the payment quota
pay() {
  sleep 0.6
  curl -s -m 15 "$api/v2/payments" -H "$alice" -H "Idempotency-Key: $1" -H 'Content-Type: application/json' "${@:4}" \
    -d "{\"orderId\":\"$2\",\"amount\":{\"value\":\"$3\",\"currency\":\"GBP\"}}"
}
code=(-o /dev/null -w '%{http_code}')

expect "profile" 200 "$(status -H "$alice" "$api/v2/customers/me")"
order=$(curl -s "$api/v2/orders" -H "$alice" -H 'Content-Type: application/json' -d '{"total":{"value":"42.50","currency":"GBP"}}' | jq -r .id)
expect "P1 create an order" '[0-9]+' "$order"
first=$(pay "journey-$run" "$order" 42.50)
expect "P1 pay it" CAPTURED "$(jq -r .status <<< "$first")"
payment=$(jq -r .id <<< "$first")
expect "P2 repeating returns the same payment" "$payment" "$(pay "journey-$run" "$order" 42.50 | jq -r .id)"
expect "P2 one charge at the provider" 1 "$($compose exec -T payment-provider curl -s http://localhost:8080/__admin/requests/count \
  -d "{\"method\":\"POST\",\"urlPath\":\"/charges\",\"bodyPatterns\":[{\"contains\":\"$payment\"}]}" | jq -r .count)"
expect "N3 same key, different amount" 422 "$(pay "journey-$run" "$order" 99.00 "${code[@]}")"
expect "the amount must match the order" 422 "$(pay "cheap-$run" "$order" 0.01 "${code[@]}")"
expect "declined payment" DECLINED "$(pay "declined-$run" 1010 13.00 | jq -r .status)"
expect "P3 v1 order" 200 "$(status -H "$alice" "$api/v1/orders/1001")"
expect "P3 deprecation header" '@[0-9]+' "$(header Deprecation -H "$alice" "$api/v1/orders/1001")"
expect "N1 another customer's payment" 404 "$(status -H "$bob" "$api/v2/payments/$payment")"
expect "N2 customer reads settlements" 403 "$(status -H "$alice" "$api/v2/settlements")"
expect "merchant reads settlements" 200 "$(status -H "$carol" "$api/v2/settlements")"
expect "no token" 401 "$(status "$api/v2/orders/1001")"
expect "N4 quota" '[1-9]' "$(curl -s -o /dev/null -w '%{http_code}\n' -H "$carol" "$api/v2/settlements?n=[1-9]" | grep -c 429)"

pending=$(pay "unknown-$run" 1011 20.00)
expect "F1 unknown result" PENDING "$(jq -r .status <<< "$pending")"
echo "      waiting up to 60 s for the reconciliation"
for _ in {1..12}; do
  sleep 5
  result=$(curl -s -H "$alice" "$api/v2/payments/$(jq -r .id <<< "$pending")" | jq -r .status)
  [[ $result != PENDING ]] && break
done
expect "F1 reconciled" CAPTURED "$result"

if [[ $1 == --with-failures ]]; then
  $compose stop customer-service
  expect "F4 customers are unavailable" 503 "$(status -H "$alice" "$api/v2/customers/me")"
  expect "F4 payments continue" CAPTURED "$(pay "isolated-$run" 1001 42.50 | jq -r .status)"
  $compose start customer-service
  $compose stop redis
  expect "F2 the platform continues without Redis" 200 "$(status -H "$alice" "$api/v2/orders/1001")"
  $compose start redis
  $compose stop keycloak
  expect "F3 existing tokens work without Keycloak" 200 "$(status -H "$alice" "$api/v2/orders/1001")"
  $compose start keycloak
fi
finish
