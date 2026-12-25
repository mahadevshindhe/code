# Lab 06 – Undo and Recovery

**Goal:** choose the right undo for the situation and recover work that seems lost.
**Time:** 45 min · **Reading:** [Undo and recovery](../docs/05-undo-and-recovery.md)

## Setup

```bash
source labs/setup.sh 06
git init ledger && cd ledger
commit_file Ledger.java "class Ledger { }" "Add ledger"
commit_file Entry.java "class Entry { }" "Add entry"
commit_file Bad.java "class Bad { }" "Add bad idea"
```

## Step 1 – The three reset modes

```bash
git reset -q --soft HEAD~1
git status --short                       # A  : still staged
check "soft keeps the change staged" test "$(git diff --staged --name-only)" = "Bad.java"
git commit -q -m "Add bad idea"

git reset -q --mixed HEAD~1
git status --short                       # ?? : only in the working tree
check "mixed unstages" test -z "$(git diff --staged --name-only)"
git add . && git commit -q -m "Add bad idea"

git reset -q --hard HEAD~1
check "hard removes the file" test ! -f Bad.java
```

| Mode | Branch | Index | Working tree |
|---|---|---|---|
| `--soft` | moves | – | – |
| `--mixed` (default) | moves | reset | – |
| `--hard` | moves | reset | **reset** |

## Step 2 – Recover from `reset --hard`

```bash
git reflog
git reset -q --hard 'HEAD@{1}'
check "commit is back" test -f Bad.java
```

The reflog records each move of `HEAD` locally, by default for 90 days (30 days for unreachable commits). It restores **commits**. Changes that were never staged or committed are gone.

## Step 3 – Undo on a shared branch

```bash
git revert --no-edit HEAD
git log --oneline
check "content undone" test ! -f Bad.java
check "history kept" test "$(git rev-list --count HEAD)" -eq 4
```

## Step 4 – Recover a deleted branch

```bash
git switch -q -c feature/interest
commit_file Interest.java "class Interest { }" "Add interest"
git switch -q main
git branch -D feature/interest
sha=$(git reflog --format='%h %gs' | grep 'commit: Add interest' | head -1 | cut -d' ' -f1)
git branch feature/interest "$sha"
check "branch restored" git cat-file -e feature/interest:Interest.java
```

## Step 5 – Recover a dropped stash

```bash
echo "// tax experiment" >> Ledger.java
git stash push -q -m "tax experiment"
git stash drop -q
git fsck --unreachable --no-reflogs 2>/dev/null | awk '$2 == "commit" {print $3}' |
  while read -r id; do git log -1 --format='%h %s' "$id"; done | tee ../lost.txt
lost=$(grep 'On main: tax experiment' ../lost.txt | cut -d' ' -f1)
git stash apply -q "$lost"
check "stash content is back" grep -q "tax experiment" Ledger.java
git commit -q -am "Add tax experiment"
```

Unreachable objects survive until `git gc` prunes them, normally after two weeks. After an accident, **do not run `git gc`**.

## Step 6 – The reverted-merge trap

A feature is merged, breaks production and is reverted. The team fixes it on the branch and merges again:

```bash
git switch -q -c feature/export
commit_file Export.java "class Export { }" "Add export"
git switch -q main
git merge -q --no-ff -m "Merge feature/export" feature/export
git revert --no-edit -m 1 HEAD                 # -m 1: keep the first parent, main
git switch -q feature/export
commit_file ExportFix.java "class ExportFix { }" "Fix export"
git switch -q main
git merge -q -m "Merge feature/export again" feature/export
ls
check "the fix arrived" test -f ExportFix.java
check "but the original feature is MISSING" test ! -f Export.java
```

```mermaid
gitGraph
  commit id: "start"
  branch feature/export
  commit id: "Add export"
  checkout main
  merge feature/export id: "merge 1"
  commit id: "revert merge 1" type: REVERSE
  checkout feature/export
  commit id: "Fix export"
  checkout main
  merge feature/export id: "merge 2: fix only"
```

Git considers "Add export" already merged, and the revert is a newer change. Solution: **revert the revert**.

```bash
revert=$(git log --format=%h --grep='^Revert "Merge feature/export"')
git revert --no-edit "$revert"
check "complete feature restored" test -f Export.java
```

**Architecture consequence:** for risky features, prefer a feature flag. Switching off is a configuration change and needs no history surgery.

## Challenges

1. You committed to `main` instead of a new branch, and have not pushed. Move the last two commits.
2. Restore one file as it was three commits ago without touching anything else.
3. Fill in the decision: *pushed? shared? already deployed?* → amend, reset, revert or roll forward.

<details><summary>Answers</summary>

1. `git branch feature/x`, then `git reset --hard HEAD~2`. The working tree must be clean first.
2. `git restore --source=HEAD~3 -- path/File.java`
3. Not pushed: amend or reset. Pushed and shared: revert. Deployed: redeploy the last good artifact first, then revert or fix.

</details>

---

[Index](../README.md) · [Previous lab](05-remotes-and-collaboration.md) · [Next lab](07-history-investigation.md)
