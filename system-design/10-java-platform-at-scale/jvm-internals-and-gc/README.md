# JVM Internals and GC

> Status: DONE. Notes only, no runnable code.

## 1. Concept

The JVM turns bytecode into machine code while it runs, and manages memory for you. Both have a cost that appears at scale: **warm-up** and **garbage collection (GC)**.

```mermaid
flowchart LR
    CLS["Class files"] --> CL["Class loader"] --> INT["Interpreter<br/>starts at once, slow"]
    INT -->|"method is called often"| C1["C1 compiler<br/>quick code + profiling"]
    C1 -->|"method is hot"| C2["C2 compiler<br/>optimised code"]
    C2 -.->|"assumption broken:<br/>deoptimise"| INT
    C1 --> CC[("Code cache")]
    C2 --> CC
```

| Area | Holds | Limited by |
|---|---|---|
| **Heap** | Objects | `-Xmx` or `-XX:MaxRAMPercentage` |
| **Metaspace** | Class metadata | `-XX:MaxMetaspaceSize` (unlimited by default) |
| **Code cache** | Compiled code | `-XX:ReservedCodeCacheSize` (about 240 MB) |
| **Thread stacks** | One stack per platform thread | `-Xss` × thread count |
| **Direct memory** | NIO and Netty buffers | `-XX:MaxDirectMemorySize` (defaults to the maximum heap size) |
| **GC structures** | Region tables, mark bitmaps | Depends on collector and heap size |

Virtual thread stacks are different: they live **on the heap** while the thread is parked.

## 2. Why It Matters for an Architect

- **Memory limits cost money and cause outages.** Setting heap equal to the container limit is a common reason for `OOMKilled` pods.
- **The collector decides your tail latency.** Pauses land directly in p99 and p99.9.
- **Instance size is a design decision.** A 0.5-CPU pod gets a different collector, fewer JIT threads and a slower start than a 4-CPU pod.
- **Warm-up affects autoscaling.** A new instance is slow at first, exactly when you added it because of high load.

## 3. How Generational GC Works

Most objects die young. So the heap is split, and the young part is collected often and cheaply.

```mermaid
flowchart LR
    NEW["new Order()"] --> EDEN["Eden"]
    EDEN -->|"dead: costs nothing"| GONE["Space reused"]
    EDEN -->|"alive: copied"| SURV["Survivor"]
    SURV -->|"survives several<br/>collections"| OLD["Old generation"]
    OLD -->|"collected less often,<br/>mostly concurrently in G1 and ZGC"| GONE
```

What follows from this:

- A young collection costs roughly the amount of **live** data, not garbage. Short-lived objects are cheap.
- Objects that live for a *medium* time are the expensive kind: they are copied, promoted, and then die in the old generation. Large request buffers and short-TTL caches behave this way.
- **Allocation rate** sets how *often* GC runs. **Live set** sets how *much* each full cycle must do.

> **A leak in Java** is an object you no longer need but still reference: a static map, an unbounded cache, a listener never removed. Look at heap use *after* each old-generation cycle. If that floor keeps rising, you have a leak.

## 4. Scenario: The Container Memory Budget

By default the JVM uses only **25 %** of container memory as maximum heap. In a 2 GiB pod that is 512 MiB, and the rest is mostly wasted. Teams then overcorrect to `-Xmx2g`, and the pod is killed.

A worked budget for a **2 GiB** pod with `-XX:MaxRAMPercentage=70` (typical figures; measure your own):

| Part | MiB |
|---|---|
| Heap (70 %) | 1,434 |
| Metaspace | 150 |
| Code cache | 100 |
| Platform threads, about 60 | 60 |
| Direct buffers | 64 |
| GC and JVM internals | 80 |
| **Total** | **1,888** |
| **Headroom** | **160** |

```mermaid
flowchart TB
    A["Memory problem"] --> B{"What do you see?"}
    B -->|"OutOfMemoryError:<br/>Java heap space"| C["Heap too small or a leak<br/>take a heap dump"]
    B -->|"OutOfMemoryError:<br/>Metaspace"| D["Class loader leak or<br/>limit too low"]
    B -->|"OOMKilled, exit 137,<br/>no Java error"| E["Total process memory exceeded<br/>the container limit"]
    E --> F["Compare heap with resident memory<br/>use Native Memory Tracking"]
```

```bash
# Start with -XX:NativeMemoryTracking=summary (adds some overhead), then:
jcmd <pid> VM.native_memory summary
```

**The 32 GB step.** Up to about 31 GB of heap the JVM uses 4-byte *compressed* references. `-Xmx32g` turns that off, so references double in size and a 32 GB heap can hold *less* than a 31 GB one. Stay at 31 GB or below, or go well above.

## 5. Scenario: Choosing a Collector

| Collector | Optimises | Pauses | Good for |
|---|---|---|---|
| **Serial** | Footprint | Long on big heaps | Under 2 CPUs, small heaps, CLIs |
| **Parallel** | Throughput | Long, stop-the-world | Batch jobs where pauses do not matter |
| **G1** (default on servers) | Balance | Target 200 ms, often much less | Most services |
| **ZGC** | Latency | Typically under 1 ms, independent of heap size | Strict p99.9, large heaps |
| **Shenandoah** | Latency | Low | Like ZGC, in OpenJDK builds that include it |

```mermaid
flowchart TB
    S{"Is there a pause-time<br/>problem you measured?"} -->|no| G1["Keep G1"]
    S -->|yes| T{"Are pauses caused by<br/>allocation or a leak you can fix?"}
    T -->|yes| FIX["Fix the code first"]
    T -->|no| U{"Spare CPU and memory?"}
    U -->|yes| Z["Try ZGC, compare p99.9<br/>and cost per request"]
    U -->|no| ADD["Add headroom first:<br/>ZGC needs it"]
```

A small run on JDK 25: 1 GB heap, up to about 300 MB live, one thread allocating flat out for 12 s.

| Collector | Work done | Median pause | Longest pause | Total paused |
|---|---|---|---|---|
| Parallel | 7.8 M ops | 48 ms | 282 ms | 4,809 ms |
| G1 | **8.6 M ops** | 26 ms | 146 ms | 3,768 ms |
| ZGC | 4.6 M ops | **0.04 ms** | **0.4 ms** | **8 ms** |

ZGC almost removed the pauses and did about half the work, because it works concurrently and needs headroom. This is a deliberately hostile, single run: a normal service allocates far less and the gap is smaller. The lesson is the **direction** of the trade, not the size.

> **Small pods surprise people.** With one available CPU the JVM picks **Serial**, not G1. The JDK's rule for a "server-class" machine is at least 2 CPUs and roughly 1.8 GB. A CPU limit of `1000m` or less counts as one CPU. If you want G1 there, set `-XX:+UseG1GC` explicitly.

## 6. Scenario: The Autoscaled Pod That Makes Things Worse

Traffic doubles and three new pods start. Each runs interpreted code with cold caches and empty connection pools, but the load balancer sends it a full share at once. Its latency is terrible, so p99 gets *worse* after scaling out.

| Defence | How |
|---|---|
| **Warm up before readiness** | Exercise main paths before reporting ready. See [Production Readiness](../spring-boot-production-readiness) |
| **Slow start** | The load balancer ramps up the new instance's share |
| **AOT cache** (JDK 24+) | Reuses class loading and linking from a training run |
| **CPU headroom at start** | JIT compilation competes with requests; a tight CPU limit slows both |
| **Native image** (GraalVM) | Starts in tens of milliseconds, at the price of closed-world limits and lower peak performance in some workloads |

> **Code:** `slowStartWeight` in [`HealthChecker`](../../03-load-balancing-and-proxies/load-balancers/src/main/java/com/sysdesign/lb/health/HealthChecker.java) ramps a new backend's weight; [`TargetTrackingAutoscaler`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/autoscaling/TargetTrackingAutoscaler.java) shows the scaling side.

```bash
# JDK 25: training run writes the cache, later runs use it
java -XX:AOTCacheOutput=app.aot -jar app.jar
java -XX:AOTCache=app.aot       -jar app.jar
```

Use the same JDK build and the same class path for both runs.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| G1 vs ZGC | Higher throughput; pauses of milliseconds to hundreds | Tiny pauses; more CPU and memory headroom |
| Large heap vs many pods | Fewer instances; bigger blast radius | Isolation, easy scaling; JVM overhead repeated per pod |
| `-Xms` = `-Xmx` vs growing heap | Predictable, no resizing | Lower idle memory |
| JIT vs native image | Best peak performance, full dynamic features | Fast start, small footprint; slow builds |
| On-heap vs off-heap cache | Simple, fast; adds to the live set | No GC cost; serialization and manual limits |

## 8. Anti-patterns

- **Heap equal to the container limit.** Nothing is left for the other areas.
- **Copying a page of GC flags from a blog.** Many are obsolete or fight G1's own tuning. Start with heap size and at most a pause target.
- **Calling `System.gc()`.** With most collectors it forces a full collection.
- **Unbounded in-memory caches.** Use a size limit; see [Cache Eviction Policies](../../04-caching/cache-eviction-policies).
- **Setting a very low pause target**, such as 10 ms with G1. It shrinks the young generation, so GC runs constantly and throughput falls.
- **Object pooling for ordinary objects.** It keeps them alive and makes GC work harder. Pool only expensive resources such as connections.
- **Changing collectors without a baseline.**

## 9. Java Toolkit

A sensible starting point for a containerised service:

```dockerfile
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 \
  -XX:+UseG1GC \
  -XX:+ExitOnOutOfMemoryError \
  -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/dumps \
  -Xlog:gc*:file=/logs/gc.log:time,uptime,level,tags:filecount=5,filesize=20m"
```

Mount `/dumps` and `/logs` as volumes, or the evidence disappears with the container. A heap dump holds everything in memory, **including passwords and personal data**, so restrict access to it.

| Version | Change |
|---|---|
| 21 | Generational ZGC, opt-in with `-XX:+ZGenerational` |
| 24 | Non-generational ZGC removed: use only `-XX:+UseZGC` |
| 24 | AOT cache |
| 25 | `-XX:+UseCompactObjectHeaders` is a product option (off by default): 8-byte headers mean a smaller live set |

| Need | Command |
|---|---|
| Which defaults apply here? | `java -XX:+PrintFlagsFinal -version` |
| Heap summary | `jcmd <pid> GC.heap_info` |
| What fills the heap? | `jcmd <pid> GC.class_histogram` |
| Heap dump | `jcmd <pid> GC.heap_dump /dumps/heap.hprof` |
| Pauses from a recording | `jfr view gc-pauses app.jfr` |

The histogram and the heap dump both pause the application. Take the instance out of rotation first.

## 10. Design Checklist

- [ ] Heap is a percentage of the container limit, with a written budget for the rest
- [ ] Memory request equals memory limit, so the pod is not evicted for bursting
- [ ] The collector is set explicitly, or you know which one the JVM picks
- [ ] GC logs are on and survive a restart
- [ ] Heap use after old-generation cycles is monitored
- [ ] The JVM exits on `OutOfMemoryError`, and the dump location is a protected volume
- [ ] In-memory caches have a size limit
- [ ] Warm-up is measured and happens before readiness
- [ ] Heap is not between 32 GB and about 40 GB
- [ ] GC changes were compared under a realistic load test

---

## 11. Interview Questions

1. **A pod is `OOMKilled` but there is no `OutOfMemoryError`. Why?**
   The kernel killed the process because total memory exceeded the container limit. The heap may be fine. Check heap percentage, threads, direct buffers and metaspace.

2. **G1 or ZGC?**
   G1 unless a measured pause problem hurts the SLO. ZGC gives sub-millisecond pauses but costs CPU and memory headroom.

3. **Allocation rate vs live set?**
   Allocation rate determines how often GC runs. The live set determines how much work a cycle has, and the minimum heap.

4. **How do you recognise a memory leak?**
   The heap floor after old-generation collections keeps rising. Compare two heap dumps and find what holds the references.

5. **Why can a 32 GB heap hold less than a 31 GB one?**
   Compressed references are switched off, so every reference takes 8 bytes instead of 4.

6. **Why is a new instance slow?**
   Interpreted code, cold caches and empty pools. Warm up before readiness and ramp traffic.

7. **What does the JVM choose in a one-CPU container?**
   Serial GC, and a maximum heap of 25 % of memory. Both are often wrong for a service.

8. **How do you reduce GC pressure without touching flags?**
   Allocate less on hot paths, stream large results instead of loading them, bound caches and page queries.

---

## 12. References

- *HotSpot Virtual Machine Garbage Collection Tuning Guide* (docs.oracle.com)
- Scott Oaks, *Java Performance* (2nd ed., 2020)
- Benjamin Evans and James Gough, *Optimizing Cloud Native Java*
- Richard Jones, Antony Hosking and Eliot Moss, *The Garbage Collection Handbook*
- JEP 439 (Generational ZGC), JEP 490 (remove non-generational mode), JEP 483 (AOT class loading and linking), JEP 519 (Compact Object Headers) (openjdk.org)
