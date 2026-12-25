#!/usr/bin/env bash
# Runs every ```bash block of the labs, four labs at a time. Fails if any step breaks.
# Usage: labs/verify.sh [lab-number...]     e.g. labs/verify.sh 03 07
set -euo pipefail
cd "$(dirname "$0")/.."

GIT_LABS_HOME="$(mktemp -d)"
export GIT_LABS_HOME
export GIT_EDITOR=false   # a step that would open an editor must fail here
trap 'rm -rf "$GIT_LABS_HOME"' EXIT

run_lab() {
  local n="$1" lab script start=$SECONDS
  lab="$(echo labs/"$n"-*.md)"
  [ -f "$lab" ] || { echo "No such lab: $n"; return 1; }
  script="$GIT_LABS_HOME/$n.sh"
  awk '{ sub(/\r$/, "") } /^```bash$/ { on = 1; next } /^```$/ { on = 0 } on' "$lab" > "$script"
  if bash -e "$script" > "$script.log" 2>&1 < /dev/null; then
    echo "OK      $lab ($(grep -c '^PASS' "$script.log") checks, $((SECONDS - start)) s)"
  else
    printf 'BROKEN  %s\n%s\n' "$lab" "$(tail -n 25 "$script.log")"; return 1
  fi
}
export -f run_lab

[ $# -gt 0 ] || set -- 01 02 03 04 05 06 07 08 09 10 11 12
printf '%s\n' "$@" | xargs -P 4 -I{} bash -c 'run_lab "$1"' _ {}
