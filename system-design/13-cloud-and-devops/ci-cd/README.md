# CI/CD

> Status: DONE. Notes only, no runnable code.

## 1. Concept

| Term | Meaning |
|---|---|
| **Continuous integration** | Everyone merges small changes daily, and each is built and tested |
| **Continuous delivery** | Each successful build *could* go to production at the push of a button |
| **Continuous deployment** | It *does* go there, without a button |

```mermaid
flowchart LR
    C["Commit"] --> F["Fast checks<br/>compile, unit tests"] --> I["Integration tests<br/>Testcontainers"] --> B["Build image<br/>SBOM, signature"] --> S["Staging<br/>smoke test"] --> P["Production<br/>gradually"]
    F -.->|"red in minutes"| C
    P -.->|"SLO violated"| R["Roll back"]
```

Two principles carry the rest: **find errors as early and as cheaply as possible**, and **build the artifact once**.

## 2. Why It Matters for an Architect

- **Architecture decides whether teams can release independently.** If five services must go out together, the best pipeline does not help.
- **Lead time is the speed of learning**, and also of security fixes.
- **The pipeline is production.** It holds the most powerful access rights in the company.
- **It enforces decisions:** architecture rules, licences and security are checked with each commit.

## 3. A Pipeline for a Spring Boot Service

```yaml
name: orders
on:
  pull_request:
  push:
    branches: [main]

permissions:
  contents: read                         # everything else must be granted per job

concurrency:
  group: orders-${{ github.ref }}
  cancel-in-progress: ${{ github.event_name == 'pull_request' }}

jobs:
  verify:
    runs-on: ubuntu-latest
    timeout-minutes: 15
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
        with:
          distribution: temurin
          java-version: "25"
          cache: maven
      - run: ./mvnw -B verify              # unit, integration and architecture tests

  image:
    if: github.event_name == 'push'
    needs: verify
    runs-on: ubuntu-latest
    timeout-minutes: 15
    permissions:
      contents: read
      packages: write
      id-token: write                      # needed for signed provenance and cloud login without keys
    outputs:
      digest: ${{ steps.build.outputs.digest }}
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
      - uses: docker/setup-buildx-action@f87e5991a6d7451dcb8d9637bfbc97413f497069 # v4.4.1
      - uses: docker/login-action@8aa5831fb8d48d8f76594c7ddde61ae58019f550 # v4.8.0
        with:
          registry: ghcr.io
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}
      - id: build
        uses: docker/build-push-action@c3c9e263c25d99ce0380d002d59b67737d91b0dc # v7.4.0
        with:
          push: true
          tags: ghcr.io/example/orders:${{ github.sha }}
          sbom: true
          provenance: mode=max
          cache-from: type=gha
          cache-to: type=gha,mode=max
```

| Detail | Reason |
|---|---|
| Actions pinned to a commit hash | A tag can be moved. In March 2025 the widely used `tj-actions/changed-files` was compromised exactly this way, and secrets appeared in build logs |
| `permissions: contents: read` | A compromised step can do little |
| Image only on `push` to `main` | Code from pull requests never gets publishing rights |
| Tag is the commit hash | You always know which source is running |
| `digest` as output | Later stages deploy precisely this image |
| `timeout-minutes` | Hanging jobs do not block for six hours |

The hashes were current when this was written. Let Renovate or Dependabot update them.

## 4. Build Once, Deploy Many Times

```mermaid
flowchart LR
    subgraph Wrong["Wrong"]
        W1["Build for staging"] --> W2["Test"]
        W3["Build for production"] --> W4["Never tested"]
    end
    subgraph Right["Right"]
        R1["Build once"] --> R2["Digest abc"] --> R3["Staging<br/>+ configuration"] --> R4["Production<br/>+ configuration"]
    end
```

Two builds of the same commit can differ, for example because of a new base image. So configuration belongs outside; see [Centralized Configuration](../../09-microservices-patterns/centralized-configuration).

## 5. Scenario: From 50 to 10 Minutes

With 50 minutes, developers collect changes into large packages, and large packages fail more often.

| Step | Before | Measure | After |
|---|---|---|---|
| Download dependencies | 5 min | Cache | 0.5 min |
| Unit tests | 6 min | Run in parallel | 2 min |
| Integration tests | 18 min | Share the Spring context and containers, split into 3 jobs | 5 min |
| End-to-end tests | 15 min | Keep 10 important ones, others as contract tests | after staging |
| Image and scan | 6 min | Layer cache, scan in parallel | 2 min |
| **Total** | **50 min** | | **about 10 min** |

These numbers are an example; measure first. Frequent causes in Spring projects: each `@MockitoBean` combination and each `@DirtiesContext` starts a **new application context**.

```mermaid
flowchart TB
    E["Few end-to-end tests<br/>slow, fragile"] --> C["Contract tests<br/>between services"] --> I["Integration tests<br/>database, broker"] --> U["Many unit tests<br/>milliseconds"]
```

**Flaky tests** are worse than missing ones, because people learn to ignore red. Move them out of the way immediately, with an owner and a deadline.

## 6. Scenario: Testing Services Without Starting All of Them

An environment with all 40 services is always half broken. **Contract tests** check the interface only:

```mermaid
sequenceDiagram
    participant C as Consumer: Orders
    participant B as Contract store
    participant P as Provider: Pricing
    C->>C: test against a stub, writes the contract
    C->>B: publish the contract
    P->>B: fetch all consumers' contracts
    P->>P: verify against the real service
    P->>B: result
    Note over C,P: before deployment: is this version<br/>compatible with what runs in production?
```

Tools: Pact, Spring Cloud Contract. For OpenAPI and Protobuf there are also automatic compatibility checks in CI.

> **Code:** [`SchemaDiff`](../../02-networking-and-apis/api-versioning/src/main/java/com/sysdesign/versioning/compat/SchemaDiff.java) finds breaking changes between two schemas, a check that fits well into a pipeline.

## 7. Push or GitOps

```mermaid
flowchart LR
    subgraph Push
        CI1["CI"] -->|"has cluster rights"| K1["Cluster"]
    end
    subgraph GitOps
        CI2["CI"] -->|"changes the digest"| G["Git repository"]
        A["Controller in the cluster"] -->|"pulls"| G
        A --> K2["Cluster"]
    end
```

| | Push | GitOps (Argo CD, Flux) |
|---|---|---|
| Production rights | In the CI system | Only inside the cluster |
| Manual changes | Unnoticed | Detected, and reverted if wanted |
| Rollback | Run the pipeline again | `git revert` |
| Audit | CI logs | Git history |
| Effort | Low | Additional component and repository |

With several clusters or audit duties, GitOps is worth the effort.

## 8. Protecting the Pipeline

| Risk | Measure |
|---|---|
| Permanent cloud keys in CI | **OIDC federation:** short-lived rights per run |
| Compromised action or plugin | Pin to hash, small permissions |
| Pull requests from outside | No secrets, no own runners |
| Manipulated image | Signature and provenance, verified at deployment |
| One person releases alone | Review, protected branches and environments |
| Vulnerable dependency | Scan, SBOM; see [OWASP Top 10](../../11-security/owasp-top-10#6-scenario-a03-the-dependency-you-did-not-choose) |

## 9. Architecture Rules as Tests

```java
@AnalyzeClasses(packages = "com.example.orders", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {
    @ArchTest
    static final ArchRule domainIsIndependent = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..adapter..", "org.springframework..");
}
```

Such **fitness functions** (here with ArchUnit) keep a decision alive after the workshop. Others: maximum image size, p99 in a short load test, no new critical vulnerabilities.

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Trunk-based vs long branches | Small merges; needs feature flags and discipline | Feeling of safety; painful integration |
| Continuous deployment vs manual approval | Fast, small steps; needs good tests and monitoring | Control; changes accumulate |
| Monorepo vs one repository per service | Common changes, one standard; needs selective builds | Independence; differing standards |
| Hosted vs own runners | No maintenance; costs, network access | Fast, internal access; security is your job |
| Strict vs lenient quality gate | Quality; can block emergencies | Speed. Define an emergency path that is recorded |

## 11. Anti-patterns

- **A new build for each environment.**
- **Release trains for independent services.**
- **Tests skipped "just this once".**
- **A coverage target as a goal.** It leads to tests without assertions.
- **Knowledge in the CI system's web interface** instead of in Git.
- **Pipelines copied 40 times.** Use shared, versioned templates.
- **Approval by a committee that does not see the change.**
- **Deployment without automatic verification afterwards.**

## 12. Java Toolkit

| Need | Tool |
|---|---|
| Reproducible builds | Maven or Gradle wrapper, `project.build.outputTimestamp`, dependency locking |
| Fast tests | JUnit parallel execution, Spring context cache, reusable containers |
| Real dependencies | Testcontainers with `@ServiceConnection` |
| Contracts | Pact, Spring Cloud Contract |
| Architecture | ArchUnit, Spring Modulith `verify()` |
| Quality | SpotBugs, Error Prone, SonarQube |
| Dependencies | Renovate, Dependabot |

## 13. Design Checklist

- [ ] First feedback after at most 10 minutes
- [ ] The artifact is built once and identified by digest
- [ ] Each service can be released alone
- [ ] No permanent cloud credentials in CI
- [ ] Third-party actions and plugins are pinned
- [ ] Pull requests from outside get no secrets
- [ ] Database migrations run in the pipeline in a controlled way
- [ ] After each deployment, SLO metrics are checked automatically
- [ ] Rollback takes minutes and has been practised
- [ ] Flaky tests are measured and removed
- [ ] DORA metrics are visible and used for improvement, not for ranking people

---

## 14. Interview Questions

1. **Continuous delivery vs continuous deployment?**
   With delivery each build is ready for production and a person decides. With deployment it goes there automatically.

2. **Why build only once?**
   Because otherwise something other than the tested artifact runs in production.

3. **The pipeline takes an hour. What do you do?**
   Measure per step, cache, run in parallel, repair the test pyramid, and move slow tests behind the first feedback.

4. **What are contract tests for?**
   They prove that two services fit together without starting both, and replace most end-to-end tests.

5. **What does GitOps add?**
   Git as the only source, deviation is detected, rollback by revert, and no cluster rights in the CI system.

6. **How do you secure the supply chain?**
   Pinned dependencies and actions, minimal rights, short-lived credentials, SBOM, signature, and verification at deployment.

7. **How do you handle flaky tests?**
   Detect them statistically, isolate them at once, repair or delete by a deadline. Repeating until green hides real errors.

8. **How do you give 40 teams a good pipeline?**
   Versioned templates with sensible defaults, a few mandatory checks, and freedom for the rest. Operate it as a product.

---

## 15. References

- Jez Humble and David Farley, *Continuous Delivery* (2010)
- Nicole Forsgren, Jez Humble and Gene Kim, *Accelerate* (2018); yearly DORA reports (dora.dev)
- Neal Ford, Rebecca Parsons and Patrick Kua, *Building Evolutionary Architectures* (2nd ed.)
- GitHub documentation, *Security hardening for GitHub Actions*
- OpenGitOps principles (opengitops.dev)
- SLSA (slsa.dev); Pact (docs.pact.io); ArchUnit (archunit.org)
