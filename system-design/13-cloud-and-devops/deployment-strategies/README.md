# Deployment Strategies

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Two words that are often confused:

- **Deployment:** the new version is running in production.
- **Release:** users can see the new behaviour.

Separating them is the most important step towards calm releases: deploy often and unnoticed, release deliberately.

| Strategy | Principle | Users affected by a fault | Rollback | Extra cost |
|---|---|---|---|---|
| **Recreate** | Stop old, start new | All (downtime) | Minutes | None |
| **Rolling** | Replace pod by pod | Growing share | Minutes | Little |
| **Blue-green** | Switch between two environments | All, briefly | **Seconds** | Double, for a time |
| **Canary** | 1 %, 5 %, 25 %, 100 % | **Few** | Seconds | Little |
| **Feature flag** | Switch in the code | Selectable | **Seconds**, without deployment | Complexity in the code |
| **Shadow** | Copy traffic, discard the answer | None | Not needed | Additional load |

## 2. Why It Matters for an Architect

- **Most outages follow a change.** So the way you change things is a reliability topic.
- **The ability to roll back is designed**, above all in the database and in interfaces.
- **Two versions always run at the same time.** Every strategy except "recreate" requires compatibility.
- **The smaller the blast radius, the more often you can dare to release.**

## 3. Rolling: The Default

```mermaid
flowchart LR
    S1["v1 v1 v1"] --> S2["v1 v1 v1 + v2"] --> S3["v1 v1 v2 + v2"] --> S4["v1 v2 v2 + v2"] --> S5["v2 v2 v2"]
```

Kubernetes does this by itself. `maxUnavailable: 0` and `maxSurge: 1` keep capacity at full strength; see [Kubernetes](../kubernetes#3-a-production-deployment).

The limits: Kubernetes checks only **readiness**. A version that starts properly and calculates wrong prices is rolled out completely. Rolling back takes as long as rolling out.

## 4. Blue-Green: Switching at Once

```mermaid
flowchart LR
    R["Router"] -->|"100 %"| B["Blue v1"]
    R -.->|"after the test"| G["Green v2"]
    B --> DB[("Shared<br/>database")]
    G --> DB
```

You test green with production configuration, then switch. If something is wrong, you switch back.

What the picture easily hides:

- The **database is shared.** The schema must suit both versions.
- Green has **cold caches** and an unwarmed JVM, and receives 100 % at once. Warm it up first.
- Queue consumers in both environments process messages at the same time. Decide which one is active.
- With DNS as the switch, clients keep the old address for the TTL and often longer. Prefer switching at the load balancer.

> **Code:** [`TtlTradeoff`](../../02-networking-and-apis/dns/src/main/java/com/sysdesign/dns/ttl/TtlTradeoff.java) shows how the TTL delays a DNS switch.

## 5. Scenario: A Canary That Decides by Itself

```mermaid
flowchart TB
    D["Deploy v2"] --> C5["5 % for 10 min"] --> Q1{"Errors and latency<br/>like v1?"}
    Q1 -->|yes| C25["25 % for 10 min"] --> Q2{"Still good?"}
    Q2 -->|yes| C100["100 %"]
    Q1 -->|no| RB["Back to 0 %<br/>automatically"]
    Q2 -->|no| RB
```

**How much traffic do you need?** Suppose v2 has 1 % errors and v1 has 0.1 %:

```
100 requests/min × 5 % × 10 min =    50 requests  →  0.5 expected errors: says nothing
 10,000/min      × 5 % × 10 min = 5,000 requests  →   50 instead of 5: clear
```

With little traffic a percentage canary is theatre. Use longer steps, larger shares, or test users with a feature flag.

| Rule | Reason |
|---|---|
| Compare with **v1 at the same time**, not with yesterday | Load differs by time of day |
| Best: compare with a *new* v1 instance | A fresh JVM is slower in any case |
| Include business metrics | "Orders per minute" finds what error rates hide |
| Keep a user on one version | Otherwise the page changes with each click |

Argo Rollouts and Flagger automate this with Prometheus queries, and the share can be controlled by a gateway or a [service mesh](../../09-microservices-patterns/service-mesh). The metrics come from [SLOs](../../12-observability/slo-sli-and-alerting).

Without such a tool, 1 of 20 pods receives *about* 5 % of the requests. Simple, but coarse.

## 6. Scenario: Feature Flags

```java
@Service
class CheckoutService {
    private final FeatureFlags flags;
    private final PriceEngine current;
    private final PriceEngine next;

    CheckoutService(FeatureFlags flags,
                    @Qualifier("current") PriceEngine current,
                    @Qualifier("next") PriceEngine next) {
        this.flags = flags;
        this.current = current;
        this.next = next;
    }

    Money price(Cart cart, Customer customer) {
        PriceEngine engine = flags.isEnabled("new-price-engine", customer.id()) ? next : current;
        return engine.price(cart);
    }
}
```

The decision is made **once**, at the entry, and not in 14 places.

For a percentage rollout, hash the user ID with the flag name. The same user always gets the same answer, and 10 % is a subset of the later 20 %:

```java
static boolean inRollout(String flag, String userId, int percent) {
    CRC32 crc = new CRC32();
    crc.update((flag + ":" + userId).getBytes(StandardCharsets.UTF_8));
    return crc.getValue() % 100 < percent;
}
```

| Kind of flag | Life | Example |
|---|---|---|
| Release | Days to weeks | New price engine |
| Operations (kill switch) | Permanent | Switch off recommendations under load |
| Experiment | Weeks | A/B test |
| Permission | Permanent | Feature for premium customers |

**Flags are debt.** Ten flags mean 1,024 possible combinations. Each release flag needs an owner and an expiry date. Define what applies when the flag service is unavailable: the last known value, or a safe default. OpenFeature offers a vendor-neutral Java API.

## 7. Scenario: The Database Must Serve Two Versions

You want to rename `name` to `full_name`. A direct `ALTER TABLE ... RENAME` breaks all old pods immediately, and rolling back breaks the new ones.

**Expand and contract** does it in compatible steps:

```mermaid
flowchart LR
    E["1. Expand<br/>add full_name"] --> W["2. v2 writes both,<br/>reads name"] --> B["3. Backfill<br/>old rows"] --> R["4. v3 reads<br/>full_name"] --> S["5. v4 writes only<br/>full_name"] --> C["6. Contract<br/>drop name"]
```

| Step | Rollback possible? |
|---|---|
| 1 to 4 | Yes, both columns are correct |
| 5 | Only after copying back: `name` becomes outdated |
| 6 | **No.** Wait until nobody wants to return |

The rule: **schema version N must work with application versions N and N−1.** The same applies to events, cached objects and [APIs](../../02-networking-and-apis/api-versioning). An old pod must be able to read what a new one has written.

> **Code:** The migrations in [Schema Migrations with Flyway](../../05-databases/schema-migrations-flyway) show the technique with real SQL.

## 8. Scenario: Shadow Traffic for a Rewrite

You replace the price engine. Tests are green, but nobody trusts them.

```mermaid
flowchart LR
    U["Request"] --> G["Gateway"] --> O["Old engine"] -->|"answer"| U
    G -.->|"copy, asynchronous"| N["New engine"]
    O --> V["Compare"]
    N -.-> V
    V --> M["Report of<br/>differences"]
```

Real requests, no risk for users. Three conditions: the new version must have **no side effects** (no e-mails, no payments), its load must not disturb the old one, and personal data must be equally protected there. This fits well with a [Strangler Fig migration](../../09-microservices-patterns/strangler-fig-migration).

## 9. Roll Back or Roll Forward?

| Situation | Better |
|---|---|
| Previous version still compatible | **Back.** Known state, quickest |
| Feature behind a flag | Switch it off |
| Data has already been changed in the new format | Forward, with a repair |
| Security hole closed by the new version | Forward |

Decide by a **time limit**: if the cause is not clear after 10 minutes, roll back. Rolling back is not a defeat, and the analysis continues without pressure.

## 10. Which Strategy?

```mermaid
flowchart TB
    A{"Is downtime<br/>acceptable?"} -->|yes| RC["Recreate"]
    A -->|no| B{"High risk or<br/>much traffic?"}
    B -->|no| RO["Rolling"]
    B -->|yes| C{"Enough traffic to<br/>measure a small share?"}
    C -->|yes| CA["Canary with<br/>automatic analysis"]
    C -->|no| D{"Can the change sit<br/>behind a switch?"}
    D -->|yes| FF["Feature flag,<br/>test users first"]
    D -->|no| BG["Blue-green"]
```

In practice they are combined: rolling or canary for the *deployment*, flags for the *release*.

## 11. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Canary vs blue-green | Few affected; slow, needs metrics | Clear switch; all affected at once |
| Flags vs branches | Continuous integration; more complex code | Clean code; painful merging |
| Automatic vs manual decision | Quick, also at night; needs good metrics | Judgement; slow, tiring |
| Short vs long canary | Quick; misses slow faults such as leaks | More certain; several versions overlap |
| Friday release: yes or no | Yes, if rollback is routine | No, as long as it is an adventure |

## 12. Anti-patterns

- **Application and breaking schema change in one step.**
- **A canary that nobody watches.**
- **Rollback scripts that were never tried.**
- **Collecting changes for a "big release".**
- **Ten-year-old flags.** In 2012, Knight Capital reused an old flag, and one server still ran the old code. The loss was about 440 million dollars in 45 minutes.
- **Different procedure for emergency fixes.** The shortest path must be the normal one.
- **Sessions in memory**, lost with each rollout.

## 13. Design Checklist

- [ ] Deployment and release are separate
- [ ] N and N−1 can run together: schema, events, cache, API
- [ ] Rollback takes less than five minutes and is practised
- [ ] The first step reaches only a small share of users
- [ ] Success criteria are set beforehand, including business metrics
- [ ] A violation leads to automatic rollback
- [ ] New instances are warm before they get traffic
- [ ] Flags have an owner, an expiry date and a default
- [ ] Destructive schema changes are separate and late
- [ ] Every deployment is marked in the dashboards

---

## 14. Interview Questions

1. **Blue-green or canary?**
   Blue-green switches everyone and back in seconds. Canary limits the damage to a few but needs traffic and metrics to judge.

2. **Deployment vs release?**
   Deployment brings code into production, release makes it visible. Flags separate the two.

3. **How do you rename a column without downtime?**
   Expand and contract: add, write both, backfill, switch reading, stop writing the old one, then delete.

4. **When can you not roll back?**
   After destructive schema changes, or when the old version cannot read new data. So those steps come last and separately.

5. **How do you judge a canary?**
   Error rate, latency and business metrics compared with the old version at the same time, with enough requests for a reliable statement.

6. **What are the risks of feature flags?**
   Combinations, forgotten flags, and dependence on the flag service. Expiry dates and defaults help.

7. **What about long-running Kafka consumers?**
   Old and new process side by side. Message formats must be compatible both ways, and processing must be [idempotent](../../07-distributed-systems/idempotency).

8. **How would you introduce this to a team with quarterly releases?**
   First automatic tests and quick rollback, then smaller packages, then flags, and only then canaries.

---

## 15. References

- Danilo Sato, *Canary Release*, and Martin Fowler, *Blue Green Deployment* (martinfowler.com)
- Pete Hodgson, *Feature Toggles* (martinfowler.com)
- Scott Ambler and Pramod Sadalage, *Refactoring Databases*
- Google, *The Site Reliability Workbook*, chapter 16, *Canarying Releases*
- Argo Rollouts (argoproj.github.io); OpenFeature (openfeature.dev)
- SEC, *Administrative Proceeding 3-15570*, Knight Capital (2013)
