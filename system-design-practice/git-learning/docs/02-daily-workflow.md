# 2. Daily Workflow

> **In one sentence:** a commit is a message to a future reader. One idea, buildable, with the reason in the text.

## File states

```mermaid
stateDiagram-v2
  [*] --> Untracked: create file
  Untracked --> Staged: git add
  Staged --> Unmodified: git commit
  Unmodified --> Modified: edit
  Modified --> Staged: git add
  Modified --> Unmodified: git restore
  Staged --> Modified: git restore --staged
  Unmodified --> Untracked: git rm --cached
```

| Command | Compares |
|---|---|
| `git diff` | Working tree ↔ index |
| `git diff --staged` | Index ↔ last commit |
| `git diff HEAD` | Working tree ↔ last commit |

## Recommended configuration

Levels: `--system` < `--global` (user) < `--local` (repository). The more specific one wins. `git config list --show-origin` shows where a value comes from.

```ini
[init]
    defaultBranch = main
[pull]
    rebase = true
[rebase]
    autoSquash = true
    updateRefs = true
[merge]
    conflictStyle = zdiff3
[rerere]
    enabled = true
[push]
    autoSetupRemote = true
    useForceIfIncludes = true
[fetch]
    prune = true
[diff]
    algorithm = histogram
    colorMoved = default
[includeIf "gitdir:~/work/"]
    path = ~/.gitconfig-work
```

`includeIf` prevents commits to company repositories with a private email address.

## `.gitignore` for Java

```gitignore
target/
build/
.gradle/
*.class
*.log
hs_err_pid*.log
.env
.idea/
*.iml
.classpath
.project
.settings/

# required by the wrappers
!.mvn/wrapper/maven-wrapper.jar
!gradle/wrapper/gradle-wrapper.jar
```

- It affects only **untracked** files. For tracked files, first run `git rm --cached`.
- Diagnosis: `git check-ignore -v <file>`.
- **Do commit:** `mvnw`, `gradlew`, their configuration, Flyway or Liquibase scripts and lock files.

## `.gitattributes` for Java

```gitattributes
* text=auto eol=lf
*.java text diff=java
*.cmd  text eol=crlf
*.bat  text eol=crlf
*.jar  binary
*.p12  binary
```

| Problem | Cause and solution |
|---|---|
| `mvnw: bad interpreter` in Docker or CI | CRLF in a shell script; use `eol=lf` |
| Whole file appears changed | Mixed line endings; add the file, then run `git add --renormalize .` once |
| `mvnw: Permission denied` | Executable bit missing: `git update-index --chmod=+x mvnw` |
| `Order.java` and `order.java` collide | Windows and macOS ignore case; rename with `git mv` in two steps |
| `Filename too long` on Windows | `git config --global core.longpaths true` |

## Good commits

- **Atomic:** one logical change. `git add -p` separates mixed work.
- **Buildable:** every commit compiles, otherwise `bisect` and rollback suffer.
- **Refactoring separate from behaviour:** the reviewer can skim one and must study the other.
- **Rename separate from change:** this keeps `git log --follow` working.

```text
fix(payment): round VAT per line item

The ledger rounds every line, but we rounded the total. The difference
of up to 0.02 EUR blocked the monthly reconciliation.

Refs: PAY-1423
```

The subject says **what**, in the imperative and with about 50 characters. The body says **why**. The diff already shows how.

## Interruptions

| Situation | Tool |
|---|---|
| Minutes | `git stash push -u -m "text"` |
| Hours or days | Commit on a branch, tidy up later |
| Parallel work, long builds | `git worktree add ../hotfix` |

**Practise:** [Lab 02](../labs/02-daily-workflow.md)

---

[Index](../README.md) · [Previous](01-git-internals.md) · [Next](03-branching-merging-rebasing.md)
