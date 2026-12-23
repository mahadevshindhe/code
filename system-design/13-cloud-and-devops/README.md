# Module 13 – Cloud and DevOps

How a Java service gets from a commit to production and stays there: packaging it (Docker), running it (Kubernetes), building and checking it automatically (CI/CD), describing its environment (infrastructure as code), releasing it safely (deployment strategies), and surviving the loss of a data centre or region (multi-region and disaster recovery).

This module is **notes only**: each topic has a `README.md` with the concept, Mermaid diagrams, worked scenarios, trade-offs, anti-patterns, short configuration and Java snippets, a design checklist and interview questions. There is no Maven build here, but the topics link to runnable code in earlier modules. GitHub, GitLab and IntelliJ render the Mermaid diagrams directly.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [Docker](docker) | Build small, layered, non-root images for Spring Boot |
| 2 | [Kubernetes](kubernetes) | Set resources, probes, spreading and autoscaling for the JVM |
| 3 | [CI/CD](ci-cd) | Design a quick, trustworthy pipeline that builds once |
| 4 | [Infrastructure as Code](infrastructure-as-code) | Structure, test and review Terraform; handle state and drift |
| 5 | [Deployment Strategies](deployment-strategies) | Choose rolling, blue-green, canary or flags; keep releases reversible |
| 6 | [Multi-Region and Disaster Recovery](multi-region-and-disaster-recovery) | Turn RPO and RTO into an architecture, and prove it works |

**Suggested order:** 1 → 2 → 3 → 5 → 4 → 6.

## From commit to production

```mermaid
flowchart LR
    DEV["Commit"] --> CI["CI<br/>test, scan"] --> IMG["Image<br/>one digest, signed"] --> REG[("Registry")]
    REG --> STG["Staging"] --> CAN["Production<br/>canary 5 %"] --> ALL["Production<br/>100 %"]
    GIT["Git: desired state"] --> GO["GitOps controller"] --> STG
    GO --> CAN
    IAC["Terraform"] -.->|"network, cluster,<br/>database"| STG
    IAC -.-> CAN
    OBS["SLO metrics"] -->|"continue or<br/>roll back"| CAN
```

The **same image** passes through all stages. Only configuration differs.

## Which topic for which question?

| Question | Start with |
|---|---|
| Every build uploads 200 MB | [Image layers](docker#4-scenario-layers-that-save-time) |
| Pods are killed or slow under load | [Resources for the JVM](kubernetes#4-scenario-cpu-and-memory-for-a-jvm) |
| The pipeline takes 50 minutes | [A slow pipeline](ci-cd#5-scenario-from-50-to-10-minutes) |
| Someone changed production by hand | [Drift](infrastructure-as-code#5-scenario-drift) |
| How do we release a breaking database change? | [Expand and contract](deployment-strategies#7-scenario-the-database-must-serve-two-versions) |
| Do we need a second region? | [Choosing a strategy](multi-region-and-disaster-recovery#4-choosing-a-strategy) |

## The four delivery metrics (DORA)

| Metric | Question |
|---|---|
| Deployment frequency | How often do we release? |
| Lead time for changes | How long from commit to production? |
| Change failure rate | How many releases cause problems? |
| Recovery time | How quickly do we recover? |

Speed and stability support each other: small releases are easier to understand, test and undo. DORA's yearly research finds this again and again.

Four rules hold throughout: **build once, deploy the same artifact everywhere**, **everything is in Git**, **every change can be reversed**, and **a recovery that was never practised does not exist**.

## How the examples were checked

| Example | Check |
|---|---|
| Kubernetes manifests | `kubeconform -strict` against the 1.35 schemas |
| GitHub Actions workflow | `actionlint` |
| Dockerfile | `hadolint`. The image itself was **not** built |
| Terraform | `terraform validate` and `terraform test` with a mocked provider (1.9). Nothing was created in a cloud |
| Layers and start-up times | Measured with a small Spring Boot 4.2.0 application on Java 25 |

Prices and service limits change, so the notes give proportions rather than amounts.

## Related modules

- [Spring Boot Production Readiness](../10-java-platform-at-scale/spring-boot-production-readiness) and [JVM Internals](../10-java-platform-at-scale/jvm-internals-and-gc): what the platform needs from the service
- [Secrets Management](../11-security/secrets-management) and [Zero Trust](../11-security/zero-trust): credentials and network rules
- [SLOs and Alerting](../12-observability/slo-sli-and-alerting): when to stop a release
- [Availability and Reliability](../01-fundamentals/availability-and-reliability) and [Replication](../05-databases/replication): the theory behind failover
