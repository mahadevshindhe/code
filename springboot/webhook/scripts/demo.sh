#!/usr/bin/env bash
# Usage: scripts/demo.sh {valid|duplicate|invalid|stale|retry|status|all}
# Needs bash, curl and openssl (Git Bash on Windows has all three).
set -euo pipefail

APP_URL="${APP_URL:-http://localhost:8080}"
SECRET="${WEBHOOK_INBOUND_SECRET:-dev-only-inbound-secret-change-me-0123456789}"
COMPOSE_DIR="$(cd "$(dirname "$0")/.." && pwd)"

# sign <event-id> <timestamp> <body> -> "sha256=<hex>" over "id.timestamp.body"
sign() {
  printf '%s.%s.%s' "$1" "$2" "$3" | openssl dgst -sha256 -hmac "$SECRET" -hex | sed 's/^.*= *//; s/^/sha256=/'
}

# send <event-id> <body> [timestamp] [signature-override]
send() {
  local id="$1" body="$2" ts="${3:-$(date +%s)}"
  local sig="${4:-$(sign "$id" "$ts" "$body")}"
  echo "--> POST $id  ts=$ts"
  curl -sS -w '  <-- HTTP %{http_code}\n' -X POST "$APP_URL/webhooks/events" \
    -H 'Content-Type: application/json' \
    -H "X-Event-Id: $id" -H "X-Timestamp: $ts" -H "X-Signature-256: $sig" \
    --data-binary "$body"
  echo
}

new_id() { echo "evt_$(date +%s)_$RANDOM"; }

psql_q() {
  docker compose --project-directory "$COMPOSE_DIR" exec -T postgres \
    psql -U webhooks -d webhooks -P pager=off -c "$1"
}

valid() {
  echo "## Valid signature -> 202 Accepted"
  send "$(new_id)" '{"type":"order.created","orderId":1001,"amount":49.90}'
}

duplicate() {
  echo "## Same event id twice -> 202 then 200 duplicate (processed once)"
  local id; id="$(new_id)"
  send "$id" '{"type":"order.created","orderId":1002}'
  send "$id" '{"type":"order.created","orderId":1002}'
}

invalid() {
  echo "## Wrong signature -> 401"
  send "$(new_id)" '{"type":"order.created"}' "$(date +%s)" "sha256=deadbeef"
  echo "## Body tampered after signing -> 401"
  local id ts; id="$(new_id)"; ts="$(date +%s)"
  send "$id" '{"type":"order.created","amount":1}' "$ts" "$(sign "$id" "$ts" '{"type":"order.created","amount":9999}')"
}

stale() {
  echo "## Correctly signed but 10 minutes old (replay) -> 401"
  send "$(new_id)" '{"type":"order.created"}' "$(( $(date +%s) - 600 ))"
}

retry() {
  echo "## Outbound scenarios: each inbound event is relayed to the WireMock subscriber"
  curl -sS -X POST http://localhost:8089/__admin/scenarios/reset >/dev/null
  send "$(new_id)" '{"type":"order.flaky"}'     # 503, 503, 200   -> DELIVERED after 3 attempts
  send "$(new_id)" '{"type":"order.reject"}'    # 400             -> FAILED, no retry
  send "$(new_id)" '{"type":"order.throttle"}'  # 429 Retry-After -> retried no sooner than 5s apart
  send "$(new_id)" '{"type":"order.fail"}'      # 503 forever     -> DEAD_LETTER after max-attempts
  echo "Watch it converge (~1 min for order.fail): scripts/demo.sh status"
}

status() {
  psql_q "select event_id, event_type, status, received_at from inbound_event order by received_at desc limit 10;"
  psql_q "select id, event_type, status, attempts, last_status_code, next_attempt_at from outbound_event order by created_at desc limit 10;"
  psql_q "select o.event_type, a.attempt_no, a.status_code, a.duration_ms, a.attempted_at
          from delivery_attempt a join outbound_event o on o.id = a.event_id
          order by a.attempted_at desc limit 20;"
}

case "${1:-all}" in
  valid|duplicate|invalid|stale|retry|status) "$1" ;;
  all) valid; duplicate; invalid; stale; retry ;;
  *) echo "usage: $0 {valid|duplicate|invalid|stale|retry|status|all}" >&2; exit 2 ;;
esac
