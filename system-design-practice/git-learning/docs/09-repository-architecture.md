# 9. Repository Architecture

> **In one sentence:** what changes together belongs together. Repository boundaries should follow team and release boundaries.

## Monorepo or many repositories?

```mermaid
flowchart LR
  subgraph Mono["Monorepo"]
    direction TB
    R1["one repository"] --- O1["orders"] & P1["payments"] & L1["shared"]
  end
  subgraph Poly["Many repositories"]
    direction TB
    O2["orders"] -->|"Maven version"| L2["shared"]
    P2["payments"] -->|"Maven version"| L2
  end
```

| Criterion | Monorepo | Many repositories |
|---|---|---|
| Change across modules | One atomic commit | Several coordinated pull requests |
| Dependencies | Always the current state | Versioned, differ between consumers |
| CI | Must select affected modules | Simple per repository |
| Access rights | All can read; writing through CODEOWNERS | Precise |
| Team autonomy | Shared rules | High, with a risk of divergence |
| Tool effort | High from a certain size | Spread over many repositories |

An atomic **commit** is not an atomic **deployment**. Even in a monorepo, services must remain compatible with the previous version during a rollout.

```mermaid
flowchart TD
  A{"Do the parts regularly<br/>change together?"}
  A -->|yes| B{"Same team or<br/>close cooperation?"}
  A -->|no| P["Separate repositories"]
  B -->|yes| M["One repository"]
  B -->|no| C["Check the interface first:<br/>why do they change together?"]
  M --> S{"Different access rights needed?"}
  S -->|yes| P
```

A good compromise for many organisations is **one repository per team or domain**, with a multi-module Maven build.

## Sharing code

| Mechanism | Use when | Problem |
|---|---|---|
| **Maven artifact** | Default for Java | Versions must be kept up to date (Renovate, Dependabot) |
| **Submodule** | Exact source state is needed: firmware, specifications, test data | Extra steps, often forgotten in CI |
| **Subtree** | Rarely changed foreign code, consumers should notice nothing | Contributing back is laborious |
| **Copy** | Few stable lines | Corrections do not spread |

## Scaling

| Technique | Reduces | Command | Suitable for |
|---|---|---|---|
| Partial clone | Download | `clone --filter=blob:none` | Developers |
| Sparse checkout | Working tree | `sparse-checkout set payments` | Monorepo developers |
| Shallow clone | History | `clone --depth 1` | Throwaway CI jobs |
| Worktree | Several clones | `worktree add` | Parallel branches |
| LFS | Large files in history | `lfs track "*.psd"` | Media, models |
| Maintenance | Slow commands | `maintenance start` | Every large repository |
| File monitor | Slow `status` | `config core.fsmonitor true` | Many files on Windows or macOS |

`scalar clone <url>` configures several of these at once.

**Limits of LFS:** the server and every CI job need support and storage, and history cannot be moved easily. Build artifacts do not belong there.

## Changing the structure

| Task | Tool |
|---|---|
| Extract a folder with history | `git subtree split`, or `git filter-repo --path` |
| Combine repositories with history | `git filter-repo --to-subdirectory-filter orders`, then `merge --allow-unrelated-histories` |
| Migrate from Subversion | `git svn clone --stdlayout --authors-file=…`, then convert tags |
| Offline transfer | `git bundle` |
| Move to another server | `git clone --mirror`, then `git push --mirror` |

`--mirror` transfers only Git data. Pull requests, issues, rules, secrets and LFS objects must be migrated separately.

## ADR template

```markdown
# ADR-NNN: <decision in one sentence>

- Status: proposed | accepted | superseded by ADR-MMM
- Date:

## Context
Which forces apply? Numbers instead of adjectives: teams, joint changes per month, build time.

## Options
1. <option>: advantages, disadvantages
2. <option>: advantages, disadvantages

## Decision
We choose … because …

## Consequences
What becomes easier, what harder? How do we notice that the decision was wrong?
```

**Practise:** [Lab 09](../labs/09-large-repositories.md), [Lab 12](../labs/12-capstone-extract-a-service.md)

---

[Index](../README.md) · [Previous](08-releases-and-versioning.md) · [Next](10-hooks-and-cicd.md)
