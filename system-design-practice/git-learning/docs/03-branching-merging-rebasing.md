# 3. Branching, Merging and Rebasing

> **In one sentence:** merge records what happened, rebase tells the story as if it had happened in order. Rewrite private history, never shared history.

## How a merge works

Git finds the **merge base**, the best common ancestor, and compares both tips with it:

| Base → ours | Base → theirs | Result |
|---|---|---|
| unchanged | changed | theirs |
| changed | unchanged | ours |
| same change | same change | the change |
| changed | changed differently | **conflict** |

The default strategy `ort` detects renames. Git compares text, not meaning: two compatible texts can form a broken Java program. Therefore CI must test the merge result.

## Comparison of integration methods

```mermaid
gitGraph
  commit id: "1"
  commit id: "2"
  branch feature
  commit id: "A"
  commit id: "B"
  checkout main
  commit id: "3"
  merge feature id: "merge commit"
```

```mermaid
flowchart LR
  subgraph S["Squash: one new commit"]
    s1((1)) --> s2((2)) --> s3((3)) --> sq(("A+B"))
  end
  subgraph R["Rebase: copies on top"]
    r1((1)) --> r2((2)) --> r3((3)) --> ra(("A'")) --> rb(("B'"))
  end
```

| | Merge commit | Squash | Rebase, then fast-forward |
|---|---|---|---|
| History | Complete, with branches | One commit per pull request | Linear, all commits |
| Undo a feature | `revert -m 1` of one commit | `revert` of one commit | Revert several commits |
| `bisect` | Use `--first-parent` | Simple but coarse | Precise if each commit builds |
| Requires | Nothing | Good PR title, small PRs | Discipline for each commit |
| Weakness | Confusing without `--first-parent` | Breaks stacked branches, loses detail | New IDs, signatures are lost |

**Recommendation:** squash for small, short-lived pull requests. Merge commits for release branches and larger features. Whichever you choose, enforce one method per repository.

## Rebase

A rebase copies your commits one by one onto a new base. The copies have new IDs.

> **Golden rule:** do not rebase commits on which others have based work.

| Task | Command |
|---|---|
| Update your branch | `git fetch && git rebase origin/main` |
| Tidy up before review | `git commit --fixup=<id>`, then `git rebase -i --autosquash origin/main` |
| Move part of a branch | `git rebase --onto <new-base> <old-base> <branch>` |
| Test each commit | `git rebase --exec "mvn -q verify" origin/main` |
| Move stacked branches | `git rebase --update-refs origin/main` |
| Compare with the old version | `git range-diff origin/main ORIG_HEAD HEAD` |
| Give up | `git rebase --abort` |

## Resolve conflicts

1. Get an overview: `git status`, and `git log --merge -p` for the commits responsible.
2. Look at the **base** (`zdiff3`). What did each side *intend*?
3. Combine both intentions. Do not simply pick a side.
4. Compile and test, then `git add` and `--continue`.

| | "ours" | "theirs" |
|---|---|---|
| **merge** | Current branch | Incoming branch |
| **rebase** | New base (such as `main`) | **Your** commit |

For `pom.xml` and lock files: do not merge a lock file by hand but regenerate it. After a POM conflict, run `mvn dependency:tree`.

### Fewer conflicts by design

Frequent conflicts are an architecture signal. Typical causes in Java projects:

- Branches live too long → integrate daily, use feature flags
- Central files such as `Constants.java` or a huge `application.yml` → split by domain
- Different formatters → Spotless with `ratchetFrom`, reformat once in a separate commit
- Sequential Flyway versions (`V42__`) → timestamps as versions

## Cherry-pick

It copies a single commit. It is suitable for backports (`-x` documents the origin), and unsuitable as a regular integration method, because the copies have no recorded relationship.

**Practise:** [Lab 03](../labs/03-branching-and-merging.md), [Lab 04](../labs/04-rebase-and-clean-history.md)

---

[Index](../README.md) · [Previous](02-daily-workflow.md) · [Next](04-remotes-and-collaboration.md)
