#!/bin/sh
# Runs a .redis example file through ONE redis-cli session (so MULTI/WATCH/CLIENT state carries over).
# redis-cli has no comment syntax or command echo, so each line becomes:
#   "# comment"  -> ECHO of the comment (section header in the output)
#   "COMMAND .." -> ECHO "> COMMAND .." then the command itself, so every reply sits under its command
# A MULTI ... EXEC/DISCARD block is echoed whole first, because an ECHO inside it would be queued.
# Usage (inside the container): sh /examples/run.sh /examples/01-strings-keys.redis
[ -f "$1" ] || { echo "usage: sh /examples/run.sh /examples/<file>.redis" >&2; exit 1; }
awk -v q="'" '
  function echo(s) { gsub(q, "\\" q, s); print "ECHO " q s q }
  /^[ \t]*$/ { next }
  /^[ \t]*#/ { if (n == 0) echo($0); next }
  toupper($1) == "MULTI" { n = 1; buf[1] = $0; next }
  n > 0 {
    buf[++n] = $0
    if (toupper($1) == "EXEC" || toupper($1) == "DISCARD") {
      for (i = 1; i <= n; i++) echo("> " buf[i])
      for (i = 1; i <= n; i++) print buf[i]
      n = 0
    }
    next
  }
  { echo("> " $0); print $0 }
' "$1" | redis-cli ${REDIS_CLI_ARGS:-}
