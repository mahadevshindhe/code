# JDK Tools for the Java Solution Architect

The JDK ships a full diagnostics and build toolkit in `$JAVA_HOME/bin`. Most production
incidents (hangs, CPU spikes, memory leaks, OOMKilled containers, slow endpoints) can be
explained with these tools alone, with no agent installed and no restart.

This module teaches every tool through **real problems**: each demo reproduces a
production failure, the docs show the tool output that proves the cause (captured from
these demos on JDK 26), and the same class has a `fixed` mode.

## Why an architect needs this

| Architect concern | Tools that answer it |
|---|---|
| "Production is hung / slow, what is it doing right now?" | `jcmd Thread.print`, `jstack`, `Thread.dump_to_file` |
| "Is it a memory leak or just a big working set?" | `jstat -gcutil`, `jcmd GC.class_histogram`, heap dump + MAT |
| "Pod is OOMKilled but the heap is fine" | Native Memory Tracking, `VM.metaspace`, `BufferPoolMXBean` |
| "Where does the CPU / allocation go?" | Java Flight Recorder (`jcmd JFR.*`, `jfr view`), JDK Mission Control |
| "Which flags / GC / heap is this JVM really running with?" | `jcmd VM.flags`, `VM.command_line`, `jinfo`, `-XX:+PrintFlagsFinal` |
| "Can we upgrade the JDK? What does this jar depend on?" | `jdeps`, `jdeprscan`, `jnativescan`, `javap -v` |
| "Smaller, faster-starting container images" | `jlink`, `jpackage`, CDS / AOT cache |
| "Make incident response repeatable" | [`scripts/diagnostic-bundle.sh`](scripts/diagnostic-bundle.sh), [playbook](09-production-playbook.md) |

## Documentation

| # | Doc | Tools | Demo problems |
|---|---|---|---|
| 01 | [JDK tools overview](01-jdk-tools-overview.md) | All of `bin/`, attach API, jcmd | - |
| 02 | [Thread dumps](02-thread-dumps.md) | `jstack`, `jcmd Thread.print`, `Thread.dump_to_file` | deadlock, CPU spin, pool starvation, lock contention, 10k virtual threads |
| 03 | [Heap and memory leaks](03-heap-memory-leaks.md) | `jcmd GC.*`, `jmap`, heap dumps, MAT | unbounded static cache → OOM |
| 04 | [GC analysis](04-gc-analysis.md) | `jstat`, `-Xlog:gc*`, `jfr view gc` | reading GC health, choosing a GC, sizing |
| 05 | [Native memory and metaspace](05-native-memory-and-metaspace.md) | NMT, `VM.metaspace`, `VM.classloader_stats` | direct buffer leak, classloader leak |
| 06 | [JFR and profiling](06-jfr-and-profiling.md) | `jcmd JFR.*`, `jfr`, JMC | hot method + allocation hotspot (80x speedup) |
| 07 | [Runtime inspection and post-mortem](07-runtime-inspection.md) | `jps`, `jinfo`, `jcmd VM.*`, `jhsdb`, `jconsole`, `jdb`, unified logging, hs_err | config drift, crash analysis |
| 08 | [Build and packaging tools](08-build-and-packaging-tools.md) | `javap`, `jdeps`, `jdeprscan`, `jnativescan`, `jlink`, `jpackage`, `jshell`, `jwebserver`, `keytool`, CDS/AOT | hidden boxing, JDK upgrade checks, 373 MB → 48 MB runtime |
| 09 | [Production playbook](09-production-playbook.md) | All | symptom → tool runbooks, Kubernetes, baseline flags, checklist |

## Quick start

Requirements: JDK 21+ (verified on JDK 26) and Maven 3.9+.

```bash
mvn test                       # builds and runs the tests for the fixes
CP=target/classes

# every demo: no argument = the problem, "fixed" = the fix
java -cp $CP com.jdktools.threads.DeadlockDemo          # hangs
jcmd                                                    # find its PID
jcmd <pid> Thread.print                                 # "Found one Java-level deadlock"
java -cp $CP com.jdktools.threads.DeadlockDemo fixed    # completes
```

## Demo catalog

| Class | Problem it reproduces | Tool that proves it | Fix |
|---|---|---|---|
| `threads.DeadlockDemo` | Opposite lock order → app hangs | `jcmd Thread.print` | Global lock order |
| `threads.HotCpuDemo` | Busy-spin loop → 100% of a core idle | `Thread.print` (`cpu=` grows) | `BlockingQueue.take()` |
| `threads.PoolStarvationDemo` | Task blocks on sub-task in same pool | `Thread.print` (all workers in `FutureTask.get`) | Separate pool (bulkhead) |
| `threads.LockContentionDemo` | One `synchronized` counter, 8 threads | `Thread.print` (BLOCKED), `jfr view contention-by-site` | `LongAdder` |
| `threads.VirtualThreadDumpDemo` | 10,000 virtual threads stuck on one lock | `jcmd Thread.dump_to_file` | Don't hold locks across I/O |
| `memory.MemoryLeakDemo` | Unbounded static cache → OOM | `jstat -gcutil`, `GC.class_histogram`, heap dump | Bounded LRU |
| `memory.DirectMemoryLeakDemo` | Off-heap `ByteBuffer` leak | `VM.native_memory summary.diff` | Reuse buffer, `MaxDirectMemorySize` |
| `memory.MetaspaceLeakDemo` | Classloader leak → `OOM: Metaspace` | `VM.metaspace`, `VM.classloader_stats` | Close and drop old loaders |
| `profiling.HotMethodDemo` | O(n²) dedupe + regex compile per call | `jfr view hot-methods / allocation-by-site` | `HashSet`, precompiled `Pattern` |
| `bytecode.HiddenCostsDemo` | Autoboxing, indy concat, pattern switch | `javap -c -p` | `long` instead of `Long` |

## Layout

```
jdk-tools/
├── README.md                     this file
├── 01..09-*.md                   documentation, read in order
├── pom.xml
├── scripts/
│   └── diagnostic-bundle.sh      one-shot incident data collection
└── src/
    ├── main/java/com/jdktools/
    │   ├── threads/              thread-dump scenarios
    │   ├── memory/               heap, direct memory, metaspace leaks
    │   ├── profiling/            JFR scenario
    │   └── bytecode/             javap scenario
    └── test/java/com/jdktools/   tests proving each fix works
```

**Conventions**
- One class per scenario; class Javadoc = problem, diagnosis, fix, run command.
- `main(args)` runs the problem; `main("fixed")` runs the fix. Each demo prints its PID.
- On Windows Git Bash, `kill <pid>` cannot stop a JVM: use `taskkill //F //PID <pid>` or Ctrl+C.
