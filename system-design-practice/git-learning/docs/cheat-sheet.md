# Cheat Sheet

⚠ = can destroy uncommitted work or rewrite history

## Every day

| Task | Command |
|---|---|
| Short status | `git status -sb` |
| Stage in portions | `git add -p` |
| Check before commit | `git diff --staged` |
| New branch | `git switch -c feature/x` |
| Previous branch | `git switch -` |
| Update | `git pull --rebase` |
| First push | `git push -u origin HEAD` |
| Graph | `git log --oneline --graph --all` |

## Correct

| Task | Command |
|---|---|
| Unstage | `git restore --staged F` |
| Discard edits ⚠ | `git restore F` |
| Amend the last commit ⚠ | `git commit --amend` |
| Undo a commit, keep changes | `git reset --soft HEAD~1` |
| Undo a shared commit | `git revert ID` |
| Undo a merge | `git revert -m 1 ID` |
| Back to the server state ⚠ | `git reset --hard origin/main` |
| Delete untracked files ⚠ | `git clean -n`, then `git clean -fd` |
| Find lost work | `git reflog` |

## Integrate

| Task | Command |
|---|---|
| Merge with merge commit | `git merge --no-ff B` |
| Rebase ⚠ | `git rebase origin/main` |
| Tidy up ⚠ | `git rebase -i --autosquash origin/main` |
| Move a stacked branch ⚠ | `git rebase --onto main OLD B` |
| Cancel | `git merge --abort`, `git rebase --abort` |
| Backport | `git cherry-pick -x ID` |
| Safe force push ⚠ | `git push --force-with-lease --force-if-includes` |

## Investigate

| Task | Command |
|---|---|
| Find the faulty commit | `git bisect run ./check.sh` |
| When was this text added? | `git log -S'text'` |
| History of a method | `git log -L :method:F.java` |
| Blame without whitespace | `git blame -w -C F` |
| What does the PR change? | `git diff main...B` |
| File from a release | `git show v1.0:F` |
| Which rule ignores this? | `git check-ignore -v F` |
| Where is this setting from? | `git config list --show-origin` |

## Release and scale

| Task | Command |
|---|---|
| Release tag | `git tag -a v1.0.0 -m "…"`, then `git push origin v1.0.0` |
| Position relative to tag | `git describe --tags` |
| Missing backports | `git cherry -v release/1.0 main` |
| Second working folder | `git worktree add ../hotfix main` |
| Lean clone | `git clone --filter=blob:none --sparse URL` |
| Background maintenance | `git maintenance start` |

## Diagnosis

| Message | Meaning and solution |
|---|---|
| `non-fast-forward` | The server is ahead: `git pull --rebase` |
| `detached HEAD` | You are not on a branch: `git switch -c x` keeps the work |
| `refusing to merge unrelated histories` | Wrong remote, or deliberate combination |
| `Need to specify how to reconcile divergent branches` | Set `pull.rebase` |
| `dubious ownership` | Folder belongs to another user (common in containers): `safe.directory` only for this path |
| `index.lock exists` | Another Git process is running, or one crashed. Check first, then delete the file |
| Slow or strange | `GIT_TRACE=1 git …`, `GIT_TRACE2_PERF=1 git …` |

---

[Index](../README.md)
