# Usage, from the git-learning folder:  source labs/setup.sh 01
# Creates a new sandbox folder and enters it. Earlier sandboxes are never deleted.
# Your real Git configuration is neither read nor changed in this terminal.

mkdir -p "${GIT_LABS_HOME:-$HOME/git-labs}"
LAB="$(mktemp -d "${GIT_LABS_HOME:-$HOME/git-labs}/lab-${1:-00}-XXXXXX")"
cd "$LAB" || return 1
# Git for Windows needs C:/... instead of /c/... in configuration values
LAB="$(pwd -W 2>/dev/null || pwd)"

export GIT_CONFIG_GLOBAL="$LAB/gitconfig" GIT_CONFIG_NOSYSTEM=1
git config --global user.name "Lab User"
git config --global user.email "lab@example.com"
git config --global init.defaultBranch main
git config --global core.autocrlf false

# check "description" command...   prints PASS or FAIL
check() {
  local description="$1"; shift
  if "$@" >/dev/null 2>&1; then echo "PASS  $description"
  else echo "FAIL  $description"; return 1; fi
}

not() { ! "$@"; }

# commit_file path "content" "message"   writes one file and commits it
commit_file() {
  mkdir -p "$(dirname "$1")"
  printf '%s\n' "$2" > "$1"
  git add -- "$1" && git commit -q -m "$3"
}

echo "Sandbox: $LAB"
