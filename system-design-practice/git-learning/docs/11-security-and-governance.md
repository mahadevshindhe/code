# 11. Security and Governance

> **In one sentence:** whoever can change the repository can change production. Treat it like a production system.

## Threats and controls

```mermaid
flowchart LR
  DEV["Developer machine"] --> REPO["Repository"] --> CI["CI"] --> REG["Registry"] --> PROD["Production"]
  T1["Stolen token<br/>false identity"] -.-> DEV
  T2["Leaked secret<br/>unreviewed change"] -.-> REPO
  T3["Manipulated action<br/>or workflow"] -.-> CI
  T4["Replaced artifact"] -.-> REG
```

| Threat | Control |
|---|---|
| Stolen credentials | Hardware keys or passkeys, short-lived tokens, SSO |
| False author | Signed commits and tags |
| Unreviewed change | Protected branches, CODEOWNERS, no exceptions for admins |
| Secret in the repository | Push protection, scanner in CI, vault |
| Manipulated CI | Actions pinned to a SHA, minimal token rights, reviewed workflows |
| Secrets in foreign PRs | No secrets for forks; caution with `pull_request_target` |
| Replaced artifact | Provenance (SLSA), signed images, deployment by digest |
| Malicious repository | Git's `safe.directory`, no automatic hooks, current Git version |

## Signatures

| | SSH | GPG | Sigstore (gitsign) |
|---|---|---|---|
| Setup | Simple, existing key | Laborious | OIDC login |
| Key management | Allowed-signers file or forge | Web of trust, expiry | No long-lived keys |
| Suitable for | **Most teams** | Existing GPG processes | Automation, open source |

A signature proves possession of a key, not that the content is good. Squash and rebase on the forge create new commits, which then carry the **forge's** signature or none at all.

## Leaked secret

1. **Revoke and rotate**, immediately. Nothing else ends the danger.
2. Check access logs since the time of the commit.
3. Clean the history (`git filter-repo --replace-text`) if data protection or a scanner demands it. This rewrites all following IDs and requires new clones for everyone.
4. Prevent repetition: push protection, `.gitignore`, `application-local.yml` outside Git, short-lived credentials through OIDC instead of static keys.

Java-specific places to check: `application-*.yml`, `settings.xml`, `gradle.properties`, `*.jks`, `*.p12`, test resources, Docker Compose files.

## Basic rules for a protected branch

- [ ] Changes only through pull requests, at least one approval
- [ ] Approval by code owners, expires with new commits
- [ ] Required checks, up to date with `main` or through a merge queue
- [ ] No force push, no deletion
- [ ] Applies to administrators too, with a documented emergency path
- [ ] Tags `v*` protected
- [ ] Uniform merge method

```text
# .github/CODEOWNERS: the LAST matching line wins
*                       @example/platform
/payments/              @example/payments
/.github/               @example/security
/**/pom.xml             @example/platform
/docs/adr/              @example/architects
```

Every owner must have write access, otherwise the line is ignored. With many hundred files per owner, the review becomes a formality.

## Governance for many repositories

| Topic | Recommendation |
|---|---|
| Rules | Centrally as organisation rulesets or Terraform, not by hand |
| New repositories | Template with CI, CODEOWNERS, `.gitattributes`, ADR folder |
| Inventory | Owner, criticality and lifecycle for each repository; archive unused ones |
| Dependencies | Renovate or Dependabot, automatic merge for patches with good tests |
| Audit | Forward the audit log of the forge to the SIEM |
| Availability | Independent backup (`clone --mirror`) **plus** metadata; test the restore |

A Git clone is not a backup: a `push --mirror` or deletion copies the damage too. Keep versioned, separately protected copies.

## Regulated environments

An auditor typically wants to see separation of duties, traceability and completeness:

```mermaid
flowchart LR
  REQ["Requirement PAY-1423"] --> PR["Pull request<br/>four-eyes principle"] --> CK["Test evidence"] --> TAG["Signed tag"] --> DEP["Approved deployment"]
```

The forge settings and pull request data are evidence, not the Git history alone. Define their retention period.

**Practise:** [Lab 11](../labs/11-security.md)

---

[Index](../README.md) · [Previous](10-hooks-and-cicd.md) · [Next: cheat sheet](cheat-sheet.md)
