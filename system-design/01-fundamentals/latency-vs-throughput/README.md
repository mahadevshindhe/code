# Latency vs Throughput

> Status: DONE · Module 01 – Fundamentals · Code: [`src/main/java/com/sysdesign/latency`](src/main/java/com/sysdesign/latency)

## 1. Concept

| Term | Definition | Unit | Analogy (highway) |
|---|---|---|---|
| **Latency** | Time for **one** request from start to finish | ms, µs | How long one car takes to drive from A to B |
| **Throughput** | How many requests the system completes **per unit of time** | req/s, msgs/s, MB/s | How many cars pass a point per hour |
| **Bandwidth** | The **maximum** possible throughput of a link or resource | Gbps | Number of lanes × speed limit |
| **Concurrency** | Requests **in progress** at the same moment | count | Cars on the road right now |
| **Response time** | Latency as the client sees it: queueing + service time + network | ms | Trip time including the traffic jam |
| **Service time** | Time actually spent working on a request, excluding waiting | ms | Driving time on an empty road |

They are related but **not** inverses. You can have:
- **Low latency, low throughput**: one very fast single-threaded server.
- **High latency, high throughput**: a batch system that processes a million rows per run but takes an hour.
- **Both good**: the goal; achieved by parallelism, caching, and keeping utilization below saturation.

---

## 2. Why It Matters for an Architect

- Requirements arrive as both: "p99 under 200 ms **at** 5,000 req/s". One without the other is meaningless. 10 ms at 1 req/s says nothing about 5,000 req/s.
- Many design decisions trade one for the other: **batching, buffering, compression, async processing, replication acknowledgements, consistency level.**
- Users feel **latency**; the business pays for **throughput** (cost per request). You have to explain that trade-off in both languages.

---

## 3. Measuring Latency Correctly: Percentiles

**Never use the average for latency.** It hides the users who suffer.

```
n=10000 mean=23.5 p50=12 p95=15 p99=331 p99.9=1884 max=1991 (ms)
```

The mean (23.5 ms) looks healthy. p99 shows that 1 in 100 requests takes over 300 ms, and p99.9 nearly 2 seconds.

| Percentile | Meaning | Use |
|---|---|---|
| p50 (median) | Typical experience | Baseline, regression detection |
| p95 / p99 | The slow-but-common experience | **SLOs**, capacity planning |
| p99.9 / max | Worst cases: GC pauses, timeouts, retries | Debugging, timeouts |

Why the tail matters more than it seems:
- A user session makes **many** requests. With 100 requests per page view, almost every user hits the p99 at least once.
- Your **most valuable** users often have the slowest requests (biggest carts, most data).
- Percentiles **cannot be averaged** across instances. Aggregate histograms instead (Micrometer `publishPercentileHistogram()` + Prometheus `histogram_quantile`).

**Coordinated omission**: load generators that wait for a response before sending the next request stop sending while the server is stalled, so they under-count the slow period. Use tools that keep a constant request rate (Gatling open model, wrk2, k6 `constant-arrival-rate`).

> **Code:** [`percentiles/LatencyStats`](src/main/java/com/sysdesign/latency/percentiles/LatencyStats.java)

---

## 4. Little's Law: The Link Between Them

```
L = λ × W
concurrency = throughput × latency
```

This holds for any stable system: a thread pool, a connection pool, a queue, or a whole service.

**Sizing pools:**
- 2,000 req/s × 50 ms = **100** requests in flight → you need at least 100 threads (or DB connections, if each request holds one).
- A fixed pool of 200 threads at 50 ms per request supports at most **4,000 req/s**.

**Why a slow dependency takes you down:** if the downstream service slows from 50 ms to 500 ms, the same 200 threads now support only **400 req/s**. Incoming requests queue, then time out, and the failure spreads. That is why timeouts, bulkheads and circuit breakers exist (Module 09), and why virtual threads help I/O-bound Java services: they make L (concurrency) cheap.

> **Code:** [`queueing/QueueingMath`](src/main/java/com/sysdesign/latency/queueing/QueueingMath.java), `concurrencyNeeded` and `maxThroughput`

---

## 5. Latency vs Utilization: The Hockey Stick

As a resource gets busier, requests wait in a queue. For a simple queue (M/M/1), response time is `W = S / (1 − ρ)`, where S is the service time and ρ the utilization:

| Utilization | Response time (S = 10 ms) |
|---|---|
| 10% | 11 ms |
| 50% | 20 ms |
| 70% | 33 ms |
| 80% | 50 ms |
| 90% | **100 ms** |
| 95% | 200 ms |
| 99% | **1,000 ms** |

```
latency
  │                                 │
  │                                │
  │                              _/
  │                         __--
  │__________________-----
  └───────────────────────────────────── utilization
  0%                    70%        100%
```

**Implications:**
- Plan capacity for **60–70%** utilization at peak, not 100%. The headroom is what keeps latency flat.
- Maximum throughput and good latency don't happen at the same time. Pushing a system to its maximum throughput means accepting very high latency.
- This is why autoscaling targets ~60% CPU, and why load tests should find the "knee" of the curve, not just the maximum.

---

## 6. Tail Latency Amplification (Fan-out)

When one user request calls many backends in parallel (microservices, scatter-gather search, sharded queries), the request is as slow as the **slowest** backend.

```
P(user request is slow) = 1 − (1 − p)^n
```

| Fan-out (n) | Each backend slow 1% of the time → user requests slow |
|---|---|
| 1 | 1% |
| 10 | 9.6% |
| 50 | 39.5% |
| 100 | **63.4%** |

So at scale, the **p99 of a backend becomes the median of the user experience**. Techniques (from Google's *The Tail at Scale*):

| Technique | How | Cost |
|---|---|---|
| **Hedged requests** | If no reply by ~p95, send a second copy to another replica; use the first answer | ~5% extra load; idempotent reads only |
| **Tied requests** | Send to two replicas; the first to start cancels the other | Needs cancellation support |
| **Timeouts + partial results** | Return what arrived in time (e.g. search results without one shard) | Degraded but fast answers |
| **Reduce fan-out** | Denormalize, cache aggregates, use a BFF that pre-composes | Data duplication |
| **Fix the tail at the source** | GC tuning, avoiding head-of-line blocking, separate pools for slow work | Engineering effort |

> **Code:** [`fanout/FanOutClient`](src/main/java/com/sysdesign/latency/fanout/FanOutClient.java): `hedged()` turns a 1-second slow attempt into ~80–120 ms by sending a backup after 50 ms.

---

## 7. Sequential vs Parallel Calls

Calling 3 independent services (80 ms, 120 ms, 100 ms):

| Approach | Latency | Code |
|---|---|---|
| Sequential | 80 + 120 + 100 = **300 ms** | `a(); b(); c();` |
| Parallel | max(80, 120, 100) = **120 ms** | `CompletableFuture.supplyAsync(...)` on virtual threads, structured concurrency, WebClient `Mono.zip` |

Throughput is unchanged (the same work is done), but latency drops to that of the slowest call. **Only parallelize calls that are independent**; if b needs a's result, they stay sequential.

Watch for: the extra concurrency it creates downstream (each user request now holds 3 connections at once), and the need for a timeout on **each** call.

---

## 8. Batching: Trading Latency for Throughput

Every call has a fixed overhead (network round trip, transaction commit, fsync). Batching spreads it over many items.

Model: 5 ms overhead per call, 0.1 ms per item, 1,000 items/s arriving:

| Batch size | Throughput per sender | Avg item latency |
|---|---|---|
| 1 | 196 items/s | 5.1 ms |
| 10 | 1,667 items/s | 10.5 ms |
| 100 | 6,667 items/s | 64.5 ms |
| 500 | 9,091 items/s | **304.5 ms** |

46× more throughput costs 60× more latency. The right batch size depends on the latency budget.

**Size + linger** gives the best of both: flush when the batch is full (high load → high throughput) **or** when a short timer expires (light load → bounded latency).

| Where | Throughput knob | Latency knob |
|---|---|---|
| Kafka producer | `batch.size` | `linger.ms` |
| JDBC / Hibernate | `hibernate.jdbc.batch_size`, `addBatch()` | Flush on transaction commit |
| HTTP | Bulk endpoints (`POST /items:batch`) | Client-side buffer timeout |
| Logging | Async appenders with a buffer | Flush interval |
| TCP | Nagle's algorithm | `TCP_NODELAY` disables it for low latency |

> **Code:** [`batching/BatchCostModel`](src/main/java/com/sysdesign/latency/batching/BatchCostModel.java), [`batching/MicroBatcher`](src/main/java/com/sysdesign/latency/batching/MicroBatcher.java) (1,000 items in 10 calls)

---

## 9. Other Latency/Throughput Trade-offs

| Decision | Favors latency | Favors throughput |
|---|---|---|
| Replication ack | Async (`acks=1`) | — (sync `acks=all` costs latency for durability) |
| Compression | Off for small payloads | On: less bandwidth, more CPU |
| Processing model | Synchronous request/response | Async queue + workers |
| Threading | One request per thread, low queueing | Larger pools, higher utilization |
| GC | ZGC / Shenandoah (short pauses) | Parallel GC (max throughput, long pauses) |
| Persistence | Write to memory, flush later | Group commit, larger fsync batches |
| Network | Keep-alive, HTTP/2, connection pools | Bulk transfers, larger buffers |

---

## 10. Where Latency Comes From in a Java Service

| Source | Typical cost | Fix |
|---|---|---|
| Network round trip in a datacenter | 0.5 ms | Fewer calls, batching, co-location |
| Cross-region round trip | 50–150 ms | Serve from the nearest region, CDN, async replication |
| TLS handshake | 1–2 round trips | Keep-alive, connection pools, TLS session resumption |
| DB query without an index | 10 ms – seconds | Indexes, query plans (Module 05) |
| Waiting for a pool connection | 0 – timeout | Size pools with Little's Law, find slow queries |
| GC pause | 1 ms (ZGC) – seconds (bad heap sizing) | Right collector, less allocation |
| JIT warm-up after deploy | first 1–2 minutes are slower | Warm-up traffic, CDS/AppCDS, CRaC, native images |
| Serialization (JSON) | µs – ms for large payloads | Smaller payloads, pagination, binary formats (protobuf) |
| Lock contention | Unbounded under load | Avoid shared hot locks; partition state |
| Logging in the request path | Synchronous I/O | Async appenders, less logging at INFO |

---

## 11. Anti-patterns

- **Reporting averages** in dashboards and SLOs.
- **Averaging percentiles** across pods (`avg(p99)` is not the p99).
- **Load testing with a closed model** and concluding the system is fine (coordinated omission).
- **No timeouts** on outbound calls: a slow dependency exhausts your threads (Little's Law).
- **Running at 90%+ utilization** to save money, then wondering why latency spikes.
- **Retrying immediately** without backoff: adds throughput load exactly when the system is slowest.
- **Unbounded fan-out**: N+1 calls to a service in a loop.

---

## 12. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Latency histograms | Micrometer `Timer` with `publishPercentileHistogram()`, `@Timed`, HdrHistogram |
| Parallel calls | `CompletableFuture` + virtual threads, structured concurrency (`StructuredTaskScope`), WebClient `Mono.zip` |
| Timeouts | `RestClient`/`WebClient` timeouts, `CompletableFuture.orTimeout`, Resilience4j `TimeLimiter` |
| Batching | Kafka `linger.ms`/`batch.size`, `JdbcTemplate.batchUpdate`, `hibernate.jdbc.batch_size` |
| Load testing | Gatling (open model), k6, wrk2 |
| Profiling | JFR, async-profiler, JMC (Module 10) |
| Tracing where time goes | OpenTelemetry (Module 12) |

---

## 13. Code Examples

| Package | Scenario |
|---|---|
| [`percentiles`](src/main/java/com/sysdesign/latency/percentiles) | p50/p95/p99/p99.9 vs mean; the mean hides a 2-second outlier |
| [`queueing`](src/main/java/com/sysdesign/latency/queueing) | Little's Law pool sizing, utilization curve, fan-out tail amplification |
| [`batching`](src/main/java/com/sysdesign/latency/batching) | Throughput/latency model per batch size; a size + linger micro-batcher |
| [`fanout`](src/main/java/com/sysdesign/latency/fanout) | Sequential vs parallel calls on virtual threads; hedged requests |

### Run it

From `01-fundamentals/`:

```bash
mvn test -pl latency-vs-throughput
java -cp latency-vs-throughput/target/classes com.sysdesign.latency.LatencyDemo
```

---

## 14. Interview Questions

1. **What is the difference between latency and throughput? Can you improve one and hurt the other?**
   Latency is the time per request; throughput is requests per second. Batching, buffering and higher utilization raise throughput but increase latency.

2. **Why do we use p99 instead of the average?**
   The average hides outliers. p99 describes the slow experiences that real users regularly hit, especially when one page makes many requests.

3. **Your service handles 3,000 req/s at 40 ms. How many threads do you need?**
   Little's Law: 3,000 × 0.04 = 120 concurrent requests, so at least 120 threads plus headroom (e.g. 150–200), assuming the work is blocking.

4. **Why does latency spike when CPU goes from 80% to 95%?**
   Queueing: response time is proportional to 1/(1 − utilization). Going from 80% to 95% multiplies the waiting time by 4.

5. **A page calls 50 microservices. Each has p99 = 100 ms. What is the page's p99?**
   Much worse than 100 ms: with 50 calls, about 40% of page loads include at least one call at or above its p99. Fix with hedging, timeouts and partial results, or lower fan-out.

6. **How do hedged requests work, and when shouldn't you use them?**
   Send a second request if the first hasn't answered by about p95; use whichever answers first. Don't use them for non-idempotent operations, or when the system is already overloaded (they add load).

7. **How does Kafka trade latency for throughput?**
   `linger.ms` and `batch.size` group records into batches (higher throughput, more latency); `acks=all` waits for replicas (durability at the cost of latency); compression trades CPU for bandwidth.

8. **What is coordinated omission?**
   A load tester that waits for each response before sending the next request stops sending during stalls, so it under-reports latency. Use constant-arrival-rate load generators.

9. **How do virtual threads change the latency/throughput picture?**
   They don't make a single request faster, but they make high concurrency cheap. Per Little's Law, a blocking I/O service can then sustain much more throughput at the same latency.

---

## 15. References

- Jeff Dean & Luiz André Barroso, *The Tail at Scale*, Communications of the ACM, 2013
- Martin Kleppmann, *Designing Data-Intensive Applications*, chapter 1 ("Describing Performance")
- Gil Tene, *How NOT to Measure Latency* (talk), on coordinated omission
- John D. C. Little, *A Proof for the Queuing Formula L = λW*, 1961
- Micrometer, *Timers and histograms*: https://docs.micrometer.io/micrometer/reference/concepts/timers.html
- Kafka producer configs `linger.ms` / `batch.size`: https://kafka.apache.org/documentation/#producerconfigs
