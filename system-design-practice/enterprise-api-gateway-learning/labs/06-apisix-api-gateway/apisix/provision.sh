#!/usr/bin/env bash
# Applies resources/ through the Admin API. Repeatable: every PUT replaces the complete object.
# Objects that were deleted from resources/ are not deleted in APISIX.
set -euo pipefail
cd "$(dirname "$0")"
set -a && source ../.env && set +a
admin=http://localhost:9180/apisix/admin

if [[ ! $PARTNER_KEY =~ ^[A-Za-z0-9_-]+$ ]]; then
  echo "PARTNER_KEY must consist of letters, digits, '-' and '_'" >&2
  exit 1
fi

put() { # put <path> < body
  curl -sS --fail-with-body --retry 15 --retry-connrefused --retry-delay 2 -o /dev/null -w "%{http_code} $1\n" \
    -X PUT "$admin/$1" -H "X-API-KEY: $APISIX_ADMIN_KEY" -H 'Content-Type: application/json' -d @-
}

# Upstreams first, because routes refer to them.
for file in resources/upstreams/*.json; do put "upstreams/$(basename "$file" .json)" < "$file"; done
for file in resources/consumers/*.json; do sed "s/@PARTNER_KEY@/$PARTNER_KEY/" "$file" | put consumers; done
for file in resources/routes/*.json; do put "routes/$(basename "$file" .json)" < "$file"; done
