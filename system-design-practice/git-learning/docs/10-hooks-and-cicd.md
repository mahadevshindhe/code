# 10. Automation: Hooks and CI/CD

> **In one sentence:** client hooks are a convenience, server rules are the law.

## Where to check what

```mermaid
flowchart LR
  A["pre-commit<br/>seconds"] --> B["commit-msg"] --> C["pre-push<br/>&lt; 1 min"] --> D["Pull request CI<br/>&lt; 10 min"] --> E["Merge queue"] --> F["Nightly<br/>hours"]
```

| Stage | Content | Can be skipped |
|---|---|---|
| `pre-commit` | Format, leftover conflict markers, secrets | Yes (`--no-verify`) |
| `commit-msg` | Message format, ticket number | Yes |
| `pre-push` | Fast unit tests | Yes |
| Server hook or ruleset | Protected branches, message, file size | **No** |
| Pull request CI | Build, tests, static analysis, dependencies | No, if required |
| Merge queue | Final combination | No |

Other hooks: `prepare-commit-msg`, `post-checkout`, `post-merge` (client); `pre-receive`, `update`, `post-receive` (server).

**Distribution:** folder `.githooks/` plus `git config core.hooksPath .githooks`. The configuration is not cloned, so each developer must run it once, for example through the build.

## Formatting without conflicts

Spotless can check only files that differ from `main`. This introduces a formatter gradually, without one gigantic commit:

```xml
<configuration>
  <ratchetFrom>origin/main</ratchetFrom>
  <java><googleJavaFormat/></java>
</configuration>
```

CI then needs `origin/main` and sufficient history.

## Example workflow

```yaml
name: build
on:
  pull_request:
  merge_group:            # tests the combination in the merge queue
  push:
    branches: [main]
    tags: ['v*']

permissions:
  contents: read          # minimal rights, extend per job

concurrency:
  group: ${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: ${{ github.event_name == 'pull_request' }}

jobs:
  verify:
    runs-on: ubuntu-latest
    steps:
      # In production, pin each action to a full commit SHA
      - uses: actions/checkout@v7
        with:
          fetch-depth: 0              # history for versions, Sonar and affected modules
          persist-credentials: false  # do not leave the token in .git/config
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 21
          cache: maven
      - run: ./mvnw -B verify
```

Mark `verify` as a **required check**, otherwise the workflow only informs.

## Build only affected modules

```mermaid
flowchart LR
  D["git diff --name-only<br/>origin/main...HEAD"] --> M["Files → modules"] --> G{"Parent POM or<br/>build config changed?"}
  G -->|yes| ALL["Build everything"]
  G -->|no| P["mvn -pl payments<br/>-am -amd verify"]
```

Alternatives: a Maven or Gradle **build cache** that recognises unchanged modules itself, which is usually more reliable than your own path rules. Run a complete build at least nightly.

## Shallow clones in CI

| Need | Setting |
|---|---|
| Compile and test only | `fetch-depth: 1` (default) |
| `git describe`, changelog, Spotless ratchet, SonarQube, affected modules | `fetch-depth: 0` |
| Large repository with history | `fetch-depth: 0` plus `filter: blob:none` |

## GitOps

Git is the source of the **desired state**, and a controller in the cluster creates it.

```mermaid
flowchart LR
  APP["App repository"] -->|"CI builds image"| REG[("Registry")]
  APP -->|"PR: new digest"| CFG["Configuration repository"]
  CFG -->|"Argo CD or Flux pulls"| K["Kubernetes"]
  REG --> K
```

- A rollback is a `git revert` in the configuration repository, without a new build.
- Separate the application and configuration repositories: different rights and rhythms, and no build loops.
- Secrets only encrypted (SOPS, Sealed Secrets) or as a reference to a vault.

**Practise:** [Lab 10](../labs/10-hooks-and-ci.md)

---

[Index](../README.md) · [Previous](09-repository-architecture.md) · [Next](11-security-and-governance.md)
