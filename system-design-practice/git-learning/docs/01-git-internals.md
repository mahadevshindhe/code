# 1. Git Internals

> **In one sentence:** Git is a content-addressed object database with movable names (references) pointing into it. Everything else is tooling.

If you understand this model, merge, rebase, reset and recovery become predictable.

## Four object types

```mermaid
flowchart LR
  TAG["tag v1.0.0<br/>tagger, message"] --> C2
  C2["commit<br/>author, message"] -->|parent| C1["commit"]
  C2 -->|tree| T["tree: root folder"]
  T -->|"pom.xml"| B1["blob"]
  T -->|"src"| T2["tree"]
  T2 -->|"App.java"| B2["blob"]
  C1 -->|tree| T0["tree"]
  T0 -->|"pom.xml (unchanged)"| B1
```

| Object | Contains | Does not contain |
|---|---|---|
| **blob** | File content | Name, date, permissions |
| **tree** | Names, modes, IDs of blobs and trees | History |
| **commit** | One tree, 0–n parents, author, committer, message | A diff |
| **tag** (annotated) | Target, tagger, message, optional signature | |

Consequences:

- **The ID is the hash of the content.** A changed character changes the blob, every tree above it, the commit and all its descendants. This makes history tamper-evident.
- **Objects are immutable.** `amend` and `rebase` never change commits. They create new ones and move a name.
- **A commit is a snapshot.** Diffs are calculated when you ask for them. Renames are not stored but detected by similarity.

## References

| Reference | Meaning |
|---|---|
| `refs/heads/main` | Branch: moves with each commit |
| `refs/remotes/origin/main` | Last known state of the server, updated by fetch and push |
| `refs/tags/v1.0.0` | Tag: should never move |
| `HEAD` | Usually points to a branch; "detached" if it points directly to a commit |
| `ORIG_HEAD` | Position before a reset, merge or rebase |
| `HEAD@{2}` | Reflog: where HEAD was two moves ago, local only |

| Notation | Meaning |
|---|---|
| `HEAD~2` | Two generations back, always along the first parent |
| `HEAD^2` | The **second parent** of a merge |
| `A..B` | Commits reachable from B but not from A |
| `A...B` in `log` | Commits on either side, but not on both |
| `A...B` in `diff` | From the merge base of both to B |

## Three areas

```mermaid
sequenceDiagram
  participant W as Working tree
  participant I as Index
  participant R as Local repository
  participant S as Remote
  W->>I: git add
  I->>R: git commit
  R->>S: git push
  S->>R: git fetch
  R->>W: git switch, git merge
  I->>W: git restore
  R->>I: git restore --staged
```

The **index** is a complete proposal for the next tree. During a conflict it holds up to three versions of a file: base, ours, theirs.

## Storage and garbage collection

New objects are written individually ("loose") and later combined into **packfiles**, which store similar objects as deltas. Two files speed up large repositories:

- **commit-graph**: precomputed parents and generation numbers, for fast `log` and `merge-base`
- **multi-pack-index and bitmaps**: fast object lookup and clone

`git gc` removes objects that no reference and no reflog entry reaches, once they are older than two weeks. Reflog entries themselves live 90 days, or 30 if unreachable. Practically everything you ever committed can be recovered during this time.

`git maintenance start` performs this upkeep in the background.

## What changes with Git 3.0

According to the project's *BreakingChanges* document, new repositories will by default use:

| Topic | Until now | Planned | What to check |
|---|---|---|---|
| Hash | SHA-1 | SHA-256 | Support in forge, JGit and CI tools |
| References | `files` | `reftable` | Tools that read `.git/refs` directly |
| First branch | `master` | `main` | Scripts with a fixed name |

As of December 2026 there is no release date. Existing repositories keep their format.

## Relevance for Java architects

- **JGit** is an independent implementation, used by Eclipse, Gerrit and many Maven and Gradle plugins. Test new formats (SHA-256, reftable, SSH signatures) with it before a rollout.
- **Large binaries** compress badly as deltas and stay in every full clone forever. Publish JARs to an artifact repository.
- Scripts should use plumbing commands (`rev-parse`, `for-each-ref`, `status --porcelain`), because their output is stable.

## Common mistakes

| Mistake | Correction |
|---|---|
| "A branch is a copy" | It is a pointer. Create branches freely. |
| "Deleting a file shrinks the repository" | Old versions remain in history |
| "A commit is a diff" | It is a snapshot; therefore cherry-pick creates a new commit |

**Practise:** [Lab 01](../labs/01-git-internals.md)

---

[Index](../README.md) · [Next](02-daily-workflow.md)
