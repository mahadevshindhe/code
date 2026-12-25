# 6. Investigating History

> **In one sentence:** the history is a database about your system. It answers *when*, *why* and *who knows about it*.

## Which tool for which question?

| Question | Command |
|---|---|
| Which commit broke it? | `git bisect run <script>` |
| When was this text added or removed? | `git log -S'text'` |
| Which commits changed lines matching a pattern? | `git log -G'regex'` |
| How did this method develop? | `git log -L :method:File.java` |
| Who last changed the line, and why? | `git blame -w -C -C File.java`, then `git show` |
| What did this file look like in the release? | `git show v1.0.0:path/File.java` |
| What is new since the release? | `git log --oneline v1.0.0..` |
| In which releases is the commit? | `git tag --contains <id>` |
| What happened on `main`, per pull request? | `git log --first-parent --oneline` |
| Where did a merge lose something? | `git show --remerge-diff <merge>` |
| History of a deleted file? | `git log --all -- path/File.java` |

## Bisect

Binary search over the history: 1000 commits need about 10 tests.

```mermaid
flowchart LR
  A["known good"] --> B{"test the middle"}
  B -->|"exit 0"| C["continue in newer half"]
  B -->|"exit 1"| D["continue in older half"]
  B -->|"exit 125"| E["skip"]
  C & D & E --> B
  B --> F["first bad commit"]
```

Requirements: a reproducible test and commits that build. For flaky failures, run the test several times in the script. For bugs that appear only with certain data or configuration, keep the environment constant, otherwise you find a random commit.

## Readable logs

```ini
[alias]
    lg = log --graph --oneline --decorate --all
    recent = branch --sort=-committerdate --format='%(committerdate:relative)%09%(refname:short)'
    main-line = log --first-parent --format='%h %ad %s' --date=short
```

## Architecture analysis from history

| Signal | Query | Interpretation |
|---|---|---|
| **Hotspot** | Most frequently changed files | Frequent and complex: refactor here first |
| **Change coupling** | Files changed in the same commit | Coupling across modules: boundary questionable |
| **Knowledge distribution** | `git shortlog -sn -- <path>` | Only one author: risk if that person leaves |
| **Conway check** | Teams per module | Many teams in one module: ownership unclear |

```shell
git log --since="1 year ago" --format= --name-only -- '*.java' | sort | uniq -c | sort -rn | head -20
```

Squash merges and mass reformats distort these numbers. Use them to find questions, never to evaluate people.

## Additional information on commits

- **Trailers:** `Refs: PAY-1423`, `Co-authored-by: …`. Machine-readable: `git log --format='%h %(trailers:key=Refs,valueonly)'`
- **Notes:** `git notes add -m "Deployed 2026-12-01"` adds information without changing the ID. Notes need their own push of `refs/notes/*` and are not shown by all forges.

**Practise:** [Lab 07](../labs/07-history-investigation.md)

---

[Index](../README.md) · [Previous](05-undo-and-recovery.md) · [Next](07-branching-strategies.md)
