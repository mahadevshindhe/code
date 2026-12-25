# Lab 04 – Rebase and Clean History

**Goal:** turn messy work into a reviewable series, handle stacked branches, and prove that a rebase changed nothing by accident.
**Time:** 45 min · **Reading:** [Branching, merging and rebasing](../docs/03-branching-merging-rebasing.md)

## Setup

```bash
source labs/setup.sh 04
git init payments && cd payments
commit_file README.md "Payments" "Initial commit"
```

## Step 1 – Fixup and autosquash

```bash
git switch -q -c feature/refund
commit_file Refund.java 'class Refund { }' "Add refund entity"
commit_file RefundService.java 'class RefundService { }' "Add refund service"
git switch -q main
commit_file Audit.java 'class Audit { }' "Add audit"
git switch -q feature/refund
```

The reviewer wants a change in the **first** commit. Mark the correction instead of writing "review comments":

```bash
echo 'class Refund { long cents; }' > Refund.java
target=$(git log --format=%h --grep="Add refund entity")
git commit -q -a --fixup="$target"
git log --oneline main..
```

Rebase onto `main` and fold the fixup in. Run by hand, `git rebase -i --autosquash main` opens the todo list. The variable below accepts the list unchanged:

```bash
GIT_SEQUENCE_EDITOR=true git rebase -q -i --autosquash main
git log --oneline --graph --all
check "two clean commits on top of main" test "$(git rev-list --count main..)" -eq 2
check "main is contained" git merge-base --is-ancestor main HEAD
```

| Todo command | Effect |
|---|---|
| `pick` / `drop` | Keep or remove the commit |
| `reword` | Change the message |
| `edit` | Stop here, for example to split the commit |
| `squash` / `fixup` | Combine with the previous commit, and keep or discard the message |
| `exec` | Run a command, such as `mvn -q test`, after a commit |

## Step 2 – Compare before and after

The reflog still has the old version of the branch.

```bash
git range-diff main 'feature/refund@{1}' feature/refund
check "old commits still exist" git cat-file -e 'feature/refund@{1}'
```

`range-diff` compares two versions of a patch series. Use it to review a pull request again after a force push.

## Step 3 – Every commit must build

```bash
git rebase -q --exec 'javac -d ../out *.java' main
check "each commit compiled" test "$(git rev-list --count main..)" -eq 2
```

`git bisect` ([Lab 07](07-history-investigation.md)) works only as well as this property holds.

## Step 4 – Stacked branches after a squash merge

`feature/api` builds on `feature/model`. The first is squash-merged. A plain rebase would replay the model commits again.

```bash
git switch -q main
git switch -q -c feature/model
commit_file Model.java 'class Model { }' "Model part 1"
commit_file Model.java 'class Model { int id; }' "Model part 2"
git switch -q -c feature/api
commit_file Api.java 'class Api { }' "Add API"

git switch -q main
git merge -q --squash feature/model && git commit -q -m "Add model (squashed)"

git rebase -q --onto main feature/model feature/api
git log --oneline --graph main feature/api
check "only the API commit was moved" test "$(git rev-list --count main..feature/api)" -eq 1
```

Read `--onto main feature/model feature/api` as: *take the commits in `feature/api` that are not in `feature/model`, and put them on `main`.*

```mermaid
gitGraph
  commit id: "base"
  branch feature/model
  commit id: "Model 1"
  commit id: "Model 2"
  branch feature/api
  commit id: "Add API" type: HIGHLIGHT
  checkout main
  commit id: "Add model (squashed)"
```

## Step 5 – Conflicts during a rebase: sides are swapped

```bash
git switch -q -c feature/timeout main
commit_file Http.java 'timeout = 5' "Feature: timeout 5"
git switch -q main
commit_file Http.java 'timeout = 30' "Main: timeout 30"
git switch -q feature/timeout
git rebase main || echo "Conflict, as expected"
git show :2:Http.java       # "ours"   = main, the new base
git show :3:Http.java       # "theirs" = your own commit
check "ours is main during a rebase" test "$(git show :2:Http.java)" = "timeout = 30"
git checkout -q --theirs Http.java
git add Http.java
GIT_EDITOR=true git rebase --continue
check "my change won" grep -q 'timeout = 5' Http.java
```

A rebase checks out the target and replays your commits onto it, so "ours" is the branch you rebase *onto*. `git rebase --abort` always returns to the start.

## Challenges

1. Split one commit in two: mark it `edit`, run `git reset HEAD~`, then commit in two parts.
2. Rebase a stack of three branches in one go with `--update-refs`.
3. A colleague has based work on your branch and you rebase it. Draw what they see after `git pull`.

<details><summary>Answers</summary>

1. Finish with `git rebase --continue`. Check with `git range-diff` that the combined content is unchanged.
2. Check out the top branch and run `git rebase --update-refs main`. Git moves the lower branches along.
3. Old and new copies of your commits appear side by side, joined by a merge. That is the reason for the rule: *do not rewrite commits that others build on.*

</details>

---

[Index](../README.md) · [Previous lab](03-branching-and-merging.md) · [Next lab](05-remotes-and-collaboration.md)
