#!/bin/sh
# Runs inside the Kong container. Prints kong.yml with the API keys from the environment.
set -eu
expressions=""
for name in MERCHANT_A_KEY MERCHANT_B_KEY; do
  eval "value=\${$name:-}"
  # Only characters that are harmless in YAML and in sed.
  case $value in
    '' | *[!A-Za-z0-9_-]*)
      echo "$name must consist of letters, digits, '-' and '_'" >&2
      exit 1
      ;;
  esac
  expressions="$expressions;s/@$name@/$value/"
done
sed "${expressions#;}" "${1:-/kong/declarative/kong.yml}"
