# Lab 09 – Monorepo and Multi-Repository Techniques

**Goal:** try every mechanism for sharing code and handling size, so that you can judge them in an architecture decision.
**Time:** 60 min · **Reading:** [Repository architecture](../docs/09-repository-architecture.md)

## Setup

```bash
source labs/setup.sh 09
git init -q pricing-lib && cd pricing-lib
commit_file Price.java "class Price { int v = 1; }" "Price v1"
cd ..
```

## Step 1 – Submodule: a pinned reference

```bash
git init -q shop-a && cd shop-a
commit_file Shop.java "class Shop {}" "Add shop"
git -c protocol.file.allow=always submodule --quiet add "$LAB/pricing-lib" libs/pricing
git commit -q -m "Add pricing as submodule"
git ls-tree HEAD libs/                    # mode 160000: a commit ID, not files
check "parent stores only a commit ID" sh -c 'git ls-tree HEAD libs/ | grep -q "^160000 commit"'
cd ..
```

(`protocol.file.allow` is needed only because this lab uses a local path. Git blocks that for submodules since a security fix.)

The typical trap for every new developer and CI job:

```bash
git clone -q shop-a shop-a-clone
check "submodule folder is EMPTY after a normal clone" test -z "$(ls shop-a-clone/libs/pricing)"
git -C shop-a-clone -c protocol.file.allow=always submodule --quiet update --init --recursive
check "filled after submodule update" test -f shop-a-clone/libs/pricing/Price.java
```

An update of the library is a deliberate commit in the parent:

```bash
cd pricing-lib && commit_file Price.java "class Price { int v = 2; }" "Price v2" && cd ../shop-a
git -c protocol.file.allow=always submodule --quiet update --remote libs/pricing
git diff --submodule=log
git commit -q -am "Update pricing to v2"
cd ..
```

## Step 2 – Subtree: a copy with a link

```bash
git init -q shop-b && cd shop-b
commit_file Shop.java "class Shop {}" "Add shop"
git subtree add --prefix=libs/pricing "$LAB/pricing-lib" main --squash
cd .. && git clone -q shop-b shop-b-clone
check "files are present after a normal clone" test -f shop-b-clone/libs/pricing/Price.java

cd pricing-lib && commit_file Price.java "class Price { int v = 3; }" "Price v3" && cd ../shop-b
git subtree pull --prefix=libs/pricing "$LAB/pricing-lib" main --squash -m "Update pricing to v3"
check "updated" grep -q "v = 3" libs/pricing/Price.java
cd ..
```

| | Submodule | Subtree | Maven artifact |
|---|---|---|---|
| Stored in the consumer | Commit ID | Complete copy | Version in the POM |
| Extra step after clone | Yes | No | No |
| Contribute back | Commit and push in the submodule | `git subtree push` | Pull request in the library |
| Suitable for Java libraries | Rarely | Rarely | **Yes, the default** |

## Step 3 – Monorepo: download and check out less

```bash
git init -q mono && cd mono
git config uploadpack.allowFilter true
for m in orders payments catalog; do
  mkdir -p "$m/src"; seq 1 5000 | sed "s/^/$m /" > "$m/src/data.txt"
done
echo "<project/>" > pom.xml
git add . && git commit -q -m "Add modules"
cd ..

git clone -q --no-local --filter=blob:none --sparse mono mono-partial
cd mono-partial
ls
check "only root files are checked out" test ! -d payments
git rev-list --objects --all --missing=print | grep '^?' || true     # blobs not downloaded
git sparse-checkout set payments
ls
check "payments is here" test -f payments/src/data.txt
check "orders is not" test ! -d orders
cd ..
```

*Partial clone* reduces the **download** and fetches blobs on demand. *Sparse checkout* reduces the **working tree**. A *shallow clone* (`--depth 1`) cuts **history** and breaks `merge-base` and `describe`. Use it only for throwaway CI jobs.

## Step 4 – Worktree: two branches at the same time

A hotfix arrives in the middle of a large change. No stash and no second clone needed:

```bash
cd mono
git worktree add -q -b hotfix/tax ../mono-hotfix main
git worktree list
( cd ../mono-hotfix && commit_file payments/Tax.java "class Tax {}" "Fix tax" )
check "commit is visible in the main folder" git cat-file -e hotfix/tax:payments/Tax.java
git worktree remove ../mono-hotfix
git branch                              # the branch remains
cd ..
```

Each worktree has its own `target/` folder, so the builds do not interfere. The same branch cannot be checked out twice.

## Step 5 – Large files with LFS

```bash
if git lfs version; then
  git init -q media && cd media
  git lfs install --local
  git lfs track "*.pdf"
  seq 1 100000 > manual.pdf
  git add . && git commit -q -m "Add manual"
  git cat-file -p HEAD:manual.pdf        # a pointer of three lines
  check "Git stores only a pointer" sh -c 'git cat-file -p HEAD:manual.pdf | grep -q "^oid sha256:"'
  cd ..
fi
```

LFS must be configured **before** the first commit of a large file. `git lfs migrate import` converts existing history, but it rewrites all IDs. JARs and Docker images belong in an artifact repository, not in LFS.

## Step 6 – Bundle: transfer without a network

For isolated environments, one file contains a complete repository:

```bash
git -C mono bundle create "$LAB/mono.bundle" --all
git -C mono bundle verify "$LAB/mono.bundle"
git clone -q -b main mono.bundle mono-offline
check "clone from a file" test -f mono-offline/pom.xml
```

## Challenges

1. Your team changes a library and its consumer together every week. Which of the three options do you remove first?
2. Run `git maintenance start --scheduler=auto` on a real, large repository. What is scheduled? (Undo with `git maintenance stop`.)
3. Write an ADR: *12 services, 3 teams, 2 shared libraries: monorepo or not?* Use the template in [the reading](../docs/09-repository-architecture.md#adr-template).

<details><summary>Answers</summary>

1. The separation itself. Frequent joint changes show that both belong in one repository, or that the interface is wrong.
2. Hourly prefetch and commit-graph update, daily incremental repack. The effect is noticeable only with large histories. Run this outside the lab terminal, because the lab uses its own configuration.
3. There is no single correct answer. The decision should mention joint changes, CI selection, access rights and versioning of the libraries.

</details>

---

[Index](../README.md) · [Previous lab](08-releases-and-hotfixes.md) · [Next lab](10-hooks-and-ci.md)
