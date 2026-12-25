# Lab 02 – Daily Workflow in a Java Project

**Goal:** make clean, reviewable commits and avoid the usual Java repository problems: committed build output, line-ending noise and mixed changes.
**Time:** 40 min · **Reading:** [Daily workflow](../docs/02-daily-workflow.md)

## Setup

```bash
source labs/setup.sh 02
git init orders && cd orders
```

## Step 1 – The ignore trap

A log file is committed first and ignored later:

```bash
commit_file app.log "started" "Initial commit"
printf '%s\n' 'target/' '*.class' '*.log' '.env' > .gitignore
git add .gitignore && git commit -q -m "Add gitignore"
echo "more output" >> app.log
git status --short
check "a tracked file is NOT ignored" test -n "$(git status --porcelain app.log)"
```

`.gitignore` affects only untracked files. Stop tracking the file but keep it on disk:

```bash
git rm -q --cached app.log
git commit -q -m "Stop tracking app.log"
git check-ignore -v app.log             # which rule ignores it?
check "ignored now" test -z "$(git status --porcelain)"
check "still on disk" test -f app.log
```

## Step 2 – Normalise line endings

```bash
printf '%s\n' '* text=auto eol=lf' '*.cmd text eol=crlf' '*.jar binary' '*.java text diff=java' > .gitattributes
printf 'class Win {\r\n}\r\n' > Win.java        # created by an editor that writes CRLF
git add .gitattributes Win.java
git ls-files --eol Win.java                     # i/ = index, w/ = working tree
check "LF in the repository" sh -c 'git ls-files --eol Win.java | grep -q "^i/lf"'
git commit -q -m "Normalise line endings"
```

`.gitattributes` is versioned and applies to everyone. `core.autocrlf` is a personal setting and cannot be relied on.

## Step 3 – Two changes, two commits

```bash
{ echo 'class OrderService {'; for i in $(seq 1 20); do echo "  // line $i"; done; echo '}'; } > OrderService.java
git add . && git commit -q -m "Add OrderService"
sed -e 's|// line 2$|int maxItems = 50; // bug fix|' -e 's|// line 19$|// reformatted|' OrderService.java > t && mv t OrderService.java
git diff
```

The bug fix and the cosmetic change belong in different commits. Stage only the first hunk. Interactively you run `git add -p` and answer `y`, then `n`:

```bash
printf 'y\nn\n' | git add -p OrderService.java
git diff --staged        # goes into the next commit
git diff                 # stays in the working tree
check "fix is staged" sh -c 'git diff --staged | grep -q "maxItems"'
check "formatting is not staged" sh -c '! git diff --staged | grep -q "reformatted"'
git commit -q -m "Limit orders to 50 items"
git commit -q -am "Reformat OrderService"
```

```mermaid
flowchart LR
  W["Working tree"] -->|"git add -p"| I["Index"] -->|"git commit"| R["Repository"]
  R -->|"git restore --staged"| I
  I -->|"git restore"| W
```

## Step 4 – Interrupted work

```bash
echo '// half finished' >> OrderService.java
echo 'class Draft {}' > Draft.java
git stash push -q -u -m "wip: discount rules"     # -u includes untracked files
check "clean tree for the urgent task" test -z "$(git status --porcelain)"
commit_file Hotfix.java "class Hotfix {}" "Fix urgent issue"
git stash list
git stash pop
check "work is back" test -f Draft.java
```

For anything longer than an hour, use a branch or a [worktree](09-large-repositories.md) instead. Stashes are local and easily forgotten.

## Step 5 – Discard safely

```bash
git restore OrderService.java       # discards unstaged edits; there is no undo
git clean -n                        # preview first
git clean -fd                       # delete untracked files, ignored files stay
check "clean" test -z "$(git status --porcelain)"
check "ignored app.log survived" test -f app.log
```

`git clean -fdx` also deletes ignored files, including `.env` and IDE settings. Always run it with `-n` first.

## Step 6 – Repair the last commit

```bash
commit_file Tax.java "class Tax {}" "Ad tax"
before=$(git rev-parse HEAD)
echo 'class TaxTest {}' > TaxTest.java
git add TaxTest.java
git commit -q --amend -m "Add tax calculation" -m "VAT is rounded per line item because the finance system does the same."
git show --stat
check "amend creates a NEW commit" test "$before" != "$(git rev-parse HEAD)"
```

Because the ID changes, amend only commits that nobody else has based work on.

## Challenges

1. Rename `Tax.java` to `VatCalculator.java`, change one line and commit. Does `git log --follow` find the history? What if you change 80 % of the lines?
2. Ignore `*.jar` but keep `.mvn/wrapper/maven-wrapper.jar` tracked.
3. Create a global ignore file for your IDE. Why is this better than adding `.idea/` to 60 repositories?

<details><summary>Answers</summary>

1. Yes for the small change. Git stores no renames; it detects them by similarity (50 % by default). Hence: rename in one commit, change in the next.
2. Add `!.mvn/wrapper/maven-wrapper.jar` after `*.jar`. This works only if no parent folder is ignored.
3. `git config --global core.excludesFile ~/.gitignore_global`. Personal tools stay personal, and the project file lists only project output.

</details>

---

[Index](../README.md) · [Previous lab](01-git-internals.md) · [Next lab](03-branching-and-merging.md)
