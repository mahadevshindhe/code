#!/bin/sh
# Container command: render the configuration, then start Kong as the image normally does.
set -eu
umask 077
sh /kong/scripts/render.sh > "$KONG_DECLARATIVE_CONFIG"
exec /docker-entrypoint.sh kong docker-start
