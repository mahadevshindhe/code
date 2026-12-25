# Lab 10 – Hooks and CI

**Goal:** give developers fast local feedback, enforce rules where they cannot be bypassed, and build only what changed.
**Time:** 45 min · **Reading:** [Automation: hooks and CI/CD](../docs/10-hooks-and-cicd.md)

## Setup

```bash
source labs/setup.sh 10
git init -q --bare server.git
git clone -q server.git platform && cd platform
printf '%s\n' '* text=auto eol=lf' > .gitattributes
git add . && git commit -q -m "chore: initial commit"
```

## Step 1 – Versioned client hooks

`.git/hooks` is not versioned. Put the hooks in a normal folder and point Git to it:

```bash
mkdir .githooks
cat > .githooks/commit-msg <<'SH'
#!/bin/sh
head -n 1 "$1" | grep -qE '^(feat|fix|docs|refactor|test|build|ci|chore|revert)(\([a-z0-9-]+\))?!?: .{3,}' && exit 0
echo "Commit message must follow Conventional Commits, e.g. 'fix(payment): round to cents'" >&2
exit 1
SH
cat > .githooks/pre-commit <<'SH'
#!/bin/sh
git diff --cached --check || exit 1          # whitespace errors and leftover conflict markers
if git diff --cached -U0 | grep -qE '^\+.*(BEGIN [A-Z ]*PRIVATE KEY|AKIA[0-9A-Z]{16})'; then
  echo "This looks like a secret. Commit stopped." >&2
  exit 1
fi
SH
chmod +x .githooks/*
git add .githooks
git update-index --chmod=+x .githooks/commit-msg .githooks/pre-commit   # needed on Windows
git config core.hooksPath .githooks
git commit -q -m "chore: add hooks"
```

`core.hooksPath` must be set once per clone. Git never activates hooks from a cloned repository by itself, because that would execute foreign code. In Maven projects, a build plugin or a setup script usually sets it.

```bash
echo "class A {}" > A.java && git add A.java
git commit -m "stuff" || echo "Rejected by commit-msg"
git commit -q -m "feat: add A"

echo "aws=AKIAABCDEFGHIJKLMNOP" > app.properties && git add app.properties
git commit -m "feat: add config" || echo "Rejected by pre-commit"
check "secret was not committed" not git cat-file -e HEAD:app.properties
git rm -q --cached app.properties && rm app.properties
git push -q -u origin main
```

Keep local hooks under a few seconds. Slow hooks get switched off.

## Step 2 – Enforce on the server

Everybody can skip client hooks:

```bash
git switch -q -c feature/bypass
echo "class B {}" > B.java && git add B.java
git commit -q --no-verify -m "quick hack"
check "client hook bypassed" test "$(git log -1 --format=%s)" = "quick hack"
```

A server hook cannot be skipped. `pre-receive` gets one line per updated reference:

```bash
cat > ../server.git/hooks/pre-receive <<'SH'
#!/bin/sh
zero=0000000000000000000000000000000000000000
while read -r old new ref; do
  if [ "$ref" = refs/heads/main ]; then
    echo "Direct push to main is not allowed. Use a pull request." >&2; exit 1
  fi
  [ "$new" = "$zero" ] && continue             # branch deletion
  bad=$(git log --format=%s "$new" --not --all | grep -vE '^(feat|fix|docs|refactor|test|build|ci|chore|revert)(\([a-z0-9-]+\))?!?: ')
  [ -z "$bad" ] || { echo "Invalid commit message: $bad" >&2; exit 1; }
done
SH
chmod +x ../server.git/hooks/pre-receive

git push origin feature/bypass || echo "Rejected by the server"
check "not on the server" not git -C ../server.git rev-parse --verify -q feature/bypass
git commit -q --amend -m "feat: add B"
git push -q origin feature/bypass
check "accepted after correction" git -C ../server.git rev-parse --verify -q feature/bypass
git push origin feature/bypass:main || echo "Direct push to main rejected"
```

On GitHub or GitLab SaaS you cannot install server hooks. Rulesets, protected branches and required status checks take their place.

```mermaid
flowchart LR
  D["Developer"] -->|"commit"| H["Client hooks<br/>fast, can be skipped"]
  H -->|"push"| S["Server rules<br/>mandatory"]
  S --> CI["CI: build and test<br/>the merge result"]
  CI -->|"required check"| M["main"]
```

## Step 3 – Build only affected modules

```bash
git switch -q -c feature/modules
mkdir -p orders payments shared
echo 1 > orders/a.txt; echo 1 > payments/a.txt; echo 1 > shared/a.txt
git add . && git commit -q -m "feat: add modules"
base=$(git rev-parse HEAD)
echo 2 > payments/a.txt && git commit -q -am "fix: correct payments"

changed=$(git diff --name-only "$base"...HEAD | cut -d/ -f1 | sort -u)
echo "Affected: $changed"
check "only payments is affected" test "$changed" = payments
```

With Maven, continue with `mvn -pl payments -am -amd verify`: `-am` also builds what the module needs, and `-amd` what depends on it. A change to the parent POM or to `shared` must build everything. A path filter alone gets this wrong.

## Step 4 – The shallow clone trap

CI systems often clone with `--depth 1`:

```bash
git push -q origin feature/modules
git tag -a v1.0.0 -m "Release" "$base" && git push -q origin v1.0.0
cd ..
git clone -q --no-local --depth 1 -b feature/modules server.git ci && cd ci
check "describe fails" not git describe --tags
check "the base commit is missing" not git cat-file -e "$base"
git fetch -q --unshallow --tags
git describe --tags
check "works with full history" git describe --tags
```

In GitHub Actions, set `fetch-depth: 0` for jobs that need versions, changelogs, affected modules or SonarQube analysis.

## Challenges

1. Write a `pre-push` hook that runs `mvn -q test` only if Java files changed.
2. Extend `pre-receive` so that files over 5 MB are refused.
3. Read the GitHub Actions workflow in [the documentation](../docs/10-hooks-and-cicd.md#example-workflow). Which part protects `main` from the problem in Lab 03, step 3?

<details><summary>Answers</summary>

1. Use `git diff --name-only @{push}.. -- '*.java' | grep -q .` as the condition. A new branch has no `@{push}`, so fall back to `origin/main`.
2. `git rev-list --objects "$new" --not --all | git cat-file --batch-check='%(objecttype) %(objectsize) %(rest)'`, then filter with `awk`.
3. The `merge_group` trigger, together with a required check: the merge queue tests the combination that will really land on `main`.

</details>

---

[Index](../README.md) · [Previous lab](09-large-repositories.md) · [Next lab](11-security.md)
