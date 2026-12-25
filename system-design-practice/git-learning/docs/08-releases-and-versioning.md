# 8. Releases and Versioning

> **In one sentence:** every running artifact must be traceable to exactly one commit, and every version number may be used only once.

## Tags

| | Lightweight | Annotated |
|---|---|---|
| Command | `git tag v1` | `git tag -a v1 -m "…"` |
| Own object with date and author | No | Yes |
| Can be signed | No | Yes (`-s`) |
| Considered by `git describe` | Only with `--tags` | Yes |
| Use | Private markers | **Releases** |

Protect `v*` on the forge. A moved tag means two people build different software under the same version.

## Semantic Versioning

| Change | Example | Version |
|---|---|---|
| Incompatible | Remove an endpoint | **2**.0.0 |
| New, compatible | Optional field | 1.**5**.0 |
| Correction | Fix rounding | 1.4.**3** |

SemVer makes sense for **contracts**: libraries, APIs, events. For a continuously deployed service, a build number or commit hash is sufficient. The API version is independent of it.

Conventional Commits (`feat:`, `fix:`, `feat!:`) let tools derive version and changelog.

## Versions in Maven

| Approach | Advantage | Disadvantage |
|---|---|---|
| `maven-release-plugin` | Familiar | Two extra commits per release, builds twice |
| **CI-friendly** `${revision}` | No version commits | Needs `flatten-maven-plugin` for libraries (Maven 3) |
| Version from the tag (JGitVer, jgit-based extensions) | One source of truth | Extension; needs full history in CI |

```xml
<version>${revision}</version>
<properties>
  <revision>0-SNAPSHOT</revision>
</properties>
```

```shell
./mvnw -B deploy -Drevision="${GITHUB_REF_NAME#v}"   # tag v1.4.2 → version 1.4.2
```

## Traceability

```mermaid
flowchart LR
  C["Commit 4f2a…"] --> T["Tag v1.4.2"] --> J["JAR with git.properties"] --> I["Image, label revision=4f2a…"] --> D["Deployment"]
  D -.->|"/actuator/info"| C
```

```xml
<plugin>
  <groupId>io.github.git-commit-id</groupId>
  <artifactId>git-commit-id-maven-plugin</artifactId>
  <executions><execution><goals><goal>revision</goal></goals></execution></executions>
  <configuration>
    <generateGitPropertiesFile>true</generateGitPropertiesFile>
    <includeOnlyProperties>
      <property>^git.commit.id.*$</property>
      <property>^git.branch$</property>
    </includeOnlyProperties>
  </configuration>
</plugin>
```

`spring-boot-starter-parent` manages the plugin version. Spring Boot shows branch, commit ID and time under `/actuator/info` if the endpoint is exposed. Restrict the properties, because by default the file also contains email addresses and the remote URL.

For **reproducible builds**, set `project.build.outputTimestamp`, ideally to the commit time (`git log -1 --format=%cI`).

## Hotfix

```mermaid
sequenceDiagram
  participant M as main
  participant R as release/1.4
  participant P as Production
  M->>M: fix with test
  M->>R: cherry-pick -x
  R->>R: tag v1.4.3
  R->>P: deploy
  Note over M,R: Fix on main first, then nothing gets lost
```

If the code on `main` has changed so much that the fix no longer fits, fix on the release branch and create a task for `main` **at the same time**.

`git cherry -v release/1.4 main` shows which commits are missing in the release branch.

**Practise:** [Lab 08](../labs/08-releases-and-hotfixes.md)

---

[Index](../README.md) · [Previous](07-branching-strategies.md) · [Next](09-repository-architecture.md)
