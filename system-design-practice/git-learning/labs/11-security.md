# Lab 11 – Signing and Leaked Secrets

**Goal:** show why author names prove nothing, sign commits with SSH, and handle a leaked password properly.
**Time:** 45 min · **Reading:** [Security and governance](../docs/11-security-and-governance.md)

## Setup

```bash
source labs/setup.sh 11
git init vault && cd vault
commit_file App.java "class App {}" "Add app"
```

## Step 1 – Anyone can be anyone

```bash
git -c user.name="CTO" -c user.email="cto@example.com" commit -q --allow-empty -m "Approve everything"
git log -1 --format='%an <%ae>: %s'
check "Git accepted a false identity" test "$(git log -1 --format=%an)" = "CTO"
```

Author and committer are free text. Push authentication proves who *pushed*, not who *wrote*.

## Step 2 – Sign with an SSH key

```bash
ssh-keygen -q -t ed25519 -N "" -C lab -f "$LAB/signing"      # lab only: a real key needs a passphrase
git config gpg.format ssh
git config user.signingKey "$LAB/signing.pub"
echo "lab@example.com $(cat "$LAB/signing.pub")" > "$LAB/allowed_signers"
git config gpg.ssh.allowedSignersFile "$LAB/allowed_signers"

git commit -q -S --allow-empty -m "Signed commit"
git log --show-signature -1
check "signature is valid" git verify-commit HEAD
check "the false CTO commit is not signed" not git verify-commit HEAD~1
git tag -s v1.0.0 -m "Signed release"
check "tag signature is valid" git verify-tag v1.0.0
```

Sign everything automatically with `commit.gpgSign true` and `tag.gpgSign true`. The allowed-signers file is the trust anchor, so protect changes to it.

## Step 3 – Deleting a secret does not remove it

```bash
commit_file application.yml "db.password: s3cr3t-demo" "Add configuration"
commit_file Service.java "class Service {}" "Add service"
commit_file application.yml 'db.password: ${DB_PASSWORD}' "Remove password"
check "not in the current version" sh -c '! git grep -q s3cr3t-demo'
git log --oneline -S's3cr3t-demo'          # but two commits contain or remove it
check "still in history" test "$(git log --oneline -S's3cr3t-demo' | wc -l)" -eq 2
```

Correct order in a real incident:

```mermaid
flowchart LR
  A["1. Revoke and rotate<br/>immediately"] --> B["2. Check access logs"] --> C["3. Clean history<br/>if worthwhile"] --> D["4. Prevent repetition<br/>push protection, vault"]
```

Step 1 is the only one that ends the danger. Bots find public secrets within minutes, and forks and clones keep the history.

## Step 4 – Clean the history

In practice, use [`git filter-repo`](https://github.com/newren/git-filter-repo): `git filter-repo --replace-text replacements.txt`. It must be installed separately, so this lab uses the older built-in `filter-branch`. It does the same here, but it is slow and has many pitfalls.

```bash
git clone -q . ../colleague                       # a colleague has a copy
before=$(git rev-parse HEAD)
export FILTER_BRANCH_SQUELCH_WARNING=1
git filter-branch --tree-filter \
  'if [ -f application.yml ]; then sed "s/s3cr3t-demo/REMOVED/" application.yml > .t && mv .t application.yml; fi' \
  --tag-name-filter cat -- --all

# filter-branch keeps a backup, and the reflog also refers to the old commits
git for-each-ref --format='%(refname)' refs/original | while read -r r; do git update-ref -d "$r"; done
git reflog expire --expire=now --all
git gc -q --prune=now

check "secret is gone here" test -z "$(git log --oneline --all -S's3cr3t-demo')"
check "commit IDs have changed" test "$before" != "$(git rev-parse HEAD)"
check "the colleague STILL has the secret" test -n "$(git -C ../colleague log --oneline -S's3cr3t-demo')"
```

If the colleague merges and pushes, the secret returns. All clones must be replaced, open pull requests recreated, and the forge asked to purge caches. Rewritten commits also lose their signatures.

## Challenges

1. Test a scanner, such as `gitleaks git .`, on your own repositories.
2. What can an attacker do with write access to `.github/workflows/`? Which two controls help?
3. Which files belong in `CODEOWNERS` with the security team as owner?

<details><summary>Answers</summary>

1. Integrate it in CI for new commits, and run it once over the full history. Exclude known false positives in a versioned file.
2. Read CI secrets and manipulate artifacts. Use mandatory review through `CODEOWNERS`, minimal token rights, actions pinned to a commit SHA, and protected environments.
3. Workflows, `CODEOWNERS` itself, build files (`pom.xml`, wrapper), authentication code, and infrastructure code.

</details>

---

[Index](../README.md) · [Previous lab](10-hooks-and-ci.md) · [Next lab](12-capstone-extract-a-service.md)
