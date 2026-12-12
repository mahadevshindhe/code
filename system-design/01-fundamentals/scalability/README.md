# Scalability

> Status: DONE · Module 01 – Fundamentals · Code: [`src/main/java/com/sysdesign/scalability`](src/main/java/com/sysdesign/scalability)

## 1. Concept

**Scalability** is a system's ability to handle more load by adding resources, while keeping performance (latency, error rate) within its targets and cost growing roughly in line with load.

Two points in that definition matter:

- **"By adding resources"**: a system that is fast today but can only get faster through a rewrite is *performant*, not *scalable*.
- **"Cost growing in line with load"**: if 2× the traffic needs 10× the servers, the system technically scales, but not economically.

### Performance vs scalability

| | Performance problem | Scalability problem |
|---|---|---|
| Symptom | Slow for **one** user | Fast for one user, slow **under load** |
| Typical cause | Bad algorithm, missing index, chatty I/O | Shared bottleneck, contention, state pinned to one node |
| Fix | Profile and optimize the code path | Remove the bottleneck, partition, replicate, go async |

### Dimensions of scale

| Dimension | Grows with… | Example |
|---|---|---|
| **Load** | Requests/sec, concurrent users | Black Friday traffic |
| **Data** | Rows, GB/TB, index size | 5 years of order history |
| **Geography** | Users in more regions | Expanding from India to the EU |
| **Organization** | Teams working on the system | 5 → 50 engineers on one codebase |
| **Functional** | Features and integrations | Adding payments, loyalty, search |

An architect has to answer *which* dimension is growing, because each one has different fixes.

---

## 2. Why It Matters for an Architect

- Scalability decisions (stateless design, data partitioning, sync vs async) are **expensive to change later**. They are architectural, not implementation details.
- Over-engineering is just as costly: a 3-node Kafka cluster and 12 microservices for 100 users per day wastes money and slows delivery. **Design for about 10× current load, and know what you would change for 100×.**
- Stakeholders talk in business terms ("the sale must not crash"). You have to translate that into numbers (peak QPS, p99 latency, data growth) and then into a design.

---

## 3. Vertical vs Horizontal Scaling

| | **Vertical (scale up)** | **Horizontal (scale out)** |
|---|---|---|
| How | Bigger machine: more CPU, RAM, faster disk | More machines behind a load balancer |
| Code changes | None | Instances must be **stateless** (or state partitioned) |
| Limit | Largest instance available; price rises faster than capacity | Practically unbounded, but limited by shared bottlenecks |
| Availability | Single point of failure | Survives losing nodes (N+1, N+2) |
| Downtime to scale | Usually a restart | None: add or remove nodes live |
| Consistency | Easy: one node | Harder: distributed state, replication |
| Best for | Databases (first step), legacy apps, quick wins | Stateless web/API tiers, workers, caches |

**In practice: scale up first where it is cheap and simple (especially the database), and scale out where it is safe (stateless tiers).** Modern cloud VMs go up to hundreds of vCPUs and terabytes of RAM; a well-tuned single PostgreSQL primary handles more than most products ever need.

### Java-specific vertical scaling

Scaling up a JVM is not automatic. A bigger box helps only if the app uses it:

- **Thread pools**: Tomcat `server.tomcat.threads.max` (default 200). With blocking I/O, threads, not CPU, are usually the limit.
- **Virtual threads (Java 21+)**: `spring.threads.virtual.enabled=true` lets one instance run thousands of concurrent blocking requests without a big platform-thread pool. This is often the cheapest "scale up" available. See Module 10.
- **Heap and GC**: a bigger heap needs a suitable collector (G1, or ZGC for large heaps with low pause times). Set `-XX:MaxRAMPercentage` in containers instead of a fixed `-Xmx`.
- **Connection pools**: HikariCP `maximumPoolSize`. Bigger is *not* better: the usual starting point is `connections = (core_count * 2) + effective_spindle_count` on the **database** side, shared by **all** app instances.

---

## 4. Stateless Services: the Prerequisite for Scaling Out

A service is **stateless** when any instance can serve any request, because nothing a request needs lives only in one instance's memory or local disk.

```
             ┌─────────────┐
 client ───▶ │ Load        │──▶ app-1 ─┐
             │ Balancer    │──▶ app-2 ─┼──▶ Redis (sessions)  ──▶ DB
             └─────────────┘──▶ app-3 ─┘
```

**State that commonly blocks scaling, and where to move it:**

| State | Problem when scaled out | Move it to |
|---|---|---|
| HTTP session (`HttpSession`) | User logged in on app-1, next request hits app-2 → logged out | Spring Session + Redis, or stateless JWT |
| In-memory cache | Each instance holds a different, stale copy | Redis / distributed cache (Module 04) |
| Uploaded files on local disk | Only one instance has the file | Object storage (S3), Module 14 |
| `@Scheduled` jobs | Runs N times when there are N instances | ShedLock, a single scheduler, or a job queue |
| In-memory locks (`synchronized`) | Only lock within one JVM | DB row lock, Redis lock (Module 07) |
| WebSocket connections | Connection pinned to one node | Pub/sub fan-out between nodes (Module 02) |

**Sticky sessions** (the load balancer pins a user to one instance) are a workaround, not a fix: load becomes uneven, and users lose their session when that instance dies or is scaled in.

> **Code:** [`stateless/`](src/main/java/com/sysdesign/scalability/stateless): with `SessionStore.local()` the second request gets a 401; with `SessionStore.shared(...)` it succeeds.

---

## 5. Scaling Each Tier

A typical Java web system and the standard scaling move for each tier:

```
 Users ─▶ DNS/CDN ─▶ Load Balancer ─▶ API instances ─▶ Cache ─▶ DB primary ─▶ replicas
                                         │
                                         └──▶ Queue ─▶ Workers
```

| Tier | First move | Next moves |
|---|---|---|
| Static content | CDN | Multi-CDN, edge compute |
| Web / API | Stateless + horizontal + autoscaling | Virtual threads, reactive for extreme fan-out |
| Reads | Cache (cache-aside) | Read replicas, CQRS read models, search index |
| Writes | Vertical scale DB, batch writes | Async via queue, sharding/partitioning |
| Heavy or slow work | Move off the request path to a queue + workers | Scale workers on queue depth |
| Data volume | Indexes, archiving cold data | Partitioning, sharding, tiered storage |

### 5.1 Scaling reads: caching

Most systems are read-heavy (often 10:1 to 100:1). Each cache hit is a request the database never sees.

> **Code:** [`caching/CacheAsideRepository`](src/main/java/com/sysdesign/scalability/caching/CacheAsideRepository.java): 10,000 reads over 100 hot keys → 100 DB calls, 99% hit ratio.

Watch for: stale data (invalidate on write), **cache stampede** (many misses at once for a hot key), and cold starts after a deploy. Module 04 covers each.

### 5.2 Scaling reads: read replicas

The primary takes writes and streams changes to replicas; reads are spread over the replicas.

**The catch: replication is usually asynchronous, so replicas lag.** A user updates their email, the next read hits a replica that hasn't caught up, and the change looks lost.

Fixes:
- **Read-your-writes**: route a user's reads to the primary for a short window after they write (implemented in the code).
- Read from the primary for critical flows (checkout, payment status).
- Wait for the replica to reach a log position before reading (PostgreSQL LSN, MySQL GTID).

Spring: `AbstractRoutingDataSource` that routes on `TransactionSynchronizationManager.isCurrentTransactionReadOnly()`, so `@Transactional(readOnly = true)` methods go to replicas.

> **Code:** [`replication/`](src/main/java/com/sysdesign/scalability/replication): `ReadWriteRouter` with `Duration.ZERO` returns stale data; with a 5-second sticky window it returns the new value.

### 5.3 Scaling writes: sharding (partitioning)

Replicas don't help writes: every write still goes to one primary. To scale writes and storage, **split the data** so each shard owns a subset of the keys.

| Strategy | How | Pros | Cons |
|---|---|---|---|
| Hash (`hash(key) % N`) | Spread keys evenly | Even load | Resharding moves most keys; range queries hit every shard |
| Consistent hashing | Ring of virtual nodes | Resharding moves only ~1/N of keys | More complex (Module 03) |
| Range (A–F, G–M, …) | By key range or date | Range scans are efficient | Hot spots (e.g. all new orders on the latest shard) |
| Directory / lookup | A table maps key → shard | Flexible, can move tenants | Lookup service is a dependency |
| Geo / tenant | By region or customer | Data locality, isolation | Uneven tenant sizes |

**Choosing the shard key is the most important decision.** It should spread load evenly, and most queries should need only one shard. For a SaaS product, `tenant_id` usually fits; for a social feed, `user_id`.

**Costs of sharding:** cross-shard joins and transactions become hard (sagas, Module 07), there is more operational work, and resharding is painful. Delay sharding until vertical scaling, replicas, caching and archiving are not enough.

> **Code:** [`sharding/ModuloShardRouter`](src/main/java/com/sysdesign/scalability/sharding/ModuloShardRouter.java): 100,000 keys are spread evenly over 4 shards, but going to 5 shards moves **80%** of them.

### 5.4 Scaling with asynchrony: queue-based load leveling

If work doesn't need to finish inside the HTTP request (emails, PDFs, image processing, analytics), accept it, put it on a queue and return `202 Accepted`. Workers drain the queue at the rate the backend can sustain.

Benefits: smooths spikes, isolates slow dependencies, and workers scale independently on **queue depth**.

**Always bound the queue.** An unbounded queue turns a traffic spike into an `OutOfMemoryError`. When it is full, reject the request (`429 Too Many Requests` / `503` + `Retry-After`). That is **backpressure**.

> **Code:** [`async/LoadLevelingQueue`](src/main/java/com/sysdesign/scalability/async/LoadLevelingQueue.java): a burst of 500 tasks into a queue of 50 accepts about 52 and rejects the rest, instead of crashing.

---

## 6. The Laws of Scaling: Why Adding Nodes Stops Helping

### Amdahl's Law

If a fraction `s` of the work is serial (can't run in parallel), the speedup with `n` workers is:

```
S(n) = 1 / (s + (1 - s) / n)        maximum = 1 / s
```

With just 5% serial work, the best you can ever get is 20×, however many nodes you add.

### Universal Scalability Law (USL)

Real systems also pay a **coherency** cost: nodes have to coordinate (cache invalidation, distributed locks, consensus). Neil Gunther's USL:

```
C(n) = n / (1 + α(n − 1) + β·n(n − 1))
α = contention (queueing on a shared resource)
β = coherency (crosstalk between nodes)
peak at n = √((1 − α) / β)
```

When β > 0, throughput **peaks and then falls**: adding nodes makes the system slower.

| n | Amdahl (s = 5%) | USL (α = 0.05, β = 0.001) |
|---|---|---|
| 1 | 1.00 | 1.00 |
| 8 | 5.93 | 5.69 |
| 32 | 12.55 | **9.03** (near the peak) |
| 128 | 17.41 | 5.42 |

**For an architect:** to scale well, remove *contention* (shared locks, a single DB primary, synchronized blocks, global counters) and *coherency* (cross-node chatter). Partitioning does both: shards don't talk to each other.

> **Code:** [`laws/ScalabilityLaws`](src/main/java/com/sysdesign/scalability/laws/ScalabilityLaws.java)

---

## 7. Finding the Bottleneck

Adding app instances only helps if the app tier is the bottleneck. The simulator below shows what happens when it isn't:

```
instances | throughput (unlimited DB) | throughput (DB pool = 8)
        1 |               127 req/s |             125 req/s
        2 |               255 req/s |             256 req/s
        4 |               493 req/s |             243 req/s
        8 |               990 req/s |             255 req/s
```

With a shared DB that allows only 8 concurrent queries, going from 2 to 8 instances adds **nothing**. Worse, it adds connection pressure on the database.

**How to find the real bottleneck:**
1. **USE method** for every resource: **U**tilization, **S**aturation (queue length), **E**rrors.
2. Look at **saturation** signals: thread pool queue size, HikariCP `pending` connections, DB CPU/IO, lock waits, GC pause time.
3. Load test (Gatling, JMeter, k6) while increasing load, and watch which resource reaches its limit first.
4. Fix that one bottleneck, then measure again. There is always a next one.

Common bottlenecks in Java systems: DB connection pool exhaustion, N+1 queries, synchronous calls to slow downstream services, `synchronized` hot paths, GC pressure from large allocations, and logging at high volume.

> **Code:** [`horizontal/HorizontalScalingSimulator`](src/main/java/com/sysdesign/scalability/horizontal/HorizontalScalingSimulator.java)

---

## 8. Autoscaling

Autoscaling adjusts the instance count to the load automatically. The most common algorithm is **target tracking** (Kubernetes HPA, AWS target tracking):

```
desired = ceil(current × currentMetric / targetMetric)    clamped to [min, max]
```

| Design choice | Recommendation |
|---|---|
| Metric | CPU for CPU-bound apps; **requests per second, latency or queue depth** for I/O-bound Java apps (CPU can be low while threads are all blocked) |
| Target | 50–70% utilization, to leave headroom while new instances start |
| Scale-out | Fast. Under capacity hurts users. |
| Scale-in | Slow, with a cooldown / stabilization window, so the count doesn't flap |
| Min replicas | ≥ 2 (or ≥ 3 across zones) for availability |
| Max replicas | Set it below what the **database** can handle |
| Startup time | JVM warm-up and JIT matter: use readiness probes, CDS/AppCDS, CRaC or GraalVM native images to start faster |
| Predictable peaks | Scheduled scaling before known events (sales, 9 a.m. logins) |

> **Code:** [`autoscaling/TargetTrackingAutoscaler`](src/main/java/com/sysdesign/scalability/autoscaling/TargetTrackingAutoscaler.java): scales 2 → 3 → 5 → 6 as CPU rises, and steps back down only once per 5-minute cooldown.

---

## 9. The Scale Cube (AKF)

A way to describe the three directions you can scale in:

| Axis | Meaning | Example |
|---|---|---|
| **X: clone** | Run identical copies behind a load balancer | 10 instances of the order service |
| **Y: split by function** | Different services for different capabilities | Order, Payment and Catalog services (microservices) |
| **Z: split by data** | Same code, each copy owns a subset of data | Shard by `customer_id`, or by region |

Most large systems use all three: services split by function (Y), each one cloned (X), with the busiest ones partitioned by data (Z).

---

## 10. Worked Scenario: From 1,000 to 10 Million Users

| Stage | Users | Architecture | Next bottleneck |
|---|---|---|---|
| 1 | ~1K | One Spring Boot app + PostgreSQL on one VM | Everything on one box: SPOF |
| 2 | ~10K | App and DB on separate servers; scale both up | Single app instance |
| 3 | ~100K | Load balancer + 2–3 stateless app instances, sessions in Redis, CDN for static files | DB reads |
| 4 | ~1M | Redis cache (cache-aside), 1–2 read replicas, autoscaling app tier | Slow work in requests, write load |
| 5 | ~5M | Kafka/RabbitMQ for async work (emails, reports), worker pools, split the busiest domains into services | DB write throughput and size |
| 6 | ~10M+ | Shard the busiest data (by `tenant_id` / `user_id`), multi-region deployment, CQRS read models, search index | Organizational and operational complexity |

Each step is driven by a **measured** bottleneck, not by anticipation.

---

## 11. Trade-offs

| Technique | Gains | Costs |
|---|---|---|
| Vertical scaling | Simple, no code change | Hard ceiling, SPOF, cost rises faster than capacity |
| Horizontal scaling | Near-unlimited, resilient | Stateless design required, more moving parts |
| Caching | Huge read offload, lower latency | Staleness, invalidation complexity, stampedes |
| Read replicas | Read scale, failover target | Replication lag, read-your-writes problems |
| Sharding | Write and storage scale | Cross-shard queries/transactions, resharding pain |
| Async / queues | Absorbs spikes, decouples | Eventual consistency, harder debugging, duplicates (need idempotency) |
| Microservices (Y-axis) | Independent scaling and deployment | Network calls, distributed data, operational overhead |
| Autoscaling | Pay for what you use | Cold starts, flapping, must protect downstream systems |

---

## 12. Anti-patterns

- **Scaling the wrong tier**: adding app pods while the database is saturated (Section 7).
- **Unbounded anything**: queues, thread pools, caches, result sets (`findAll()` without paging).
- **Hidden state**: in-memory sessions, local files, `static` maps used as caches.
- **Chatty services**: 50 synchronous calls per request; latency and failure rates multiply.
- **Premature sharding / microservices**: complexity before the load exists.
- **One shared database for all microservices**: the services scale, the database doesn't.
- **Retry storms**: every client retries at once with no backoff or jitter, multiplying the load on a struggling system.

---

## 13. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Externalized sessions | Spring Session (Redis / JDBC), or stateless JWT |
| Caching | Spring Cache (`@Cacheable`) with Caffeine (local) + Redis (shared) |
| Read/write routing | `AbstractRoutingDataSource`, `@Transactional(readOnly = true)` |
| Sharding | Apache ShardingSphere, Citus (PostgreSQL), Vitess (MySQL) |
| Async messaging | Spring for Apache Kafka, Spring AMQP (RabbitMQ), `@Async` for in-process work |
| Concurrency | Virtual threads, `CompletableFuture`, WebFlux for high fan-out |
| Resilience under load | Resilience4j: rate limiter, bulkhead, circuit breaker (Module 09) |
| Scheduled jobs on many nodes | ShedLock, Quartz (clustered) |
| Autoscaling | Kubernetes HPA, KEDA (scale on Kafka lag or queue depth) |
| Load testing | Gatling (Java DSL), JMeter, k6 |
| Metrics | Micrometer + Prometheus (Module 12) |

---

## 14. Design Checklist

- [ ] Expected **peak** QPS, read/write ratio, data growth per year? (See [back-of-the-envelope estimation](../back-of-the-envelope-estimation).)
- [ ] Are all app instances stateless? Where do sessions, files, locks and scheduled jobs live?
- [ ] What is the first bottleneck at 10× load, and what is the plan for it?
- [ ] Are reads cached? What is the invalidation strategy?
- [ ] Which flows can tolerate replica lag, and which need read-your-writes?
- [ ] What work can move off the request path onto a queue?
- [ ] Are all queues, pools and result sets bounded? What happens when they're full?
- [ ] What does autoscaling scale on? Can the database handle `maxReplicas` × pool size connections?
- [ ] Has it been load tested at the target peak?

---

## 15. Code Examples

All examples are plain Java 21 with JUnit 5 tests, so they run without Docker or external services. The in-memory stand-ins map to real infrastructure as noted in each class's Javadoc.

| Package | Scenario | Real-world equivalent |
|---|---|---|
| [`stateless`](src/main/java/com/sysdesign/scalability/stateless) | Local vs shared sessions behind a round-robin load balancer | Spring Session + Redis behind an ALB / Nginx |
| [`horizontal`](src/main/java/com/sysdesign/scalability/horizontal) | Throughput vs instance count, with and without a DB bottleneck | Scaling pods while HikariCP / DB saturates |
| [`laws`](src/main/java/com/sysdesign/scalability/laws) | Amdahl's Law and USL calculators | Capacity planning |
| [`replication`](src/main/java/com/sysdesign/scalability/replication) | Primary + replicas, replication lag, read-your-writes | `AbstractRoutingDataSource` with PostgreSQL replicas |
| [`sharding`](src/main/java/com/sysdesign/scalability/sharding) | `hash % N` routing and the cost of resharding | ShardingSphere, Citus |
| [`caching`](src/main/java/com/sysdesign/scalability/caching) | Cache-aside with hit-ratio stats and invalidation | `@Cacheable` + Redis |
| [`async`](src/main/java/com/sysdesign/scalability/async) | Bounded queue, worker pool, backpressure | Kafka/RabbitMQ consumers, `429` responses |
| [`autoscaling`](src/main/java/com/sysdesign/scalability/autoscaling) | Target-tracking autoscaler with cooldown | Kubernetes HPA |

### Run it

From `01-fundamentals/`:

```bash
mvn test                                   # run all tests
mvn -q compile -pl scalability
java -cp scalability/target/classes com.sysdesign.scalability.ScalabilityDemo
```

The demo prints each scenario in order: the 401 from a stateful instance, the throughput table, the USL peak, stale replica reads, 80% of keys moving on reshard, a 99% cache hit ratio, rejected burst traffic and autoscaler decisions.

---

## 16. Interview Questions

1. **What is the difference between scalability and performance?**
   Performance is how fast the system serves one request; scalability is whether it stays fast as load grows when you add resources.

2. **When would you scale vertically instead of horizontally?**
   For stateful components that are hard to distribute (especially the database) and as a first, cheap step. Scale horizontally for stateless tiers and when you need fault tolerance.

3. **Your API runs on 4 pods and is slow at peak. You add 8 more pods and it gets worse. Why?**
   The bottleneck is shared, usually the database. More pods mean more connections and more contention on it (the α and β terms in USL). Find the saturated resource first, then cache, add read replicas, move work to a queue or tune queries.

4. **How do you make a Spring Boot app stateless?**
   Externalize sessions (Spring Session + Redis, or JWT), move files to object storage, move caches to Redis, coordinate scheduled jobs (ShedLock), and use distributed locks instead of `synchronized` for cross-instance coordination.

5. **What problems do read replicas introduce, and how do you handle them?**
   Replication lag → stale reads. Handle it with read-your-writes routing, reading from the primary for critical flows, or waiting for the replica to reach a log position. Also plan for failover and promoting a replica.

6. **How do you choose a shard key?**
   High cardinality, even distribution, and present in most queries, so most requests hit a single shard. Avoid monotonically increasing keys (timestamps, sequential IDs) with range sharding: they create a hot shard.

7. **Why use consistent hashing instead of `hash % N`?**
   With `hash % N`, changing N moves most keys (80% when going from 4 to 5 shards). Consistent hashing moves only about 1/N of them.

8. **Why is an unbounded queue dangerous?**
   During a sustained spike it grows until the process runs out of memory, and latency for queued items becomes unbounded. A bounded queue rejects early (backpressure), so clients can retry or degrade gracefully.

9. **What metric would you autoscale a Java I/O-bound service on, and why not CPU?**
   Requests per second per pod, p95 latency, or queue depth / consumer lag. An I/O-bound service can be saturated (all threads blocked waiting) while CPU looks low.

10. **Explain Amdahl's Law and the USL in one sentence each.**
    Amdahl: the serial part of the work caps the speedup at 1/s. USL: coordination between nodes means throughput eventually *decreases* as nodes are added.

11. **Walk me through scaling a system from 1K to 10M users.**
    See Section 10. Driven by measured bottlenecks: separate tiers → stateless + load balancer → cache + replicas → async queues → sharding + multi-region.

---

## 17. References

- Martin Kleppmann, *Designing Data-Intensive Applications*, chapters 1, 5 and 6
- Alex Xu, *System Design Interview Vol. 1*, chapter 1, "Scale from Zero to Millions of Users"
- Martin L. Abbott & Michael T. Fisher, *The Art of Scalability* (AKF Scale Cube)
- Neil Gunther, *Guerrilla Capacity Planning* (Universal Scalability Law)
- Brendan Gregg, *The USE Method*: https://www.brendangregg.com/usemethod.html
- HikariCP, *About Pool Sizing*: https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing
- Kubernetes, *Horizontal Pod Autoscaling*: https://kubernetes.io/docs/tasks/run-application/horizontal-pod-autoscale/
- Microsoft, *Queue-Based Load Leveling pattern*: https://learn.microsoft.com/azure/architecture/patterns/queue-based-load-leveling
