# Lab 05 – Remotes and Collaboration

**Goal:** simulate a server and two developers, handle a rejected push, and force-push without destroying a colleague's work.
**Time:** 45 min · **Reading:** [Remotes and collaboration](../docs/04-remotes-and-collaboration.md)

## Setup

A bare repository plays the role of GitHub or GitLab.

```bash
source labs/setup.sh 05
git init -q --bare server.git
git clone -q server.git alice
git clone -q server.git bob
git -C alice config user.name Alice
git -C bob config user.name Bob
```

```mermaid
flowchart TB
  A["alice/"] <-->|"push / fetch"| S[("server.git<br/>bare, no working tree")]
  B["bob/"] <-->|"push / fetch"| S
```

## Step 1 – First push and upstream tracking

```bash
cd alice
commit_file README.md "Catalog service" "Initial commit"
git push -q -u origin main
git branch -vv
cd ../bob
git pull -q origin main
check "Bob has Alice's commit" test -f README.md
```

## Step 2 – The rejected push

Both work on `main`. Alice is faster.

```bash
cd ../alice
commit_file Product.java "class Product {}" "Add Product"
git push -q
cd ../bob
commit_file Category.java "class Category {}" "Add Category"
git push origin main || echo "Rejected: non-fast-forward"
```

The server refuses because accepting would drop Alice's commit. Look before you integrate:

```bash
git fetch -q
git log --oneline --graph --all
git rev-list --left-right --count origin/main...main     # behind, ahead
check "1 behind, 1 ahead" test "$(git rev-list --left-right --count origin/main...main | tr '\t' ' ')" = "1 1"
git pull -q --rebase origin main
git push -q origin main
check "linear history" test "$(git rev-list --merges --count main)" -eq 0
```

`git fetch` changes only `origin/*` and is always safe. `git pull` is fetch plus merge or rebase. Decide once per team: `git config --global pull.rebase true` or `pull.ff only`.

## Step 3 – Force push, the safe way

Alice and Bob share a branch. Alice amends, Bob pushes in between.

```bash
cd ../alice
git switch -q -c feature/search
commit_file Search.java "class Search {}" "Add search"
git push -q -u origin feature/search

cd ../bob
git fetch -q && git switch -q feature/search
commit_file Index.java "class Index {}" "Add index"
git push -q

cd ../alice
git commit -q --amend -m "Add product search"
git push --force-with-lease || echo "Refused: the server has something Alice has not seen"
check "Bob's commit is safe" test "$(git -C ../server.git log -1 --format=%s feature/search)" = "Add index"
```

The lease compares the server with Alice's `origin/feature/search`. **A background fetch, which many IDEs run, silently updates that reference** and defeats the protection. `--force-if-includes` additionally requires that the fetched commits were integrated locally:

```bash
git fetch -q                       # what the IDE does in the background
git push --force-with-lease --force-if-includes || echo "Still refused"
check "Bob's commit is still safe" test "$(git -C ../server.git log -1 --format=%s feature/search)" = "Add index"
git config --global push.useForceIfIncludes true
```

Alice changed only a message. On a shared branch that is not worth a rewrite, so she takes the server's version and continues with a normal commit:

```bash
git rebase -q --onto origin/feature/search HEAD~1   # same change already there, so Git skips it
commit_file SearchTest.java "class SearchTest {}" "Test product search"
git push -q                                         # no force needed
check "both contributions present" git cat-file -e origin/feature/search:Index.java
```

## Step 4 – What a pull request is

A pull request is a server-side reference plus a discussion. GitHub publishes each one as `refs/pull/<id>/head`. Imitate that:

```bash
git switch -q -c feature/pr main
commit_file Pr.java "class Pr {}" "Proposed change"
git push -q origin HEAD:refs/pull/1/head

cd ../bob
git fetch -q origin refs/pull/1/head:review/1     # review locally
git diff --stat origin/main...review/1            # three dots: only what the PR adds
check "PR fetched" test "$(git log -1 --format=%s review/1)" = "Proposed change"
```

## Step 5 – Clean up stale branches

```bash
git push -q origin --delete feature/search
cd ../alice
git branch -r
git fetch -q --prune
git branch -r
check "stale remote branch gone" not git rev-parse --verify -q origin/feature/search
```

## Challenges

1. Repeat step 3 with plain `git push --force`. Then recover Bob's commit. Where can you still find it?
2. Set up a fork workflow with a second bare repository and the remotes `origin` (fork) and `upstream`.
3. Compare `git diff main..feature` and `git diff main...feature` after `main` has moved on.

<details><summary>Answers</summary>

1. In Bob's clone (branch or reflog), and in Alice's object store if she had fetched. A bare server has no reflog by default.
2. `git remote add upstream <url>`, `git fetch upstream`, `git rebase upstream/main`, `git push origin feature`.
3. Two dots compare the two tips and also show main's new work, reversed. Three dots compare with the merge base, which is what a pull request shows.

</details>

---

[Index](../README.md) · [Previous lab](04-rebase-and-clean-history.md) · [Next lab](06-undo-and-recovery.md)
