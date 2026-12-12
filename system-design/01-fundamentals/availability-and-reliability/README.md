# Availability and Reliability

> Status: DONE · Module 01 – Fundamentals · Code: [`src/main/java/com/sysdesign/availability`](src/main/java/com/sysdesign/availability)

## 1. Concept

| Term | Question it answers | Measured as |
|---|---|---|
| **Availability** | Is the system up and answering **right now**? | Uptime % or successful requests / total requests |
| **Reliability** | Does it work **correctly** over a period without failing? | MTBF, failure rate, % of correct results |
| **Durability** | Once data is accepted, is it **kept**? | Probability of not losing an object per year (S3: 11 nines) |
| **Resilience** | How well does it **absorb and recover** from failures? | MTTR, blast radius, behavior under fault injection |
| **Fault tolerance** | Can it keep working **while** components fail? | Failures survived without an outage (N+1, N+2) |

They differ: a system that answers every request with wrong data is *available* but not *reliable*. A system that never loses data but is down for an hour a week is *durable* but not *available*.

Key terms:
- **Fault**: one component deviates from its spec (a disk dies, a pod crashes).
- **Failure**: the **system** stops providing its service to users.
- The goal of fault tolerance is to stop **faults** from becoming **failures**.

### Measuring availability

```
time-based:     availability = uptime / (uptime + downtime)
request-based:  availability = successful requests / valid requests     ← preferred for services
steady state:   availability = MTBF / (MTBF + MTTR)
```

- **MTBF** (Mean Time Between Failures): how often things break.
- **MTTR** (Mean Time To Recovery/Repair): how long until service is restored = time to **detect** + **diagnose** + **fix/rollback**.

---

## 2. The Nines

| Availability | Downtime / year | Downtime / month | Typical for |
|---|---|---|---|
| 99% ("two nines") | 3.65 days | 7.2 h | Internal tools, batch systems |
| 99.5% | 1.83 days | 3.6 h | |
| 99.9% ("three nines") | 8.76 h | 43.2 min | Most SaaS SLAs |
| 99.95% | 4.38 h | 21.6 min | Cloud services' single-region SLAs |
| 99.99% ("four nines") | 52.6 min | 4.3 min | Payments, core APIs; needs automation everywhere |
| 99.999% ("five nines") | 5.3 min | 26 s | Telecom; multi-region, no human in the loop |

**Each extra nine costs roughly 10× more** (engineering, redundancy, operational discipline). At 99.99%, there is no time for a human to log in and fix things: detection, failover and rollback must be automatic.

Only promise what your **dependencies** allow: you can't be 99.99% on top of a database with a 99.95% SLA without redundancy.

> **Code:** [`math/AvailabilityMath`](src/main/java/com/sysdesign/availability/math/AvailabilityMath.java)

---

## 3. Why It Matters for an Architect

- Availability targets drive the **topology**: single AZ vs multi-AZ vs multi-region, active-passive vs active-active. Topology drives **cost**.
- You have to translate business impact ("an hour of checkout downtime costs ₹X crore") into SLOs, then into design and budget.
- Most outages are caused by **change** (deploys, config, migrations, certificate expiry), not hardware. Reliability is as much about the delivery process as about redundancy.

---

## 4. Composing Availability

### Series: every dependency in the path lowers availability

A request that needs **all** components succeeds only if all of them are up: `A = A1 × A2 × … × An`.

```
Gateway → Order → Payment → Inventory → DB      each 99.9%  →  99.5% overall
```

Five "three nines" services in a chain give **less than three nines** (about 43 h of downtime a year instead of 8.8 h). This is the hidden cost of deep synchronous microservice chains.

### Parallel: redundancy raises availability

When **any one** of n copies is enough: `A = 1 − (1 − a)^n`.

| Copies of a 99% component | Availability |
|---|---|
| 1 | 99% |
| 2 | 99.99% |
| 3 | 99.9999% |

**The independence caveat:** this math assumes the copies fail independently. They don't if they share a rack, AZ, power supply, config push, bad deploy, certificate, DNS provider or bug. **Correlated failures** are why real systems get nowhere near the theoretical numbers. Spread copies across failure domains (AZs, regions) and deploy changes to them gradually.

### A realistic stack

```
LB (99.99%) → 3 app instances (99% each) → DB primary + standby (99.5% each)
            = 0.9999 × 0.999999 × 0.999975 ≈ 99.987%
```

The weakest **non-redundant** component dominates: here, the load balancer.

### Reducing serial dependencies

| Technique | Effect |
|---|---|
| Make calls **asynchronous** (queue between services) | The caller stays up when the callee is down; work is delayed, not lost |
| **Cache** dependency responses | Serve stale data when the dependency fails |
| **Graceful degradation** (fallbacks) | A non-critical dependency failing doesn't fail the request |
| Fewer hops (merge chatty services, BFF) | Fewer terms in the product |

---

## 5. MTTR Often Matters More Than MTBF

One failure per month, with different recovery times:

| MTTR | Availability |
|---|---|
| 4 h (manual investigation, manual fix) | 99.45% |
| 30 min (alerts + runbook) | 99.93% |
| 2 min (auto-detection + automatic failover/rollback) | **99.995%** |

You can't prevent every failure, but you can **recover fast**:

| MTTR phase | How to shrink it |
|---|---|
| **Detect** | SLO-based alerts, synthetic checks, health endpoints (Module 12) |
| **Diagnose** | Distributed tracing, structured logs, dashboards, recent-change annotations |
| **Mitigate** | One-click rollback, feature flags (kill switches), automatic failover, scaling out |
| **Fix** | Blameless post-mortems that remove the root cause |

---

## 6. Redundancy Patterns

| Pattern | How | Failover time | Cost | Data risk |
|---|---|---|---|---|
| **Active-passive (cold)** | Standby provisioned only on failure | Hours | Low | Restore from backup (RPO = last backup) |
| **Active-passive (warm/hot standby)** | Standby running, replicating | Seconds–minutes | ~2× | Async replication may lose the last seconds |
| **Active-active** | All copies take traffic | ~Instant (LB stops routing to the failed node) | Higher; must handle concurrent writes | Depends on replication; conflicts possible |
| **N+1 / N+2** | Capacity for peak with 1–2 nodes lost | Instant | +1–2 nodes | — |

Plus **failure domains**: instance → rack → AZ → region → cloud provider. Survive the loss of the domain your SLO requires. Most systems target **multi-AZ**; multi-region is expensive and complex (Module 13).

**Recovery objectives** for disaster recovery:
- **RPO** (Recovery Point Objective): how much data loss is acceptable (0 → synchronous replication).
- **RTO** (Recovery Time Objective): how long until service is back.

---

## 7. Failure Detection and Failover

**Health checks:**

| Type | How | Use |
|---|---|---|
| **Liveness** | "Is the process alive?" | Restart a hung JVM. Must **not** check dependencies, or a DB blip restarts every pod |
| **Readiness** | "Can I take traffic now?" | Remove the pod from the LB during startup/warm-up, or while overloaded |
| **Startup** | "Has it finished starting?" | Slow JVM startups, so liveness doesn't kill them |
| **Passive (outlier detection)** | Watch real traffic; eject an endpoint after N consecutive errors | Catches failures active checks miss |

Spring Boot Actuator: `/actuator/health/liveness` and `/actuator/health/readiness`, enabled on Kubernetes.

From the code (az-b is down; eject after 2 consecutive failures):
```
request 2 served by az-c   healthy=[az-a, az-b, az-c]     ← az-b failed, failed over to az-c
request 5 served by az-c   healthy=[az-a, az-c]           ← 2nd failure: az-b ejected
request 6 served by az-c   healthy=[az-a, az-c]           ← no more traffic to az-b
```

**Split brain:** if a failed-over primary comes back still thinking it's primary, two nodes accept writes. Use consensus-based leader election (etcd/ZooKeeper), quorum, and **fencing tokens** (Module 07).

> **Code:** [`failover/FailoverClient`](src/main/java/com/sysdesign/availability/failover/FailoverClient.java)

---

## 8. Retries: Necessary and Dangerous

Retries turn transient failures (a dropped connection, a pod restarting) into successes. Done badly they **multiply load on a struggling system** and cause cascading failures.

Rules:
1. **Retry only transient errors**: timeouts, `503`, `429`, connection reset. Never `400`, `401`, `404`, validation errors.
2. **Retry only idempotent operations**, or make them idempotent with an **idempotency key** (Module 07). A retried `POST /payments` without one can charge twice.
3. **Exponential backoff**: wait 100 ms, 200 ms, 400 ms… so the dependency can recover.
4. **Jitter**: randomize the waits so thousands of clients don't retry at the same instant. Full jitter: `sleep = random(0, min(cap, base × 2^attempt))`.
5. **Cap attempts** (3–5) and **total time** (stay within the caller's timeout).
6. **Retry at one layer only.** If the gateway, the service and the client each retry 3 times, one failure becomes 3 × 3 × 3 = **27** calls.
7. Use a **retry budget** (e.g. retries ≤ 10% of requests) or a **circuit breaker** to stop retrying a dependency that's clearly down (Module 09).

From the code: `200 OK after 4 attempts; waits between attempts: [78ms, 190ms, 240ms]`. The waits grow, and their random spread keeps clients from retrying in lockstep.

> **Code:** [`retry/RetryPolicy`](src/main/java/com/sysdesign/availability/retry/RetryPolicy.java)

---

## 9. Graceful Degradation

Classify every dependency as **critical** or **non-critical** for each user journey. When a non-critical one fails or is slow, serve a reduced experience instead of an error:

| Feature down | Degraded behavior |
|---|---|
| Recommendations | Show cached best-sellers |
| Reviews | Hide the reviews section |
| Personalization | Show the generic home page |
| Search | Fall back to category browsing |
| Payment provider A | Route to provider B |
| Inventory service | Accept the order, show "confirming availability", reconcile async |

Every call to a dependency needs a **timeout** (a slow dependency is worse than a dead one: it holds threads; see Little's Law in [latency-vs-throughput](../latency-vs-throughput)). Other techniques: **load shedding** (reject low-priority traffic early with 429/503 under overload), **bulkheads** (separate pools per dependency so one can't exhaust all threads), **circuit breakers**, and **feature flags as kill switches**.

From the code:
```
healthy : [headphones, case]   degraded=false
slow    : [best-sellers]       degraded=true  reason=timeout after 200 ms
failing : [best-sellers]       degraded=true  reason=IllegalStateException: recommendations down
```

> **Code:** [`degradation/GracefulDegradation`](src/main/java/com/sysdesign/availability/degradation/GracefulDegradation.java)

---

## 10. SLI, SLO, SLA and Error Budgets

| Term | What | Example |
|---|---|---|
| **SLI** (indicator) | A measurement | % of `GET /orders` returning non-5xx within 300 ms |
| **SLO** (objective) | Internal target for the SLI | 99.9% over 30 days |
| **SLA** (agreement) | External contract with penalties | 99.5%, service credits if missed. Always looser than the SLO |
| **Error budget** | `1 − SLO` | 0.1% of requests ≈ **43 min** of full outage per 30 days |

The error budget turns reliability into a **decision tool**: budget left → ship features faster; budget burned → freeze risky changes and invest in reliability. Alert on **burn rate** (how fast the budget is being used), not on every error. Details in Module 12.

---

## 11. Reliability Through Change Management

Most incidents follow a change. Reduce the risk of each change:

- **Progressive delivery**: canary → small % → full rollout, with automatic rollback on SLO regression (Module 13).
- **Feature flags**: decouple deploy from release; turn a feature off in seconds.
- **Backward-compatible changes**: expand/contract DB migrations, tolerant readers, API versioning.
- **Immutable infrastructure, infrastructure as code**: no snowflake servers.
- **Chaos engineering**: inject failures (kill pods, add latency, drop an AZ) in a controlled way to prove the failover actually works. A redundancy that has never been tested is not redundancy.
- **Blameless post-mortems** with tracked action items.

---

## 12. Anti-patterns

- **No timeouts** (Java HTTP clients often default to infinite or very long).
- **Retry storms**: retries at every layer, no backoff, no jitter.
- **Liveness probes that check the database**: a DB blip restarts the whole fleet.
- **Untested backups and failovers**: discovered broken during the real incident.
- **Single points of failure** hidden in "shared" things: one NAT gateway, one DNS provider, one certificate, one Redis, one person who knows the system.
- **Deep synchronous call chains** for non-critical data.
- **Promising an SLA** higher than your dependencies' combined availability.

---

## 13. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Retry, circuit breaker, bulkhead, time limiter, rate limiter | Resilience4j (`resilience4j-spring-boot3`), Spring Retry `@Retryable` |
| HTTP client timeouts | `RestClient` / `WebClient` with connect + read timeouts; `JdkClientHttpRequestFactory.setReadTimeout` |
| DB timeouts | HikariCP `connectionTimeout`, JDBC `queryTimeout`, `spring.transaction.default-timeout` |
| Health probes | Spring Boot Actuator liveness/readiness groups |
| Graceful shutdown | `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase` |
| Idempotency | Idempotency-key table + unique constraint (Module 07) |
| Chaos testing | Chaos Monkey for Spring Boot, Toxiproxy + Testcontainers, Chaos Mesh, AWS FIS |
| SLO monitoring | Micrometer + Prometheus + Grafana / Sloth (Module 12) |

---

## 14. Design Checklist

- [ ] What is the SLO per user journey? Is the SLA looser than the SLO?
- [ ] What is the availability of every **serial** dependency? Does the product meet the SLO?
- [ ] Which failure domain must be survived: instance, AZ, region?
- [ ] Is every component redundant across that domain, **including** load balancers, NAT, DNS, secrets, CI/CD?
- [ ] Does every outbound call have a timeout? Which calls retry, how many times, with jitter, at which single layer?
- [ ] Which dependencies are non-critical, and what is each one's fallback?
- [ ] What are RPO and RTO? When was a restore or failover last **tested**?
- [ ] How is a bad deploy detected and rolled back, and how long does that take?

---

## 15. Code Examples

| Package | Scenario |
|---|---|
| [`math`](src/main/java/com/sysdesign/availability/math) | Nines → downtime, serial vs redundant composition, MTBF/MTTR, error budgets |
| [`failover`](src/main/java/com/sysdesign/availability/failover) | Client-side failover across AZs with passive health checks (outlier ejection and recovery) |
| [`retry`](src/main/java/com/sysdesign/availability/retry) | Exponential backoff + full jitter, retryable vs non-retryable errors, max attempts |
| [`degradation`](src/main/java/com/sysdesign/availability/degradation) | Timeout + fallback for a non-critical dependency on virtual threads |

### Run it

From `01-fundamentals/`:

```bash
mvn test -pl availability-and-reliability
java -cp availability-and-reliability/target/classes com.sysdesign.availability.AvailabilityDemo
```

---

## 16. Interview Questions

1. **Availability vs reliability vs durability?**
   Up and answering now / working correctly over time / not losing accepted data. A system can have any one without the others.

2. **Your service depends on 4 services, each 99.9%. What is your availability?**
   About 99.6% (0.999⁴), lower than any single dependency. Improve it with async calls, caching, fallbacks or fewer hard dependencies.

3. **How do you get 99.99% from components that are only 99%?**
   Redundancy across independent failure domains (two independent 99% copies give 99.99% in theory), plus automated detection and failover. Correlated failures are the real limit.

4. **Why can MTTR matter more than MTBF?**
   Failures are inevitable; availability = MTBF / (MTBF + MTTR). Cutting recovery from 4 h to 2 min moves one monthly failure from 99.45% to 99.995%.

5. **What is the difference between liveness and readiness probes? What goes wrong if liveness checks the DB?**
   Liveness = restart me if I'm hung. Readiness = don't send me traffic yet. If liveness checks the DB, a DB outage restarts every pod, which adds a restart storm to the outage.

6. **How do you design retries safely?**
   Only transient errors and idempotent operations (or idempotency keys), exponential backoff with jitter, capped attempts, retry at one layer, plus a circuit breaker or retry budget.

7. **What are SLI, SLO, SLA and error budget?**
   Metric / internal target / external contract / allowed unreliability (1 − SLO), used to balance feature velocity against reliability work.

8. **Active-passive vs active-active?**
   Active-passive: a standby takes over on failure (simpler; failover takes time; idle capacity). Active-active: all copies serve traffic (instant failover, better utilization) but needs data replication with conflict handling.

9. **What are RPO and RTO? How do they affect design?**
   Maximum acceptable data loss / maximum acceptable downtime. RPO ≈ 0 needs synchronous replication; a low RTO needs hot standbys and automated failover.

10. **What is graceful degradation? Give an example.**
    Keeping the core function working when a non-critical part fails, e.g. product pages show cached best-sellers when the recommendations service times out.

---

## 17. References

- Betsy Beyer et al., *Site Reliability Engineering* (Google), chapters 3 (Embracing Risk), 4 (SLOs), 22 (Cascading Failures)
- *The Site Reliability Workbook*, chapter 5 (Alerting on SLOs)
- Michael Nygard, *Release It!*, 2nd ed. (stability patterns and anti-patterns)
- Marc Brooker, *Exponential Backoff and Jitter*, AWS Architecture Blog
- AWS Builders' Library, *Timeouts, retries, and backoff with jitter* and *Avoiding fallback in distributed systems*
- Spring Boot, *Kubernetes probes*: https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes
