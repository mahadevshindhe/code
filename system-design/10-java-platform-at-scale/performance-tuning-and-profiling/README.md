# Performance Tuning and Profiling

> Status: DONE. Notes only, no runnable code.

## 1. Concept

**Tuning** is a loop of measuring, finding the one current bottleneck, changing one thing and measuring again. **Profiling** is how you find that bottleneck inside a process.

| Tool type | Tells you | Example |
|---|---|---|
| **Metrics** | *That* something is slow, and since when | Micrometer, Prometheus |
| **Tracing** | *Which service or call* is slow | OpenTelemetry |
| **Profiling** | *Which code* uses CPU, memory or waits | JFR, async-profiler |
| **Load test** | *At what load* it becomes slow | Gatling, k6, JMeter |
| **Microbenchmark** | Which of two small pieces of code is faster | JMH |

```mermaid
flowchart LR
    M["Metrics<br/>p99 is up"] --> T["Trace<br/>pricing takes 80 %"] --> P["Profile<br/>JSON parsing is hot"] --> F["Fix"] --> L["Load test<br/>confirm"]
```

## 2. Why It Matters for an Architect

- **Performance is a requirement with numbers.** "Fast" cannot be tested. "p99 under 200 ms at 2,000 req/s" can.
- **Intuition is a poor guide.** Teams spend weeks on code that takes 2 % of the time.
- **Architecture sets the limit.** No JVM flag repairs 40 sequential remote calls or an N+1 query.
- **Faster code is cheaper.** Halving CPU per request can halve the instance count.

## 3. The Tuning Loop

```mermaid
flowchart TB
    G["1. Set a goal<br/>p99 below 200 ms at 2,000 req/s"] --> B["2. Baseline<br/>under realistic load"]
    B --> F["3. Find the bottleneck<br/>one resource limits you"]
    F --> H["4. Hypothesis<br/>predict the gain"]
    H --> C["5. Change one thing"]
    C --> M["6. Measure again"]
    M --> Q{"Goal reached?"}
    Q -->|no| F
    Q -->|yes| S["Stop. Record it.<br/>Guard it in CI"]
```

**Predict the gain first**, using Amdahl's Law. If a method uses 5 % of the time, making it infinitely fast gives at most 1 / 0.95 = 1.05×. If it uses 60 %, making it 3× faster gives 1 / (0.4 + 0.6/3) = **1.67×**.

> **Code:** [`ScalabilityLaws`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/laws/ScalabilityLaws.java) has `amdahlSpeedup` and `uslCapacity`, which also explains why adding threads can *reduce* throughput.

## 4. Scenario: "The Service Is Slow"

Look at CPU first. It splits the problem in two.

```mermaid
flowchart TB
    S["Latency is high"] --> C{"CPU use?"}
    C -->|"high"| C1{"Who uses it?"}
    C1 -->|"application code"| C2["CPU profile<br/>hot methods"]
    C1 -->|"GC threads"| C3["Allocation profile,<br/>heap size, leak"]
    C1 -->|"JIT, just after start"| C4["Warm-up"]
    C -->|"low"| W{"What are threads<br/>waiting for?"}
    W -->|"a connection"| W1["Pool too small,<br/>or held too long"]
    W -->|"remote call or SQL"| W2["Trace it. Fix the query,<br/>reduce calls, add cache"]
    W -->|"a lock"| W3["Contention profile"]
    C -->|"low, but container<br/>is throttled"| T["CPU limit too low"]
```

Low CPU with high latency means **waiting**, and it is the usual case in business services. A CPU profile shows nothing there; you need a wall-clock or wait profile.

| Resource | Utilisation | Saturation | Errors |
|---|---|---|---|
| CPU | `system.cpu.usage`, `process.cpu.usage` | Run queue, throttling | |
| Request threads | Busy threads | Requests queued | Rejections |
| Connection pool | `hikaricp.connections.active` | `hikaricp.connections.pending` | `hikaricp.connections.timeout` |
| Heap | Live set after GC | Pause time, GC CPU | `OutOfMemoryError` |

This table is Brendan Gregg's **USE method**: utilisation, saturation and errors for each resource.

## 5. Scenario: Little's Law Finds the Bottleneck

A service must handle 500 req/s. Each request holds a database connection for 60 ms. The pool has 20 connections.

```
needed   = 500 × 0.060 = 30 connections
possible = 20 / 0.060  = 333 req/s          → the pool is the bottleneck
```

The tempting fix is a pool of 40. First look at *why* each request holds a connection for 60 ms:

| Finding | Fix | Hold time | Connections at 500 req/s |
|---|---|---|---|
| Baseline | | 60 ms | 30 |
| 25 ms remote call inside the transaction | Move it out | 35 ms | 18 |
| N+1 query, 20 ms | Fetch join | 15 ms | **8** |

Now the original pool has plenty of headroom, and the database has *less* load instead of more.

> **Code:** `connectionsNeeded` in [`PoolExhaustion`](../../05-databases/jpa-hibernate-performance/src/main/java/com/sysdesign/jpa/PoolExhaustion.java), `maxThroughput` in [`QueueingMath`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/queueing/QueueingMath.java). N+1 is covered in [JPA / Hibernate Performance](../../05-databases/jpa-hibernate-performance).

## 6. Scenario: Profiling Production with JFR

**JDK Flight Recorder (JFR)** is built into the JVM. Its default settings are designed for about 1 % overhead, so it can run all the time, and you have data from *before* the incident.

```bash
# Always on: keep the last hour, at most 250 MB
java -XX:StartFlightRecording=maxage=1h,maxsize=250m,dumponexit=true,filename=/dumps/exit.jfr -jar app.jar

# During an incident: save what has been recorded
jcmd <pid> JFR.dump filename=/dumps/incident.jfr

# More detail for two minutes
jcmd <pid> JFR.start duration=2m settings=profile filename=/dumps/detail.jfr
```

Many questions are answered in the terminal with `jfr view`:

| Question | Command |
|---|---|
| Which methods use CPU? | `jfr view hot-methods app.jfr` |
| Who allocates? | `jfr view allocation-by-site app.jfr` |
| How long are GC pauses? | `jfr view gc-pauses app.jfr` |
| Which locks are contended? | `jfr view contention-by-site app.jfr` |
| Are virtual threads pinned? | `jfr view pinned-threads app.jfr` |
| Is the container throttled? | `jfr view container-cpu-throttling app.jfr` |

Output from a small test program that builds strings:

```
Method                                               Samples Percent
---------------------------------------------------- ------- -------
java.lang.String.<init>(byte[])                          452  62.43%
java.lang.String.<init>(Charset, byte[], int, int)        81  11.19%
```

**JDK Mission Control** opens the same file with a graphical view.

A custom event puts business meaning next to JVM data, at almost no cost while disabled:

```java
@Name("shop.PriceLookup")
@Label("Price Lookup")
@Category("Shop")
@StackTrace(false)
class PriceLookupEvent extends Event {
    @Label("SKU") String sku;
    @Label("Cache Hit") boolean cacheHit;
}

Price priceOf(String sku) {
    var event = new PriceLookupEvent();
    event.begin();
    Price cached = cache.get(sku);
    try {
        return cached != null ? cached : repository.load(sku);
    } finally {
        event.end();
        if (event.shouldCommit()) {          // enabled and longer than the threshold
            event.sku = sku;
            event.cacheHit = cached != null;
            event.commit();
        }
    }
}
```

Recordings can contain system properties, environment variables and host names. Treat them as confidential.

## 7. Reading a Flame Graph

**async-profiler** (Linux and macOS) samples CPU, allocations, locks or wall-clock time and draws flame graphs.

```bash
asprof -d 30 -e cpu   -f cpu.html   <pid>    # what is running
asprof -d 30 -e alloc -f alloc.html <pid>    # who allocates
asprof -d 30 -e wall  -t -f wall.html <pid>  # running and waiting, per thread
```

```mermaid
flowchart BT
    A["handleRequest<br/>100 %"] --> B["OrderService.price<br/>70 %"]
    A --> C["writeJson<br/>30 %"]
    B --> D["Pattern.compile<br/>55 %: wide top, start here"]
    B --> E["lookup<br/>15 %"]
```

- **Width** is the share of samples, so it is time. **Height** is only call depth.
- Horizontal order is **not** time.
- Look for wide boxes with **nothing on top**: that code itself uses the time. Here a regular expression is compiled on every request. Making it a `static final Pattern` can remove most of the 55 %.

## 8. Scenario: A Load Test You Can Trust

| Test | Load | Finds |
|---|---|---|
| **Smoke** | Minimal | Broken scripts |
| **Load** | Expected peak | Whether the SLO holds |
| **Stress** | Rising until failure | The limit, and how it fails |
| **Soak** | Peak for hours | Leaks, pool exhaustion |
| **Spike** | Sudden jump | Autoscaling, warm-up |

Common reasons for a misleading result:

- **Coordinated omission.** A closed-loop generator waits for slow answers and sends *less* load exactly then. Use a constant arrival rate.
- **Reporting averages.** Use p50, p95, p99 and maximum.
- **Averaging percentiles over instances.** That number means nothing. Combine histograms.
- **Tiny test data.** With 1,000 rows every query is fast.
- **No warm-up.** The first minutes measure the interpreter.
- **The generator is the bottleneck.** Watch its CPU too.

> **Code:** [`LatencyStats`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/percentiles/LatencyStats.java) shows how a mean hides the tail. The open and closed models are explained in [Latency vs Throughput](../../01-fundamentals/latency-vs-throughput).

## 9. Where the Big Wins Usually Are

Work from the top. Each step down usually gives less.

| Order | Level | Examples |
|---|---|---|
| 1 | **Do less** | Remove calls, page results, cache, precompute |
| 2 | **Database** | Missing index, N+1, long transactions |
| 3 | **Remote calls** | Parallel instead of sequential, batching, connection reuse |
| 4 | **Concurrency** | Pool sizes, lock scope, [virtual threads](../concurrency-and-virtual-threads) |
| 5 | **Code** | Hot loops, regular expressions, serialization, allocation |
| 6 | **JVM** | Heap size, [collector](../jvm-internals-and-gc) |

> **Code:** [`ConnectionReuse`](../../02-networking-and-apis/http-https-tls/src/main/java/com/sysdesign/http/reuse/ConnectionReuse.java) for step 3, and [`BatchCostModel`](../../01-fundamentals/latency-vs-throughput/src/main/java/com/sysdesign/latency/batching/BatchCostModel.java) for the latency cost of batching.

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| JFR vs async-profiler | Built in, always on, many event types | Great flame graphs, native frames; extra install and permissions |
| Tune vs scale out | Lower running cost; engineering time | Quick; multiplies waste and hits shared limits |
| Cache vs optimise the query | Large gain; stale data, invalidation | Always correct; limited gain |
| Batch vs immediate | Higher throughput | Lower latency for each item |
| Fast code vs readable code | Justified on proven hot paths | The right default elsewhere |

## 11. Anti-patterns

- **Tuning without a goal.** You never know when to stop.
- **Changing five things at once.**
- **Starting with GC flags.** GC is often blamed and rarely the root cause.
- **Timing code with `System.nanoTime()` in a loop.** The JIT may remove or specialise it. Use JMH.
- **Trusting a microbenchmark for system decisions.** 20 ns do not matter beside a 5 ms query.
- **Profiling an idle or developer environment.**
- **Raising pool sizes as a reflex.** It often moves the queue to the database.
- **Optimising the average while users complain about p99.**

## 12. Java / Spring Toolkit

```yaml
management:
  endpoints.web.exposure.include: health,prometheus
  metrics.distribution:
    percentiles-histogram.http.server.requests: true    # p99 can be combined across instances
    slo.http.server.requests: 100ms,200ms,500ms
```

```java
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class SplitBenchmark {
    private static final Pattern COMMA = Pattern.compile(",\\s*");
    private final String input = "red, green, blue";

    @Benchmark public String[] compiledEachTime() { return Pattern.compile(",\\s*").split(input); }
    @Benchmark public String[] precompiled()      { return COMMA.split(input); }
}
```

Return the result, as here, so that the JIT cannot remove the work.

| Need | Tool |
|---|---|
| Thread dump | `jcmd <pid> Thread.print`; take three, 5 s apart, and compare |
| Slow SQL | Database statistics such as `pg_stat_statements`, `EXPLAIN ANALYZE` |
| Leaking connections | `spring.datasource.hikari.leak-detection-threshold` |
| Heap analysis | Eclipse Memory Analyzer (MAT) |
| CI guard | Short load test with thresholds on p99 and errors |

## 13. Design Checklist

- [ ] Performance goals name a percentile, a load and a data volume
- [ ] There is a baseline from a production-like environment
- [ ] Histograms exist for every endpoint and dependency
- [ ] Pool usage *and* waiting are visible on dashboards
- [ ] JFR runs continuously, and people know how to dump it
- [ ] Recordings and dumps are stored with restricted access
- [ ] Load tests use a constant arrival rate and realistic data
- [ ] The breaking point and the way it fails are known
- [ ] Each change was measured alone, and the result written down
- [ ] A regression check runs in the pipeline

---

## 14. Interview Questions

1. **p99 went from 200 ms to 2 s. What do you do?**
   Check what changed and when. Use traces to find the slow hop, then CPU: high leads to a profile, low to waiting on pools, locks or remote calls. Mitigate first, for example by rolling back.

2. **CPU is at 15 % and latency is high. Why?**
   Threads are waiting: for a connection, SQL, a remote call or a lock. Also check CPU throttling of the container.

3. **How do you profile safely in production?**
   JFR with default settings runs continuously with little overhead. Dump it during the incident and protect the file.

4. **How do you read a flame graph?**
   Width is the share of samples, height is call depth. Look for wide boxes with nothing above them.

5. **Why not use the average?**
   It hides the tail. Many requests per page view mean that most users meet the p99.

6. **What is coordinated omission?**
   The load generator pauses while the system is slow, so it measures too few bad requests. Use an open model.

7. **Would you double the connection pool?**
   Only after asking why connections are held so long. Shorter holding times reduce load, while a larger pool increases it.

8. **When do you stop tuning?**
   When the goal is met with headroom at expected peak. Further work costs more than it returns.

---

## 15. References

- Brendan Gregg, *Systems Performance* (2nd ed., 2020), and *The USE Method* (brendangregg.com)
- Scott Oaks, *Java Performance* (2nd ed., 2020)
- Gil Tene, *How NOT to Measure Latency* (talk)
- async-profiler (github.com/async-profiler/async-profiler)
- *JDK Flight Recorder* and *JDK Mission Control* documentation (docs.oracle.com)
- OpenJDK JMH and its samples (github.com/openjdk/jmh)
