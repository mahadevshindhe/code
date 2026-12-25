# 7. Branching Strategies

> **In one sentence:** the strategy follows from how you release. As few long-lived branches as possible, as many as you must support.

## Three models

### Trunk-based development

```mermaid
gitGraph
  commit id: "a"
  branch short-1
  commit id: "b"
  checkout main
  merge short-1
  branch short-2
  commit id: "c"
  checkout main
  merge short-2 tag: "deployed"
  commit id: "d"
```

Branches live hours to two days. `main` can always be released. Unfinished work is hidden behind feature flags.

### GitHub Flow

As above, but the pull request is the central unit and is usually deployed immediately after the merge. It is the pragmatic variant for most web services.

### Git Flow

```mermaid
gitGraph
  commit id: "1.0" tag: "v1.0.0"
  branch develop
  commit id: "d1"
  branch feature/x
  commit id: "x1"
  checkout develop
  merge feature/x
  branch release/1.1
  commit id: "stabilise"
  checkout main
  merge release/1.1 tag: "v1.1.0"
  checkout develop
  merge release/1.1
  checkout main
  branch hotfix/1.1.1
  commit id: "fix"
  checkout main
  merge hotfix/1.1.1 tag: "v1.1.1"
  checkout develop
  merge hotfix/1.1.1
```

Two permanent branches and three kinds of temporary ones. Its author has recommended a simpler model for continuously delivered software since 2020.

## Comparison

| | Trunk-based | GitHub Flow | Git Flow |
|---|---|---|---|
| Release rhythm | Continuous | Continuous | Weeks to months |
| Versions in the field | 1 | 1 | Several |
| Branch lifetime | < 2 days | Days | Weeks |
| Test automation needed | Very high | High | Medium |
| Merge effort | Low | Low | High |
| Suitable for | SaaS, microservices | Web services | Installed products, regulated releases |

## Selection

```mermaid
flowchart TD
  A{"Several released versions<br/>to be supported?"}
  A -->|yes| B["Trunk + release branches<br/>fix on main, cherry-pick back"]
  A -->|no| C{"Reliable automated tests<br/>and feature flags?"}
  C -->|yes| D["Trunk-based"]
  C -->|no| E["GitHub Flow, and invest<br/>in tests"]
  B --> F{"Formal stabilisation phase<br/>with separate team?"}
  F -->|yes| G["Git Flow may be justified"]
```

**Default for Java microservices:** trunk plus short branches. Add `release/x.y` only when a version really needs maintenance.

## Environment branches are an anti-pattern

Branches `dev`, `test` and `prod` lead to different builds per environment, and nobody knows whether the tested state is the deployed one.

```mermaid
flowchart LR
  subgraph Good["Build once, promote the same artifact"]
    M["main"] --> I["image sha256:ab12…"] --> T["test"] --> P["production"]
  end
```

Keep the configuration per environment in **folders** (`envs/test`, `envs/prod`). This also applies to GitOps with Argo CD or Flux: a promotion is a pull request that changes the image digest.

## Feature flags

| Type | Lifetime | Example |
|---|---|---|
| Release | Days to weeks | New checkout |
| Operational | Long | Switch off recommendations under load |
| Permission | Permanent | Premium function |

Flags replace long branches but cost complexity. Give each release flag an owner and an expiry date.

## Example ADR

> **ADR-007: Trunk-based development for payment services**
>
> **Context:** 4 teams, 11 services, feature branches live 9 days on average, and each release needs two days of merging.
>
> **Decision:** `main` is the only permanent branch. Branches live for two days at most. Merge queue with full tests. Release flags for incomplete features.
>
> **Rejected:** Git Flow, since there is only one version in production and the `develop` branch delays feedback.
>
> **Consequences:** + faster feedback, + smaller reviews. − Flags need maintenance, − the test suite must run in under 10 minutes; the investment is planned for Q1.
>
> **Measured by:** branch lifetime, lead time, change failure rate.

**Practise:** [Lab 08](../labs/08-releases-and-hotfixes.md)

---

[Index](../README.md) · [Previous](06-history-investigation.md) · [Next](08-releases-and-versioning.md)
