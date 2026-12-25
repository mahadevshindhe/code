# Assertion helpers for the smoke tests of all labs. Usage: source ../../_lib/check.sh
GATEWAY=${GATEWAY:-http://localhost:8080}
FAILED=0

# status <curl arguments>: prints only the HTTP status
status() { curl -s -o /dev/null -m 15 -w '%{http_code}' "$@"; }

# header <name> <curl arguments>: prints the value of a response header
header() {
  local name=$1
  shift
  curl -s -o /dev/null -m 15 -D - "$@" | tr -d '\r' | awk -F': ' -v n="$name" 'tolower($1) == tolower(n) { print $2; exit }'
}

# expect <description> <expected extended regular expression> <actual value>
expect() {
  if [[ $3 =~ ^($2)$ ]]; then
    echo "ok    $1"
  else
    echo "FAIL  $1: expected $2, got '$3'"
    FAILED=1
  fi
}

# token <user>: access token of a lab user through the direct grant of meridian-cli
token() {
  curl -s -m 15 http://localhost:8180/realms/gateway-lab/protocol/openid-connect/token \
    -d grant_type=password -d client_id=meridian-cli -d "username=$1" -d "password=$1-lab-only" | jq -r .access_token
}

finish() {
  if [[ $FAILED == 0 ]]; then echo "All checks passed."; else echo "Some checks failed."; fi
  exit "$FAILED"
}
