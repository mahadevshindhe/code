# Strangler Fig Migration

> Status: DONE. Notes only, no runnable code.

## 1. Concept

The **strangler fig** pattern replaces a legacy system **piece by piece** while it keeps running. A routing layer sits in front. For each capability you build a replacement, move traffic to it, and remove the old code. In the end nothing is left of the old system.

Martin Fowler named it after a fig that grows around a host tree until it can stand on its own.

```mermaid
flowchart LR
    subgraph S1["1. Start"]
        direction TB
        P1["Proxy"] --> M1["Monolith<br/>100 %"]
    end
    subgraph S2["2. Coexist"]
        direction TB
        P2["Proxy"] --> M2["Monolith<br/>60 %"]
        P2 --> N2["New services<br/>40 %"]
    end
    subgraph S3["3. Finish"]
        direction TB
        P3["Proxy"] --> N3["New services<br/>100 %"]
    end
    S1 ==> S2 ==> S3
```

Each capability goes through the same loop:

```mermaid
flowchart LR
    A["Identify<br/>a seam"] --> B["Build the<br/>replacement"] --> C["Coexist:<br/>shift traffic"] --> D["Eliminate<br/>old code and data"]
    D -->|"next capability"| A
```

### Compared with a big-bang rewrite

| | Big-bang rewrite | Strangler fig |
|---|---|---|
| First value | At the end | After the first slice |
| Risk | All at once | Small, per slice |
| Rollback | Very difficult | Change the route back |
| Business features meanwhile | Often frozen | Continue |
| Can stop halfway? | No, the work is lost | Yes, with value delivered |
| Main cost | Chasing a moving target | Running two systems for a time |

The destination does not have to be microservices. The pattern works equally well for moving to a [modular monolith](../../08-architecture-styles/monolith-and-modular-monolith), a new platform or a purchased product.

## 2. Why It Matters for an Architect

- **It turns one large risk into many small ones** that can each be measured and reversed.
- **It allows learning.** The first slice tests the platform, the pipeline and the team before anything critical moves.
- **It keeps sponsors on board**, because value arrives continuously.
- **The hard part is data, not routing.** Moving an endpoint takes minutes. Moving ownership of its tables is the real project.
- **The common failure is stopping at 80 %.** Then you pay for both systems indefinitely. Removal must be part of the plan and of the definition of done.

## 3. Scenario: Choosing What to Extract First

| Criterion | Good first candidate | Poor first candidate |
|---|---|---|
| Dependencies | Few, clear edges | Used everywhere |
| Data | Own tables, few joins | Central shared tables |
| Business risk | Failure is tolerable | Payments, login |
| Value | Changes often, or needs to scale | Nobody asks for changes |

```mermaid
quadrantChart
    title Extraction order
    x-axis Hard to extract --> Easy to extract
    y-axis Low value --> High value
    quadrant-1 Do first
    quadrant-2 Plan carefully
    quadrant-3 Leave alone
    quadrant-4 Good for practice
    Notifications: [0.85, 0.62]
    Product search: [0.72, 0.85]
    Pricing: [0.35, 0.85]
    Order core: [0.15, 0.78]
    Admin reports: [0.3, 0.2]
    PDF export: [0.85, 0.25]
```

A sensible sequence here: **Notifications** (learn the process at low risk) → **Product search** (visible value) → **Pricing** → **Order core**. Admin reports can stay until the end, or simply be retired. Ask first whether a feature is still used at all: deleting it is the cheapest migration.

Find the boundaries using [Service Decomposition](../service-decomposition).

## 4. Scenario: Shifting Traffic Gradually

```mermaid
sequenceDiagram
    participant C as Client
    participant P as Proxy
    participant M as Monolith
    participant N as New search
    Note over P: Stage 1: dark launch
    C->>P: GET /search?q=shoes
    P->>M: request
    M-->>P: result A
    P-->>C: result A
    P-)N: copy of the request
    N--)P: result B, compared and discarded
    Note over P: Stage 2: canary, 5 % then 25 % then 50 %
    C->>P: GET /search?q=boots
    P->>N: request
    N-->>C: result, via proxy
    Note over P: Stage 3: 100 %, the monolith path stays ready for rollback
```

| Technique | What it does | Caution |
|---|---|---|
| **Shadow / dark launch** | New system receives a copy; its answer is not used | Reads only, or side effects happen twice |
| **Parallel run** | Both compute; results are compared | Decide beforehand which one is trusted |
| **Canary** | A small share of users gets the new path | Keep each user on one side (route by user ID) |
| **Feature flag** | Switch per user or tenant without a deployment | Remove the flag afterwards |

A parallel run is valuable for calculations such as pricing or interest. Investigate every difference: sometimes the *old* system has the bug, and the business must decide whether to preserve it.

## 5. Scenario: Extracting Logic Deep Inside the Monolith

A proxy can only intercept calls that arrive from outside. For internal logic, use **branch by abstraction**:

```mermaid
flowchart LR
    subgraph A["1. Introduce an interface"]
        direction TB
        a1["Callers"] --> a2(["Notifier"]) --> a3["Old code"]
    end
    subgraph B["2. Add a second implementation"]
        direction TB
        b1["Callers"] --> b2(["Notifier"])
        b2 -->|"flag off"| b3["Old code"]
        b2 -->|"flag on"| b4["Client for<br/>new service"]
    end
    subgraph C["3. Remove the old one"]
        direction TB
        c1["Callers"] --> c2(["Notifier"]) --> c4["Client for<br/>new service"]
    end
    A ==> B ==> C
```

All steps happen on the main branch and are always releasable, with no long-lived migration branch.

### Protecting the new model

The legacy system may have cryptic codes and decades of special cases. An **anti-corruption layer (ACL)** translates between the two so they do not leak into the new design.

```mermaid
flowchart LR
    N["New Orders service<br/>status = SHIPPED"] <--> ACL["Anti-corruption layer<br/>translate both ways"] <--> L["Legacy<br/>STAT_CD = '07'"]
```

## 6. Scenario: Moving the Data

During the transition both systems need the data. The rule is that at any moment **exactly one system owns writes**.

```mermaid
flowchart TB
    A["1. Monolith owns the data.<br/>New service calls its API"] --> B["2. Copy history, then stream<br/>changes with CDC to the new DB"]
    B --> C["3. New service reads<br/>from its own DB"]
    C --> D["4. Verify: counts, checksums,<br/>sampled comparisons"]
    D --> E["5. Switch write ownership<br/>to the new service"]
    E --> F["6. Stream changes back<br/>for remaining legacy readers"]
    F --> G["7. Remove the back-sync<br/>and drop old tables"]
```

| Approach | Verdict |
|---|---|
| **Change data capture** (Debezium) | Preferred: reads the database log, and the monolith needs no changes |
| **[Transactional outbox](../../06-messaging-and-streaming/transactional-outbox)** | Good when the monolith's code can be changed |
| **Shared database** | Acceptable briefly, as a documented step with an end date |
| **Dual write in application code** | Avoid: see below |

**Why dual writes fail:**

```mermaid
sequenceDiagram
    participant App
    participant Old as Old DB
    participant New as New DB
    App->>Old: write, succeeds
    App--xNew: write fails, or the app crashes here
    Note over Old,New: The two now disagree and nobody knows
```

No transaction covers both databases, so a crash between the writes, or two concurrent updates arriving in a different order, leaves them permanently different. If dual writes are unavoidable, keep one system as the source of truth and run continuous **reconciliation**.

**Step 5 is the point of greatest risk.** Before it, rollback means changing a route. After it, new data exists only in the new system. The back-sync in step 6 keeps rollback possible, so test it *before* you switch.

## 7. Scenario: Planning a Migration

```mermaid
gantt
    title Example: extracting product search
    dateFormat YYYY-MM-DD
    axisFormat %b %d
    section Prepare
    Proxy in front of the monolith   :a1, 2027-01-04, 14d
    Metrics baseline                 :a2, 2027-01-04, 14d
    section Build
    Search service and CDC feed      :b1, after a1, 35d
    section Coexist
    Dark launch and comparison       :c1, after b1, 14d
    Canary 5 to 100 percent          :c2, after c1, 14d
    section Eliminate
    Stable period at 100 percent     :d1, after c2, 14d
    Delete old code and tables       :d2, after d1, 7d
```

Durations are illustrative. Put the proxy in place first, with 100 % of traffic still going to the monolith, so that its own effects are known before anything else changes.

**Track progress with numbers:** percentage of traffic on new paths, legacy endpoints remaining, tables still owned by the monolith, lines of legacy code deleted, and the cost of running both systems. "Services created" is not a measure of progress.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Strangler vs rewrite | Low risk, continuous value; long coexistence | Clean start; high risk, late value |
| Easy vs valuable slice first | Learn safely; little business impact | Early payoff; higher risk |
| Preserve behaviour vs improve it | Comparable results, clear scope | Better product; differences are hard to explain |
| CDC vs application events | No legacy changes; exposes table structure | Meaningful events; must change legacy code |
| Long vs short coexistence | Careful; double cost | Cheaper; less time to find problems |

**When not to use it:** the system is small enough to replace in a few weeks, requests cannot be intercepted, or the legacy system will be retired soon anyway.

## 9. Anti-patterns

- **Never deleting the old code.** You end up with two systems instead of one.
- **Two writers for the same data.**
- **New services reading the monolith's tables:** you have built a [distributed monolith](../../08-architecture-styles/microservices).
- **Starting with the hardest, most central part.**
- **Business logic in the proxy:** it becomes the next legacy system.
- **Copying the legacy data model** into the new service.
- **Combining migration with a redesign of features:** when results differ, nobody knows why.
- **Shadowing writes with real side effects:** customers receive two emails.
- **No baseline:** you cannot show that the new path is as good as the old one.
- **Ignoring batch jobs, reports and direct database users.** They do not pass through the proxy.

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Routing layer | Spring Cloud Gateway, NGINX, Envoy, Kubernetes Gateway API |
| Percentage rollout | Gateway `Weight` predicate, [service mesh](../service-mesh) routes, feature flags |
| Find and protect seams | Spring Modulith, ArchUnit |
| Change data capture | Debezium with Kafka Connect |
| Automated upgrades | OpenRewrite recipes |
| Characterisation tests | ApprovalTests, WireMock recordings |

```yaml
# Spring Cloud Gateway 5.x (WebFlux): search moves first, everything else stays
spring.cloud.gateway.server.webflux.routes:
  - id: search-new
    uri: http://search-service:8080
    predicates:
      - Path=/search/**
      - Weight=search, 5            # 5 % canary
  - id: search-legacy
    uri: http://monolith:8080
    predicates:
      - Path=/search/**
      - Weight=search, 95
  - id: legacy-default              # must be last
    uri: http://monolith:8080
    predicates:
      - Path=/**
```

`Weight` chooses at random for each request, which suits stateless reads. To keep a user on one side, route by a cookie, header or feature flag.

```java
// Branch by abstraction: the flag chooses, callers do not know
@Service
class RoutingNotifier implements Notifier {
    private final LegacyNotifier legacy;
    private final NotificationServiceClient remote;
    private final FeatureFlags flags;

    RoutingNotifier(LegacyNotifier legacy, NotificationServiceClient remote, FeatureFlags flags) {
        this.legacy = legacy;
        this.remote = remote;
        this.flags = flags;
    }

    @Override
    public void send(Notification n) {
        if (flags.isEnabled("new-notifications", n.customerId())) {
            remote.send(n);
        } else {
            legacy.send(n);
        }
    }
}
```

Do not fall back to `legacy.send(n)` when the remote call *times out*. The message may already have been sent, and the customer would receive it twice.

## 11. Design Checklist

- [ ] The reason for migrating and the measure of success are written down
- [ ] Unused features identified and removed first
- [ ] Proxy running in production before the first extraction
- [ ] First slice is low risk with few dependencies
- [ ] Baseline for latency, errors and business metrics
- [ ] One owner for writes at every stage
- [ ] Rollback defined for each stage and tested, including data
- [ ] Anti-corruption layer between old and new models
- [ ] Batch jobs, reports and direct database users are included
- [ ] Removing old code, tables and flags is part of "done"
- [ ] Funding covers the full migration, not only the build

---

## 12. Interview Questions

1. **What is the strangler fig pattern?**
   Replacing a system incrementally by routing capabilities one at a time to new implementations, until the old system can be removed.

2. **Why not rewrite from scratch?**
   A rewrite delivers nothing until the end, chases a moving target and concentrates all the risk in one release.

3. **What would you extract first?**
   Something with few dependencies, its own data and tolerable failure, but enough value to matter. Notifications and search are typical.

4. **How do you migrate data without downtime?**
   Copy the history, stream changes with CDC, move reads, verify, switch write ownership once, and stream changes back until legacy readers are gone.

5. **What is wrong with dual writes?**
   There is no shared transaction, so a crash or a reordering leaves the stores inconsistent. Use CDC or an outbox.

6. **Strangler fig vs branch by abstraction?**
   The strangler fig intercepts at the edge of the system. Branch by abstraction does the same inside the code, behind an interface. They are often used together.

7. **What does an anti-corruption layer do?**
   It translates between the legacy model and the new one, so legacy concepts do not spread into the new design.

8. **How do you roll back after the new service owns writes?**
   Only if changes have been flowing back to the old store, or can be replayed. That is why the reverse sync is built and tested before the switch.

---

## 13. References

- Martin Fowler, *Strangler Fig Application* (martinfowler.com, 2004, later revised)
- Sam Newman, *Monolith to Microservices* (2019)
- Paul Hammant, *Branch by Abstraction*; Martin Fowler, *BranchByAbstraction*
- Chris Richardson, *Strangler application* (microservices.io)
- Eric Evans, *Domain-Driven Design* (2003), *Anticorruption Layer*
- Microsoft Azure Architecture Center, *Strangler Fig pattern*
- Debezium documentation (debezium.io)
