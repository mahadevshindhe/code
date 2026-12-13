# 03. Heap Analysis and Memory Leaks

## JVM memory map in one picture

```
 Process RSS (what Kubernetes / the OS kills you for)
 ├── Java heap (-Xmx)                young gen (eden + survivors) + old gen
 ├── Metaspace (-XX:MaxMetaspaceSize) class metadata                      → doc 05
 ├── Code cache (-XX:ReservedCodeCacheSize) JIT-compiled code
 ├── Thread stacks (-Xss x thread count)
 ├── Direct buffers (-XX:MaxDirectMemorySize) NIO, Netty, gRPC            → doc 05
 ├── GC data structures, JIT, symbols, internal
 └── Native libraries (malloc from JNI, zlib, SSL)
```

This doc is about the **heap**. A leak means objects remain reachable from a GC root
(static field, live thread stack, JNI reference) after the app no longer needs them.

## The tools

```bash
jcmd <pid> GC.heap_info                    # sizes per generation / region, right now
jstat -gcutil <pid> 1s                     # % used per space + GC counts, every second
jcmd <pid> GC.class_histogram              # instance count and bytes per class (live objects; triggers full GC)
jcmd <pid> GC.heap_dump /tmp/heap.hprof    # full heap dump (live objects); add -all to include unreachable
jmap -histo:live <pid>                     # legacy equivalents
jmap -dump:live,format=b,file=/tmp/heap.hprof <pid>
```

JVM flags every production service should have:

```bash
-XX:+HeapDumpOnOutOfMemoryError
-XX:HeapDumpPath=/dumps                    # a volume with space >= Xmx, not the container's ephemeral FS
-XX:+ExitOnOutOfMemoryError                # or CrashOnOutOfMemoryError: a half-dead JVM is worse than a restart
```

Analyzers for `.hprof` files: **Eclipse MAT** (best for leaks: dominator tree, leak suspects
report, OQL), **VisualVM**, **IntelliJ profiler**, JDK Mission Control (via JFR
`OldObjectSample`, see below).

## Leak or just a big working set?

Watch the **floor** of old-gen usage after each full/mixed GC:

```
 used                                     used
  │   /|  /|  /|  /|  /|                   │             /|/|
  │  / | / | / | / | / |  healthy          │        /|/|/     leak: the floor
  │ /  |/  |/  |/  |/  |  sawtooth with    │   /|/|/            rises after
  │/                      a flat floor     │/|/                 every GC
  └──────────────── time                   └──────────────── time
```

A rising floor + more frequent GCs + growing GC time = leak. A high but flat floor =
the app needs that much memory: tune `-Xmx` (or `MaxRAMPercentage`), not code.

---

## Problem: Memory grows until OutOfMemoryError

**Symptom.** Heap usage creeps up for hours/days, GC runs more often, p99 latency rises,
finally `java.lang.OutOfMemoryError: Java heap space` and a restart "fixes" it.

**Reproduce.** [`MemoryLeakDemo`](src/main/java/com/jdktools/memory/MemoryLeakDemo.java): a
`static HashMap` session cache that is never cleaned.

```bash
java -Xmx128m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=. \
     -cp target/classes com.jdktools.memory.MemoryLeakDemo
```

### Step 1: confirm the trend with jstat

```
jstat -gcutil <pid> 3s
  S0     S1     E      O      M     CCS    YGC     YGCT     FGC    FGCT     CGC    CGCT       GCT
     - 100.00   0.00  93.17  82.89  34.22     15     0.028     0     0.000    12     0.004     0.032
     - 100.00   0.00  95.64  82.89  34.22     28     0.053     0     0.000    20     0.006     0.059
     - 100.00   0.00  97.74  82.89  34.22     43     0.081     0     0.000    30     0.009     0.091
     - 100.00  50.00  94.62  82.89  34.22     53     0.105     0     0.000    36     0.011     0.116
     - 100.00   0.00  98.25  83.14  34.22     60     0.124     0     0.000    42     0.013     0.137
```

`O` (old gen %) stays in the high 90s even right after young (`YGC`) and concurrent
(`CGC`) cycles: GC cannot free it. Column meanings in [04](04-gc-analysis.md).

### Step 2: what is growing? Class histogram (take it twice, minutes apart)

```
jcmd <pid> GC.class_histogram | head
 num     #instances         #bytes  class name (module)
-------------------------------------------------------
   1:         18286       79093416  [B (java.base@26.0.1)
   2:           610        1014720  [Ljdk.internal.vm.FillerElement; (java.base@26.0.1)
   3:         10594         339008  java.util.HashMap$Node (java.base@26.0.1)
   4:         10538         252912  java.lang.String (java.base@26.0.1)
```

`[B` = `byte[]`. Growth in `byte[]` + `HashMap$Node` + `Long` = something puts byte arrays
into a map. In real apps, look for **your own classes** in the top 20 (entities, DTOs,
listeners, sessions): they are more telling than `byte[]`/`String`, which everyone uses.

### Step 3: who holds it? Heap dump

The JVM wrote one automatically at OOM:

```
java.lang.OutOfMemoryError: Java heap space
Dumping heap to .\java_pid10288.hprof ...
Heap dump file created [136022707 bytes in 0.306 secs]
```

In Eclipse MAT:
1. **Leak Suspects report**: something like "One instance of `java.util.HashMap` loaded by
   `<system class loader>` occupies ~120 MB (9x%)".
2. **Dominator tree**: sort by retained heap → `HashMap` → "Path to GC roots" → *excluding
   weak references* → `class com.jdktools.memory.MemoryLeakDemo` static field `SESSIONS`.
3. **Shallow vs retained**: shallow = the object itself, retained = everything freed if it
   were collected. Leaks show as a small object with huge retained size.

### Fix

Bound the cache: size limit + eviction (+ TTL in real life).

```java
static <K, V> Map<K, V> boundedLru(int maxEntries) {
    return new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            return size() > maxEntries;
        }
    };
}
```

In production use Caffeine (`maximumSize`, `expireAfterAccess`) and export its size as a
metric. `java ... MemoryLeakDemo fixed` runs forever at a flat ~10 MB.

### Lower-overhead alternative: JFR old object sampling

A heap dump of a 32 GB heap is slow and sensitive. JFR samples long-lived objects with
their allocation stack trace at very low cost:

```bash
jcmd <pid> JFR.start settings=profile filename=/tmp/leak.jfr duration=30m
# with path-to-gc-roots (more costly, done once at dump time):
jcmd <pid> JFR.dump filename=/tmp/leak.jfr path-to-gc-roots=true
jfr view memory-leaks-by-class /tmp/leak.jfr
jfr view memory-leaks-by-site  /tmp/leak.jfr
```

## Common leak patterns

| Pattern | Where it hides |
|---|---|
| Unbounded cache / static map | `static Map`, home-grown memoization |
| Listeners / callbacks never unregistered | Event buses, observers, Spring `ApplicationListener` on prototype beans |
| `ThreadLocal` in pooled threads | Value lives as long as the pool thread (MDC, security context, Hibernate session) |
| Collections in long-lived beans | "temporary" lists in singletons |
| Unclosed resources | Streams, `ResultSet`, HTTP responses holding buffers |
| `String.intern()` / huge interned keys | String table (`jcmd VM.stringtable`) |
| Class loader leaks | Redeploys, dynamic proxies (doc 05) |
| Hibernate first-level cache | One persistence context processing a million rows in a batch |

## Heap dump safety

- Dumping pauses the JVM (seconds per GB). Drain the pod from the load balancer first.
- The file is roughly the size of used heap. Make sure the target volume can hold it.
- **It contains everything in memory: passwords, tokens, customer PII.** Treat it as
  production data: encrypted storage, access control, deletion after analysis.

## Architect checklist

- [ ] Every cache is bounded (size and/or TTL) and exposes its size as a metric.
- [ ] `HeapDumpOnOutOfMemoryError` + `HeapDumpPath` on a persistent volume + `ExitOnOutOfMemoryError`.
- [ ] Old-gen-after-GC is on a dashboard with an alert on a rising trend.
- [ ] A documented, approved process for taking and handling heap dumps (PII).
- [ ] Batch jobs clear/flush the persistence context every N items.
