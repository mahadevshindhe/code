# Git Learning for Java Solution Architects

Git from the object database to enterprise governance: 11 concept documents with diagrams, and 12 labs you run on your own computer. Examples use Java, Maven, Spring Boot and GitHub Actions.

**Every lab command is executable and tested.** `labs/verify.sh` runs all labs from start to finish.

```mermaid
flowchart LR
  A["Foundation<br/>1–2"] --> B["Integration<br/>3–4"] --> C["Safety and analysis<br/>5–6"] --> D["Delivery<br/>7–8"] --> E["Architecture<br/>9–11"] --> F["Capstone<br/>Lab 12"]
```

## Learning path

| # | Concept | Lab | Lab time |
|---|---|---|---|
| 1 | [Git internals](docs/01-git-internals.md) | [01 Build a commit by hand](labs/01-git-internals.md) | 40 min |
| 2 | [Daily workflow](docs/02-daily-workflow.md) | [02 Clean commits in a Java project](labs/02-daily-workflow.md) | 40 min |
| 3 | [Branching, merging and rebasing](docs/03-branching-merging-rebasing.md) | [03 Merges and conflicts](labs/03-branching-and-merging.md)<br/>[04 Rebase and clean history](labs/04-rebase-and-clean-history.md) | 95 min |
| 4 | [Remotes and collaboration](docs/04-remotes-and-collaboration.md) | [05 Two developers, one server](labs/05-remotes-and-collaboration.md) | 45 min |
| 5 | [Undo and recovery](docs/05-undo-and-recovery.md) | [06 Recover lost work](labs/06-undo-and-recovery.md) | 45 min |
| 6 | [Investigating history](docs/06-history-investigation.md) | [07 Find a bug with bisect](labs/07-history-investigation.md) | 40 min |
| 7 | [Branching strategies](docs/07-branching-strategies.md) | [08 Releases and hotfixes](labs/08-releases-and-hotfixes.md) | 40 min |
| 8 | [Releases and versioning](docs/08-releases-and-versioning.md) | Lab 08 as well | |
| 9 | [Repository architecture](docs/09-repository-architecture.md) | [09 Submodules, sparse, worktree, LFS](labs/09-large-repositories.md) | 60 min |
| 10 | [Hooks and CI/CD](docs/10-hooks-and-cicd.md) | [10 Enforce rules](labs/10-hooks-and-ci.md) | 45 min |
| 11 | [Security and governance](docs/11-security-and-governance.md) | [11 Signing and leaked secrets](labs/11-security.md) | 45 min |
| | **Everything together** | [12 Capstone: extract a service](labs/12-capstone-extract-a-service.md) | 90 min |

**Reference:** [Cheat sheet](docs/cheat-sheet.md) · [Interview questions and scenarios](docs/interview-and-scenarios.md)

**Little time?** Documents 1, 3, 7 and 9, plus Labs 03, 06 and 12.

## Running the labs

**You need** Git 2.46 or newer, a JDK 17 or newer (Labs 03, 04, 07), and Bash. On Windows, use **Git Bash**, not PowerShell. `git-lfs` is optional.

From this folder:

```shell
source labs/setup.sh 01
```

This creates an empty sandbox in `~/git-labs/` and enters it. Then follow the lab step by step, in the same terminal.

- **Your own Git configuration is not touched.** The setup redirects it for this terminal only. Open a new terminal for normal work.
- `check "…"` lines print `PASS` or `FAIL`, so you see immediately whether a step worked.
- Start again at any time: open a new terminal and run the setup again. Old sandboxes remain until you delete `~/git-labs/`.

Test all labs, or only some:

```shell
labs/verify.sh
labs/verify.sh 03 07
```

## Notes

- "Meridian Pay" and all examples are fictional. The secrets in Labs 10 and 11 are fake.
- Rules and CI are described using GitHub as an example. GitLab and Bitbucket offer equivalents under other names.
