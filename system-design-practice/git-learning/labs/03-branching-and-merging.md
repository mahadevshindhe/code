# Lab 03 – Branching, Merging and Conflicts

**Goal:** choose between fast-forward, merge commit and squash, resolve conflicts with full context, and see why a clean merge can still break the build.
**Time:** 50 min · **Reading:** [Branching, merging and rebasing](../docs/03-branching-merging-rebasing.md) · **Needs:** a JDK (`javac`)

## Setup

```bash
source labs/setup.sh 03
git init billing && cd billing
commit_file README.md "Billing" "Initial commit"
```

## Step 1 – Three ways to integrate

**Fast-forward:** `main` has not moved, so Git only moves the pointer.

```bash
git switch -q -c feature/a
commit_file A.java "class A {}" "Add A"
git switch -q main
git merge --ff-only feature/a
check "no merge commit" test "$(git rev-list --merges --count main)" -eq 0
```

**Merge commit:** the feature stays visible as a unit.

```bash
git switch -q -c feature/b
commit_file B1.java "class B1 {}" "Add B1"
commit_file B2.java "class B2 {}" "Add B2"
git switch -q main
git merge --no-ff -m "Merge feature/b" feature/b
git log --oneline --graph
git log --oneline --first-parent        # one line per feature
check "one merge commit" test "$(git rev-list --merges --count main)" -eq 1
```

**Squash:** one new commit with no link to the branch.

```bash
git switch -q -c feature/c
commit_file C.java "class C {" "wip"
commit_file C.java "class C {}" "fix typo"
git switch -q main
git merge --squash feature/c
git commit -q -m "Add C"
check "Git does not know that feature/c is merged" sh -c 'git branch --no-merged main | grep -q feature/c'
```

That last check explains why `git branch -d` refuses to delete branches after a squash merge.

## Step 2 – Resolve a conflict with the base visible

```bash
commit_file Vat.java 'class Vat { static int rate = 19; }' "Add VAT rate"
git switch -q -c feature/reduced-rate
commit_file Vat.java 'class Vat { static int rate = 7; }' "Use the reduced rate"
git switch -q main
commit_file Vat.java 'class Vat { static final int RATE = 19; }' "Make the rate a constant"
git config merge.conflictStyle zdiff3
git merge feature/reduced-rate || echo "Conflict, as expected"
cat Vat.java
```

`zdiff3` adds the middle part, the **common ancestor**. Read it as two intentions: we changed the *declaration*, they changed the *value*. The right result contains both.

```bash
git ls-files -u          # stage 1 = base, 2 = ours, 3 = theirs
check "three versions are in the index" test "$(git ls-files -u | wc -l)" -eq 3
echo 'class Vat { static final int RATE = 7; }' > Vat.java
git add Vat.java
git commit -q --no-edit
check "conflict resolved" test -z "$(git ls-files -u)"
```

Not sure during a merge? `git merge --abort` returns to the state before it.

## Step 3 – A clean merge that breaks the build

```bash
commit_file Invoice.java 'class Invoice { static int total() { return 100; } }' "Add Invoice"
git switch -q -c feature/report
commit_file Report.java 'class Report { int sum() { return Invoice.total(); } }' "Add report"
git switch -q main
commit_file Invoice.java 'class Invoice { static int grandTotal() { return 100; } }' "Rename total to grandTotal"
git merge -q -m "Merge feature/report" feature/report
check "Git reported no conflict" test -z "$(git status --porcelain)"
check "but the code does not compile" not javac -d ../out Invoice.java Report.java
```

Both branches were green on their own. Git merges text and knows nothing about Java. **Architecture consequence:** CI must test the *merge result*, for example with a merge queue or "branch must be up to date".

```mermaid
gitGraph
  commit id: "Add Invoice"
  branch feature/report
  commit id: "calls total()  ✔"
  checkout main
  commit id: "rename total()  ✔"
  merge feature/report id: "does not compile ✘" type: REVERSE
```

```bash
echo 'class Report { int sum() { return Invoice.grandTotal(); } }' > Report.java
check "fixed" javac -d ../out Invoice.java Report.java
git commit -q -am "Adapt report to grandTotal"
```

## Step 4 – Let Git remember a resolution

`rerere` (*reuse recorded resolution*) helps when a long-lived branch meets the same conflict repeatedly.

```bash
git config rerere.enabled true
git switch -q -c feature/limit
commit_file Limit.java 'class Limit { int max = 200; }' "Raise limit"
git switch -q main
commit_file Limit.java 'class Limit { int max = 50; }' "Add limit"
git merge feature/limit || echo "First time: resolve by hand"
echo 'class Limit { int max = 100; }' > Limit.java
git add Limit.java && git commit -q --no-edit

git reset -q --hard HEAD~1                      # undo the merge and repeat it
git merge feature/limit || echo "Second time: already resolved in the file"
cat Limit.java
check "recorded resolution reused" grep -q 'max = 100' Limit.java
git add Limit.java && git commit -q --no-edit
```

## Challenges

1. Run `git merge -X theirs` and `git merge -s ours` on a test branch. Which one drops *all* changes of the other branch?
2. One side deletes a class, the other edits it. Create this conflict. What does `git status` call it?
3. Preview a merge without touching the working tree, using `git merge-tree --write-tree main feature/x`.

<details><summary>Answers</summary>

1. `-s ours` records a merge but keeps only our content. `-X theirs` merges normally and prefers their side only in conflicting hunks.
2. "deleted by us" or "deleted by them". Resolve it with `git rm` or `git add`.
3. Exit status 0 means clean and 1 means conflicts. Forges use the same mechanism to show whether a pull request can be merged.

</details>

---

[Index](../README.md) · [Previous lab](02-daily-workflow.md) · [Next lab](04-rebase-and-clean-history.md)
