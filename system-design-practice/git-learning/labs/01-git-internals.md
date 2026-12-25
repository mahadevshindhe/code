# Lab 01 – Git Internals by Hand

**Goal:** build a commit without `git add` or `git commit`, and prove that a branch is only a pointer.
**Time:** 40 min · **Reading:** [Git internals](../docs/01-git-internals.md)

## Setup

Run all commands in **Git Bash** (Windows), or any bash or zsh terminal, starting in the `git-learning` folder.

```bash
source labs/setup.sh 01
git init shop && cd shop
```

## Step 1 – Store content as a blob

```bash
echo 'class Order {}' > Order.java
blob=$(git hash-object -w Order.java)
git cat-file -t "$blob"
git cat-file -p "$blob"
```

The ID is a SHA-1 of a small header plus the content. Calculate it yourself:

```bash
size=$(wc -c < Order.java | tr -d ' ')
manual=$({ printf 'blob %s\0' "$size"; cat Order.java; } | openssl dgst -sha1 -r | cut -d' ' -f1)
echo "$manual"
check "the object ID is sha1(header + content)" test "$manual" = "$blob"
```

The blob holds no file name. Names live in trees.

## Step 2 – Build a tree and a commit

```bash
git update-index --add --cacheinfo "100644,$blob,Order.java"   # what "git add" does
tree=$(git write-tree)                                         # snapshot of the index
git cat-file -p "$tree"
commit=$(echo "Add Order" | git commit-tree "$tree")           # what "git commit" does
git update-ref refs/heads/main "$commit"                       # move the branch
git log --stat
check "working tree is clean" test -z "$(git status --porcelain)"
```

```mermaid
flowchart LR
  H["HEAD"] --> M["refs/heads/main"] --> C["commit: Add Order"] --> T["tree"] -->|"Order.java"| B["blob: class Order {}"]
```

## Step 3 – Identical content is stored once

```bash
mkdir legacy && cp Order.java legacy/Order.java
git add . && git commit -q -m "Copy Order"
git ls-files -s
check "two paths share one blob" test "$(git ls-files -s | awk '{print $2}' | sort -u | wc -l)" -eq 1
```

## Step 4 – A branch is a movable pointer

```bash
cat .git/HEAD
cat .git/refs/heads/main
git branch feature/payment
check "a new branch stores only a commit ID" test "$(cat .git/refs/heads/feature/payment)" = "$(git rev-parse main)"
```

Creating a branch wrote about 41 bytes. No files were copied. (A repository that uses the `reftable` format has no such files; `git show-ref` works for both.)

## Step 5 – Detached HEAD, and how to rescue the work

```bash
git switch --detach main
git commit -q --allow-empty -m "Experiment without a branch"
git switch main
git log --oneline --all                 # the experiment is not listed
git reflog -4                           # but HEAD's journal remembers it
git branch rescued 'HEAD@{1}'
check "experiment rescued" test "$(git log -1 --format=%s rescued)" = "Experiment without a branch"
```

## Step 6 – Loose objects become a packfile

Logically every commit is a full snapshot. Physically, packing stores similar objects as deltas.

```bash
for i in $(seq 1 40); do
  { seq 1 2000; echo "revision $i"; } > prices.csv
  git add prices.csv && git commit -q -m "Prices $i"
done
git count-objects -vH
git gc -q
git count-objects -vH
check "no reachable object is loose any more" test "$(git count-objects | cut -d' ' -f1)" -eq 0
git verify-pack -v .git/objects/pack/pack-*.idx | grep blob | sort -k3 -n | tail -3
```

Compare `size` before with `size-pack` after. In the last output, column 3 is the object size and column 4 the size in the pack. Most revisions of the file take only a few bytes.

## Challenges

1. Create a commit with **two parents** using `git commit-tree -p A -p B`. What did you just reimplement?
2. Run `git cat-file -p` on an annotated tag and on a lightweight tag. What differs?
3. Create a repository with `git init --object-format=sha256`. What changes in the IDs?

<details><summary>Answers</summary>

1. A merge commit. Git does not check whether the tree is a sensible combination.
2. An annotated tag is its own object with tagger, date and message. A lightweight tag resolves directly to the commit.
3. IDs have 64 hex characters. SHA-1 and SHA-256 repositories cannot exchange history directly, so check your forge and Java tooling (JGit) before using it.

</details>

---

[Index](../README.md) · [Next lab](02-daily-workflow.md)
