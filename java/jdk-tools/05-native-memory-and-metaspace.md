# 05. Native Memory and Metaspace

## "The heap is 1 GB, why is the pod using 2.5 GB and getting OOMKilled?"

Heap tools ([03](03-heap-memory-leaks.md)) only see the heap. A Kubernetes `OOMKilled`
(exit code 137) with no Java `OutOfMemoryError`, or RSS far above `-Xmx`, means memory is
going **outside** the heap. Native Memory Tracking (NMT) is the JDK tool for it.

## Native Memory Tracking

```bash
java -XX:NativeMemoryTracking=summary ...      # or =detail (call sites, more overhead)

jcmd <pid> VM.native_memory summary            # current usage by category
jcmd <pid> VM.native_memory baseline           # remember now
jcmd <pid> VM.native_memory summary.diff       # what grew since baseline   <- the leak finder
jcmd <pid> VM.native_memory detail.diff        # (detail mode) which call sites
```

NMT must be enabled at startup (5-10% overhead), so enable it in staging / canaries or
when chasing a known problem.

| NMT category | What it is | Controlled by |
|---|---|---|
| Java Heap | The heap | `-Xmx`, `MaxRAMPercentage` |
| Class | Metaspace (class metadata) | `-XX:MaxMetaspaceSize` |
| Thread | Thread stacks | `-Xss` × number of threads |
| Code | JIT code cache | `-XX:ReservedCodeCacheSize` |
| GC | GC bookkeeping (remembered sets, mark bitmaps) | GC choice, heap size |
| Compiler, Symbol, Internal, Arena | JVM internals | - |
| **Other** | **NIO direct `ByteBuffer`s** (and `Unsafe.allocateMemory`) | `-XX:MaxDirectMemorySize` |

Memory allocated by native libraries via plain `malloc` (JNI, some compression and SSL
libs) is **not** tracked by NMT. If RSS minus NMT total keeps growing, look there:
`jcmd <pid> System.map` (Linux), `pmap -x <pid>`, glibc arena tuning (`MALLOC_ARENA_MAX=2`)
or jemalloc profiling.

---

## Problem 1: Direct (off-heap) buffer leak

**Symptom.** RSS grows; heap dumps look clean and small; eventually
`OutOfMemoryError: Cannot reserve N bytes of direct buffer memory` or OOMKilled.
Typical in Netty, gRPC, Kafka clients, NIO file / socket code, and code that forgets to
release pooled buffers (`ByteBuf.release()`).

**Reproduce.** [`DirectMemoryLeakDemo`](src/main/java/com/jdktools/memory/DirectMemoryLeakDemo.java):
a new 1 MB direct buffer per message, kept in a list.

```bash
java -XX:NativeMemoryTracking=summary -XX:MaxDirectMemorySize=512m \
     -cp target/classes com.jdktools.memory.DirectMemoryLeakDemo
```

**Evidence.** Five seconds after a baseline (captured from the demo):

```
jcmd <pid> VM.native_memory summary.diff
Total: reserved=5982372KB +108393KB, committed=397356KB +108393KB
-                 Java Heap (reserved=4130816KB, committed=10240KB)
-                     Other (reserved=306180KB +108544KB, committed=306180KB +108544KB)

jcmd <pid> GC.heap_info
garbage-first heap   total reserved 4130816K, committed 10240K, used 3158K
```

Heap: 10 MB committed, 3 MB used. **Other** (direct buffers): +106 MB in 5 seconds.
The app's own `BufferPoolMXBean("direct")` agrees (also visible in JConsole → MBeans →
`java.nio:type=BufferPool,name=direct`, and in Micrometer as `jvm.buffer.memory.used`):

```
messages=450 direct buffers=451 used=451 MB
```

**Fix.** Allocate once per worker and reuse (`buffer.clear()`), or use a pool and release
buffers in `finally`. Always set `-XX:MaxDirectMemorySize` so the failure is a clear Java
OOM instead of an OOMKill. For Netty, `-Dio.netty.leakDetection.level=paranoid` in tests
reports unreleased `ByteBuf`s with their allocation stack.

---

## Problem 2: Metaspace / classloader leak

**Symptom.** `java.lang.OutOfMemoryError: Metaspace` after N redeploys / plugin reloads,
or metaspace growing steadily in a long-running service. Causes: hot redeploy in app
servers, per-request dynamic proxies or generated classes (CGLIB, ByteBuddy, scripting
engines, Groovy, JSON/XML binding generating classes), a `ThreadLocal` or JDBC driver
registration that pins an old webapp classloader.

**Reproduce.** [`MetaspaceLeakDemo`](src/main/java/com/jdktools/memory/MetaspaceLeakDemo.java):
each "reload" creates a new `URLClassLoader`, loads a plugin class and keeps the instance.

```bash
java -XX:MaxMetaspaceSize=64m -cp target/classes com.jdktools.memory.MetaspaceLeakDemo
...
reloads=10,000 retained=10,000
Exception in thread "main" java.lang.OutOfMemoryError: Metaspace
```

**Evidence.**

```
jstat -gc <pid>             # MC = metaspace capacity, MU = used (KB): MU only grows
      MC         MU
   11904.0     4413.1

jcmd <pid> VM.metaspace
Total Usage - 2238 loaders, 3353 classes (1054 shared):
  Non-Class: 2249 chunks, 12.75 MB capacity, 9.69 MB ( 76%) committed, 3.96 MB used ...
      Class: 2238 chunks,  4.61 MB capacity, 4.42 MB ( 96%) committed, 1.17 MB used ...

jcmd <pid> VM.classloader_stats
Total = 2071       3197  17242112   5069536      # 2,071 loaders: one per reload, none unloaded
```

A normal app has tens of class loaders. Thousands, growing, of the same type is the leak.
`jcmd <pid> VM.classloaders` prints the loader tree; in a heap dump, MAT's
*Duplicate Classes* and *Path to GC roots* on an old loader tell you what still references it.

**Fix.** On reload, drop all references to objects of the old plugin and `close()` the
loader; then GC unloads its classes. Verify with `-Xlog:class+unload` and a flat `MU` in
`jstat`. Set `-XX:MaxMetaspaceSize` so a leak fails fast instead of eating the container.

---

## Problem 3: Too many threads

Each platform thread reserves a stack (`-Xss`, default 1 MB on 64-bit Linux; committed
lazily). 2,000 threads from unbounded pools = up to 2 GB outside the heap, and
`OutOfMemoryError: unable to create native thread` when the OS limit is hit.

```bash
jcmd <pid> VM.native_memory summary | grep -A2 Thread    # "Thread (reserved=..., committed=...) (threads #2013)"
jcmd <pid> Thread.print | grep -c '^"'                   # count platform threads
jstat / JFR: jfr view thread-count rec.jfr
```

Fix: bound every pool; consider virtual threads for blocking I/O workloads.

## Sizing a container from NMT

Run under realistic load with NMT, then:

```bash
jcmd <pid> VM.native_memory summary scale=MB
```

Sum committed per category, add ~10-15% for malloc arenas / native libs → container
memory request/limit. Re-measure after JDK upgrades or framework changes.

## Architect checklist

- [ ] Container limit derived from NMT measurement, not from `-Xmx` alone.
- [ ] `-XX:MaxDirectMemorySize` and `-XX:MaxMetaspaceSize` set explicitly.
- [ ] Metrics: `jvm.buffer.memory.used`, metaspace used, thread count, process RSS.
- [ ] Alert when RSS − heap committed keeps growing.
- [ ] Code generating classes at runtime caches them (one proxy class per type, not per call).
