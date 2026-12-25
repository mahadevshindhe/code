# 5. Undo and Recovery

> **In one sentence:** ask first whether others already have the commit. If yes, add a correction. If no, rewrite.

## Decision tree

```mermaid
flowchart TD
  Q1{"Already committed?"}
  Q1 -->|no| Q2{"Staged?"}
  Q2 -->|yes| A1["git restore --staged FILE"]
  Q2 -->|no| A2["git restore FILE<br/>⚠ no recovery"]
  Q1 -->|yes| Q3{"Pushed to a<br/>shared branch?"}
  Q3 -->|yes| A3["git revert ID"]
  Q3 -->|no| Q4{"Only the last commit?"}
  Q4 -->|yes| A4["git commit --amend"]
  Q4 -->|no| A5["git rebase -i<br/>or git reset"]
```

## Commands with similar names

| Command | Changes | History |
|---|---|---|
| `git restore` | Files | untouched |
| `git switch` | Current branch | untouched |
| `git reset` | Branch position, optionally index and files | **moved back** |
| `git revert` | Creates an opposite commit | extended |
| `git checkout` | Old combination of `switch` and `restore` | – |

| `git reset` | Branch | Index | Files | Use |
|---|---|---|---|---|
| `--soft` | ✔ | – | – | Combine commits |
| `--mixed` | ✔ | ✔ | – | Commit again in other portions |
| `--hard` | ✔ | ✔ | ✔ | Discard everything |
| `--keep` | ✔ | ✔ | ✔, but refuses if local edits would be lost | Safer than `--hard` |

## Recovery

```mermaid
flowchart LR
  L["Work is lost"] --> R["git reflog"] -->|found| B["git branch rescue ID"]
  R -->|"not found"| F["git fsck --unreachable --no-reflogs"] -->|found| B
  F -->|"not found"| O["Other clones, CI workspace,<br/>IDE local history"]
```

| Lost | Recoverable? | How |
|---|---|---|
| Commit after `reset --hard`, `rebase`, `amend` | Yes | `git reflog` |
| Deleted branch | Yes | Reflog of HEAD |
| Dropped stash | Usually | `git fsck` |
| Staged, never committed | Content only | `git fsck --lost-found` (blobs without names) |
| Never staged | **No** | IDE local history (IntelliJ, VS Code) |
| Overwritten by someone's force push | Usually | Their or your clone, forge event log |

After an accident: do not run `git gc`, do not delete the clone, and first create a copy of the folder.

## Reverting a merge

`git revert -m 1 <merge>` keeps the first parent (the target branch). Git still regards the branch as merged. To integrate it again later, first **revert the revert**, then merge the correction. [Lab 06](../labs/06-undo-and-recovery.md) shows how code otherwise disappears silently.

## Undo in production

Git is not the first tool in an incident:

| Order | Measure | Typical duration |
|---|---|---|
| 1 | Switch off the feature flag | Seconds |
| 2 | Redeploy the previous artifact | Minutes |
| 3 | `git revert`, build, deploy | One pipeline run |
| 4 | Fix forward | Unknown |

Options 2 and 3 require that the **old code works with the new database schema**. Use expand-and-contract migrations: first add, then switch, remove only in a later release. A `git revert` never undoes a Flyway migration that has already run. Do not delete the script; write a new one.

**Practise:** [Lab 06](../labs/06-undo-and-recovery.md)

---

[Index](../README.md) · [Previous](04-remotes-and-collaboration.md) · [Next](06-history-investigation.md)
