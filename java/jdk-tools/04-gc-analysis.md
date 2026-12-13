# 04. Garbage Collection Analysis

## jstat: the "top" for GC

```bash
jstat -gcutil <pid> 1s        # % used per space, counts and times
jstat -gc <pid> 1s            # same in KB (capacities and usage)
jstat -gccause <pid> 1s       # + cause of the last / current GC
jstat -gcutil -t <pid> 1s 60  # with uptime column, 60 samples
jstat -class <pid> 1s         # classes loaded/unloaded
jstat -compiler <pid>         # JIT compilations
```

| Column | Meaning |
|---|---|
| `S0 S1` | Survivor spaces % (G1 shows `-` for unused) |
| `E` | Eden % |
| `O` | Old gen % |
| `M` / `CCS` | Metaspace / compressed class space % |
| `YGC` / `YGCT` | Young GC count / total seconds |
| `FGC` / `FGCT` | Full GC count / total seconds: **should stay 0 for G1/ZGC** |
| `CGC` / `CGCT` | Concurrent cycle count / pause time |
| `GCT` | Total GC time |

Quick health metric: **GC overhead = ΔGCT / Δwall time**. Under ~5% is fine; over 10%
needs attention; at 98% the JVM throws `OutOfMemoryError: GC overhead limit exceeded`
(Parallel GC).

## GC logs: always on in production

```bash
-Xlog:gc*,safepoint:file=/logs/gc-%p-%t.log:time,uptime,level,tags:filecount=10,filesize=20m
```

Turn it on **without a restart**:

```bash
jcmd <pid> VM.log output=/logs/gc.log what=gc*=info decorators=time,uptime
jcmd <pid> VM.log list
```

A G1 log line:

```
[12.345s][info][gc] GC(42) Pause Young (Normal) (G1 Evacuation Pause) 512M->128M(1024M) 8.123ms
                           ^ type               ^ cause              ^ before->after(total) ^ pause
```

Things to look for: `Pause Full` (G1 fell back to a stop-the-world full GC: heap too small or
humongous allocations), `To-space exhausted` / evacuation failure, `Humongous` allocations
(objects ≥ half a region), long `Remark`/`Cleanup`, and the after-GC size trend (leak, see
[03](03-heap-memory-leaks.md)).

Visualize with **GCeasy**, **GCViewer**, or JFR: `jfr view gc rec.jfr`, `jfr view gc-pauses rec.jfr`.

## Choosing a collector

| Collector | Flag | Optimizes for | Good fit |
|---|---|---|---|
| **G1** (default) | `-XX:+UseG1GC` | Balanced throughput / pause (target `MaxGCPauseMillis=200`) | Most services, heaps 1-32 GB |
| **ZGC** (generational) | `-XX:+UseZGC` | Sub-millisecond pauses at any heap size | Latency-sensitive APIs, large heaps |
| **Shenandoah** | `-XX:+UseShenandoahGC` | Low pause (concurrent compaction) | Like ZGC; in OpenJDK builds from Red Hat etc. |
| **Parallel** | `-XX:+UseParallelGC` | Max throughput, longer pauses | Batch, ETL, offline jobs |
| **Serial** | `-XX:+UseSerialGC` | Small footprint | Tiny containers (<2 CPU, <1.7 GB): the JVM picks it itself there |

Check what the JVM actually chose (ergonomics depends on CPUs and memory it sees):

```bash
jcmd <pid> VM.flags | tr ' ' '\n' | grep -E 'Use.*GC|MaxHeapSize'
java -XX:+PrintFlagsFinal -version | grep -E ' (UseG1GC|MaxRAMPercentage|MaxHeapSize) '
#   size_t MaxHeapSize      = 4229955584   {product} {ergonomic}
#   double MaxRAMPercentage = 25.000000    {product} {default}
```

## Heap sizing in containers

The default max heap is **25% of the container memory limit**. On a 2 GB pod that is
512 MB of heap and 1.5 GB "wasted"; on a 512 MB pod it is 128 MB.

```bash
-XX:MaxRAMPercentage=75     # leave ~25% for metaspace, threads, direct buffers, code cache
-XX:InitialRAMPercentage=75 # (optional) avoid resize pauses; services usually prefer Xms=Xmx
```

Rule of thumb for the container limit:
`limit ≈ heap + metaspace + (threads × Xss) + direct memory + code cache + ~10% overhead`.
Measure it with NMT ([05](05-native-memory-and-metaspace.md)) instead of guessing.

## Typical GC problems

| Symptom (in jstat / logs) | Likely cause | Action |
|---|---|---|
| Frequent young GCs, short pauses, high CPU | Allocation churn | JFR `allocation-by-site`, fix hot allocators ([06](06-jfr-and-profiling.md)) |
| Old gen floor rising, then full GCs | Leak | [03](03-heap-memory-leaks.md) |
| `Pause Full` with flat old floor | Heap too small for live set + headroom | More heap, or reduce live set |
| Many `Humongous` regions | Big arrays (≥ ½ region) | Larger `G1HeapRegionSize`, stream instead of buffer |
| Long pauses on large heap, latency SLO missed | G1 pauses scale with live set | Try ZGC |
| `System.gc()` in logs (`jfr view blocked-by-system-gc`) | Libraries (RMI, NIO) or code calling it | `-XX:+ExplicitGCInvokesConcurrent` / fix caller |
| GC threads > container CPUs | JVM sees host CPUs | Modern JDKs are container-aware; check `-XX:ActiveProcessorCount` |

## Architect checklist

- [ ] GC logging enabled in every environment, rotated, shipped with app logs.
- [ ] GC choice is a deliberate decision per service type (API → G1/ZGC, batch → Parallel).
- [ ] `MaxRAMPercentage` set; container limit sized from NMT measurement.
- [ ] Dashboards: heap after GC, GC pause p99, GC CPU %, allocation rate.
- [ ] Load tests run with production heap size and GC, and GC logs are reviewed.
