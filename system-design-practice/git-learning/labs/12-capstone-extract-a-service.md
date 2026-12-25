# Lab 12 – Capstone: Extract a Service from a Monolith

**Scenario:** Meridian Pay (fictional) moves `payments` out of its monolith. History must be preserved for the audit. The monolith 1.x stays in production for another year and still contains payments, so fixes must flow back.
**Time:** 90 min · **Needs:** Labs 03, 06, 08 and 09

```mermaid
flowchart LR
  M["monolith<br/>orders/ payments/"] -->|"1. subtree split"| P["payments-service<br/>with history"]
  M -->|"2. release/1.x<br/>keeps payments/"| R["monolith 1.x"]
  M -->|"3. main<br/>without payments/"| N["monolith 2.0"]
  P -->|"4. fix as a patch<br/>into payments/"| R
```

Try to solve each step before reading the commands.

## Setup

```bash
source labs/setup.sh 12
git init -q monolith && cd monolith
commit_file orders/Order.java "class Order {}" "feat(orders): add order"
commit_file payments/Payment.java "class Payment { long cents; }" "feat(payments): add payment"
commit_file orders/OrderService.java "class OrderService {}" "feat(orders): add service"
commit_file payments/Refund.java "class Refund { boolean partial = false; }" "feat(payments): add refund"
git tag -a v1.0.0 -m "Release 1.0.0"
```

## Step 1 – Extract with history

```bash
git subtree split --prefix=payments -b payments-only
cd .. && git init -q payments-service && cd payments-service
git pull -q ../monolith payments-only
git log --oneline
ls
check "files are now at the root" test -f Payment.java
check "only the two payment commits" test "$(git rev-list --count HEAD)" -eq 2
check "author data preserved" test "$(git log -1 --format=%an)" = "Lab User"
```

`subtree split` needs no extra tools and leaves the original untouched. For several paths, renames or large histories, use `git filter-repo --path payments/ --path-rename payments/:` on a **fresh clone**.

## Step 2 – Separate 1.x and 2.0

```bash
cd ../monolith
git branch release/1.x v1.0.0
git rm -rq payments
git commit -q -m "refactor!: move payments to payments-service" \
  -m "BREAKING CHANGE: payments is now called through its API." \
  -m "Origin: monolith $(git rev-parse --short v1.0.0), see ADR-012."
check "main has no payments" test ! -d payments
check "release/1.x still does" git cat-file -e release/1.x:payments/Refund.java
```

The commit message links both histories. In five years, it is the only hint for someone searching for the origin.

## Step 3 – Fix in the new service

```bash
cd ../payments-service
commit_file Refund.java "class Refund { boolean partial = true; }" "fix: allow partial refunds"
```

## Step 4 – Carry the fix back to the monolith

The repositories have different paths and no usable common base. A patch transfers the commit including author and message:

```bash
git format-patch -1 -o ../patches
cd ../monolith
git switch -q release/1.x
git am --directory=payments ../patches/*.patch
git show --stat
check "fix is in the old path" grep -q "partial = true" payments/Refund.java
git tag -a v1.0.1 -m "Release 1.0.1"
```

If the patch does not apply cleanly, `git am -3` tries a three-way merge, provided the base blobs are present.

## Step 5 – Prove it

An auditor asks: *Which changes went into 1.0.1, and does 2.0 contain old payment code?*

```bash
git log --oneline v1.0.0..v1.0.1
git diff --stat v1.0.0 v1.0.1
check "exactly one change in 1.0.1" test "$(git rev-list --count v1.0.0..v1.0.1)" -eq 1
check "no payment files on main" test -z "$(git ls-tree -r --name-only main -- payments)"
```

## Your deliverables as an architect

Write one page for each, and discuss them with a colleague:

1. **ADR:** extract with history, extract without history, or keep it in the monorepo. Include what happens to open branches and how long 1.x is supported.
2. **Migration plan:** freeze of `payments/`, order of steps, access rights, pipelines, rollback.
3. **Governance:** branch rules, code owners, tags and versioning for the new repository.

<details><summary>Assessment criteria</summary>

- The ADR names a rejected alternative with its real advantages.
- The plan has a point of no return and says who decides on it.
- Open branches: merge them before the freeze, or transfer them with `format-patch` and `am`.
- Rollback is realistic: until the first change in the new repository, the old folder is simply used again.
- Backports have an owner and an end date. Otherwise the double maintenance lasts forever.
- Old build artifacts can still be traced to a commit in the monolith.
- The secret scan of the history happens **before** the new repository gets a wider audience.

</details>

---

[Index](../README.md) · [Previous lab](11-security.md)
