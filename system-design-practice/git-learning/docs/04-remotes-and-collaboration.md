# 4. Remotes and Collaboration

> **In one sentence:** every clone is a complete repository. "The server" is a convention that you strengthen with rules.

## Synchronisation

```mermaid
flowchart LR
  subgraph Local
    M["main"]
    O["origin/main<br/>last known state"]
  end
  S[("Server: main")]
  S -->|"fetch"| O
  O -->|"merge or rebase"| M
  M -->|"push"| S
```

- `git fetch` updates only `origin/*`. It never changes your work.
- `git pull` = fetch + integrate. Without a configured method, Git stops when both sides have moved.
- `git push` is accepted only if the server can fast-forward.

| Status | Meaning | Action |
|---|---|---|
| ahead 2 | You have 2 new commits | push |
| behind 3 | Server has 3 new commits | pull |
| ahead 2, behind 3 | Diverged | rebase or merge, then push |

## Force push

| Command | Behaviour |
|---|---|
| `--force` | Overwrites whatever is there |
| `--force-with-lease` | Only if the server matches your `origin/x` |
| `--force-with-lease --force-if-includes` | Also requires that you integrated the fetched state |

A background fetch by the IDE defeats the simple lease, so use the third form. Forbid force pushes on shared branches.

## Collaboration models

```mermaid
flowchart TB
  subgraph Shared["Shared repository: internal teams"]
    A1["Developer"] -->|"branch + PR"| R1[("team/service")]
  end
  subgraph Fork["Fork: open source, external partners"]
    A2["Developer"] -->|push| F[("fork")] -->|"PR"| U[("upstream")]
  end
```

| | Shared repository | Fork |
|---|---|---|
| Write access | All team members | Maintainers only |
| CI secrets | Available | Must not be available to foreign PRs |
| Suitable for | Trusted teams | Low trust, inner source across departments |

## Pull requests

```mermaid
sequenceDiagram
  participant D as Developer
  participant F as Forge
  participant C as CI
  participant R as Reviewer
  D->>F: push branch, open PR
  F->>C: build merge result
  C-->>F: tests, coverage, security scan
  F->>R: request review (CODEOWNERS)
  R-->>D: comments
  D->>F: fixup commits
  R-->>F: approve
  F->>F: merge queue tests the final combination
  F->>F: merge, delete branch
```

What works in practice:

- **Small:** below about 400 changed lines. Reviews of larger ones find fewer defects per line.
- **Description:** why, how tested, risk, rollback.
- **Machines check style**, humans check design, correctness and naming.
- **During review, add commits** instead of force-pushing. Squash at the end.
- **Response time** is the most important measure. Long waits lead to large pull requests.

### What an architect looks for in a review

- Does a module now depend on another in the wrong direction?
- Is a public contract (REST, event, database) still compatible with running versions?
- Can the change be rolled back, including the database migration?
- Does a decision deserve an ADR?

## Transports and authentication

| | SSH | HTTPS |
|---|---|---|
| Authentication | Key, preferably Ed25519 with passphrase or hardware key | Token through a credential manager |
| Firewalls | Port 22 often blocked | Rarely a problem |
| Automation | Deploy key per repository | Short-lived app or OIDC token |

Never write a token into the remote URL. It ends up in `.git/config` and in logs.

**Practise:** [Lab 05](../labs/05-remotes-and-collaboration.md)

---

[Index](../README.md) · [Previous](03-branching-merging-rebasing.md) · [Next](05-undo-and-recovery.md)
