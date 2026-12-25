# Lab 08 – Releases, Hotfixes and Backports

**Goal:** release from trunk, patch an old version while `main` has moved on, and prove which fixes are in which release.
**Time:** 40 min · **Reading:** [Branching strategies](../docs/07-branching-strategies.md), [Releases and versioning](../docs/08-releases-and-versioning.md)

## Setup

```bash
source labs/setup.sh 08
git init checkout-service && cd checkout-service
commit_file Cart.java "class Cart {}" "feat: add cart"
commit_file Checkout.java "class Checkout { int retries = 0; }" "feat: add checkout"
```

```mermaid
gitGraph
  commit id: "feat: checkout" tag: "v1.0.0"
  branch release/1.0
  checkout main
  commit id: "feat: vouchers"
  commit id: "fix: retry" type: HIGHLIGHT
  checkout release/1.0
  cherry-pick id: "fix: retry"
  commit id: "release" tag: "v1.0.1"
  checkout main
  commit id: "feat: wallet" tag: "v1.1.0"
```

## Step 1 – Tag a release

```bash
git tag -a v1.0.0 -m "Release 1.0.0"
git branch release/1.0 v1.0.0
check "annotated tag is its own object" test "$(git cat-file -t v1.0.0)" = "tag"
```

Use annotated tags for releases, because they record who released and when. Tags are not pushed automatically: `git push origin v1.0.0`.

## Step 2 – Development continues, then production breaks

```bash
commit_file Voucher.java "class Voucher {}" "feat: add vouchers"
commit_file Checkout.java "class Checkout { int retries = 3; }" "fix: retry failed payments"
```

Vouchers must not go live yet. Fix **upstream first**: the correction goes to `main`, then as a copy to the release branch.

```bash
fix=$(git log -1 --format=%H --grep="fix: retry")
git switch -q release/1.0
git cherry-pick -x "$fix"
git log -1
git tag -a v1.0.1 -m "Release 1.0.1"
check "fix is in the release" grep -q "retries = 3" Checkout.java
check "vouchers are not" test ! -f Voucher.java
```

`-x` writes the origin into the message, which auditors and the next step need. Fixing only on the release branch is the classic cause of a bug that "returns" in the next version.

## Step 3 – Which fixes are missing where?

```bash
git switch -q main
commit_file Money.java "class Money { int scale = 2; }" "fix: round to cents"
git tag --contains "$fix"               # empty: v1.0.1 contains a COPY with another ID
git cherry -v release/1.0 main          # "-" = already there as a copy, "+" = missing
check "retry fix is recognised as a copy" sh -c 'git cherry -v release/1.0 main | grep -q "^- .*retry"'
check "rounding fix is missing" sh -c 'git cherry -v release/1.0 main | grep -q "^+ .*round"'
```

`git cherry` compares patch content, so it fails if a backport had to be adapted. That is another reason for `-x`.

## Step 4 – Derive version and changelog

With Conventional Commits, the next SemVer version follows from the history:

```bash
commit_file Wallet.java "class Wallet {}" "feat: add wallet"
range="v1.0.0..main"
if   git log --format=%B "$range" | grep -qE '^BREAKING CHANGE:|^[a-z]+(\([^)]*\))?!:'; then bump=major
elif git log --format=%s "$range" | grep -qE '^feat(\(|:)'; then bump=minor
else bump=patch; fi
echo "Next release: $bump"
check "minor release" test "$bump" = minor

{ echo "## 1.1.0"; echo; git log --format='- %s (%h)' "$range"; } | tee ../CHANGELOG.md
git tag -a v1.1.0 -m "Release 1.1.0"
```

## Step 5 – Connect an artifact to its commit

```bash
commit_file Next.java "class Next {}" "feat: next"
git describe --tags                      # v1.1.0-1-g<hash>: 1 commit after v1.1.0
check "describe names the position" sh -c 'git describe --tags | grep -q "^v1.1.0-1-g"'
git archive --format=tar --prefix=checkout-1.1.0/ -o ../checkout-1.1.0.tar v1.1.0
check "archive contains the released source" sh -c 'tar -tf ../checkout-1.1.0.tar | grep -q Wallet.java'
```

In a Spring Boot service, the `git-commit-id-maven-plugin` writes this into `git.properties`, and `/actuator/info` shows it. During an incident you then know exactly what is running.

## Challenges

1. A security fix must go to versions 1.0, 1.1 and `main`. Describe the order and how you prove completeness.
2. Someone moved the tag `v1.0.0` on the server. What do others see, and how do you prevent it?
3. Create a pre-release `v2.0.0-rc.1`. Where does `git tag --sort=-v:refname` list it relative to `v2.0.0`?

<details><summary>Answers</summary>

1. First `main`, then `cherry-pick -x` to each supported branch. Prove it with `git cherry` or by searching for the "cherry picked from" line. For embargoed fixes, work in a private fork and publish all branches together.
2. `git fetch` does not replace an existing local tag unless told to, so people silently build different sources. Protect tags on the forge and never reuse a version number.
3. By default the release candidate counts as **newer**, because Git compares the suffix as text. Set `git config versionsort.suffix -rc`.

</details>

---

[Index](../README.md) · [Previous lab](07-history-investigation.md) · [Next lab](09-large-repositories.md)
