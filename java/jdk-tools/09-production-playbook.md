# 09. Production Playbook for Architects

Everything in docs 01-08, turned into decisions, runbooks and standards.

## Symptom → first command → next step

| Symptom | First command (safe, seconds) | What confirms it | Next step | Doc |
|---|---|---|---|---|
| Hang, 0% CPU | `jcmd <pid> Thread.print` ×3 | "Found one Java-level deadlock", or all workers waiting on the same thing | Lock order / bulkheads | [02](02-thread-dumps.md) |
| High CPU | `Thread.print` ×2, compare `cpu=`; `top -H` | One thread's cpu grows ~ wall time | `JFR.start settings=profile` → `hot-methods` | [02](02-thread-dumps.md), [06](06-jfr-and-profiling.md) |
| High CPU, GC threads hot | `jstat -gcutil <pid> 1s` | `YGC`/`GCT` climbing fast | `jfr view allocation-by-site` | [04](04-gc-analysis.md) |
| Slow, CPU not saturated | `Thread.print` | Many `BLOCKED` on one address / waiting on pool | `jfr view contention-by-site`, `latencies-by-type` | [02](02-thread-dumps.md) |
| Heap grows, latency rises | `jstat -gcutil <pid> 5s` | Old gen floor rises after GC | `GC.class_histogram` ×2 → heap dump → MAT | [03](03-heap-memory-leaks.md) |
| `OOM: Java heap space` | Read the automatic `.hprof` | Dominator tree | Fix holder, bound caches | [03](03-heap-memory-leaks.md) |
| `OOM: Metaspace` | `jcmd VM.metaspace`, `VM.classloader_stats` | Thousands of loaders | Find what pins old loaders | [05](05-native-memory-and-metaspace.md) |
| `OOM: direct buffer memory` | `VM.native_memory summary.diff` | "Other" grows | Release / reuse buffers | [05](05-native-memory-and-metaspace.md) |
| `OOM: unable to create native thread` | `Thread.print \| grep -c '^"'` | Thread count huge | Bound pools | [05](05-native-memory-and-metaspace.md) |
| OOMKilled (137), heap OK | NMT summary, `GC.heap_info` | RSS ≫ heap | Size container from NMT | [05](05-native-memory-and-metaspace.md) |
| Virtual-thread app stalls | `Thread.dump_to_file -format=json` | Thousands parked on one lock | Semaphore, no lock over I/O | [02](02-thread-dumps.md) |
| Works in env A, not B | `VM.flags`, `VM.system_properties`, `VM.command_line` | Diff | Pin flags | [07](07-runtime-inspection.md) |
| JVM crashed | `hs_err_pid*.log` | Problematic frame | Native lib / JDK bug / upgrade | [07](07-runtime-inspection.md) |
| JVM frozen, attach fails | `kill -3`, then `jhsdb jstack --pid` | - | Core dump + jhsdb | [07](07-runtime-inspection.md) |
| Slow startup | `-Xlog:startuptime`, `-Xlog:class+load` | Class loading dominates | AOT cache, fewer classes | [08](08-build-and-packaging-tools.md) |

## Incident runbook: "service is degraded"

1. **Do not restart first.** A restart deletes the evidence. If you must restore service,
   take one instance out of the load balancer and keep it for diagnosis.
2. Collect the bundle (≈ 30 s, safe):

   ```bash
   scripts/diagnostic-bundle.sh <pid> /dumps/incident-1234        # add --heap only if memory is the suspect
   ```

   It captures version, uptime, command line, flags, properties, heap info, class
   histogram, metaspace, NMT (if enabled), 10 s of `jstat`, 3 thread dumps 5 s apart, a
   full virtual-thread dump (JSON) and starts a 60 s `profile` JFR recording.
3. If a continuous JFR recording runs: `jcmd <pid> JFR.dump name=bg filename=/dumps/incident.jfr`
   (gives the hours **before** the incident, which is often the important part).
4. Now restart / scale if needed.
5. Analyse offline using the table above. Write the finding into the postmortem with the
   evidence (dump excerpt, JFR view), not just the conclusion.

## Kubernetes specifics

```bash
kubectl exec -it <pod> -c app -- jcmd 1 Thread.print            # the JVM is usually PID 1
kubectl exec <pod> -- jcmd 1 GC.heap_dump /tmp/heap.hprof
kubectl cp <pod>:/tmp/heap.hprof ./heap.hprof                     # needs tar in the image
kubectl debug -it <pod> --image=eclipse-temurin:25-jdk --target=app -- bash   # tools from a sidecar when the image has none
                                                                  # (same user + /proc access; then: jcmd <pid> ...)
```

- Mount an `emptyDir` (or PVC) at `/dumps` so dumps survive the process and can be copied.
- `terminationGracePeriodSeconds` must be longer than a heap dump takes if you dump on shutdown.
- **Liveness probes kill hung pods before anyone can look.** Have the probe failure hook
  (or a `preStop` script) run `jcmd 1 Thread.print > /dumps/...` first.
- `kill -3 1` writes the thread dump to the container log: it shows up in your log stack
  with no exec access.
- CPU limits cause throttling that looks like "slow Java": check `jfr view container-cpu-throttling`.

## Baseline JVM options for a service

```bash
# memory
-XX:MaxRAMPercentage=75
-XX:MaxMetaspaceSize=256m
-XX:MaxDirectMemorySize=256m            # size to the app (Netty/gRPC need more)
# failure behaviour
-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/dumps
-XX:+ExitOnOutOfMemoryError
-XX:ErrorFile=/dumps/hs_err_%p.log
# observability (≈1% overhead together)
-Xlog:gc*,safepoint:file=/dumps/gc-%p.log:time,uptime,level,tags:filecount=10,filesize=20m
-XX:StartFlightRecording=name=bg,settings=default,maxage=6h,maxsize=500m,disk=true,dumponexit=true,filename=/dumps/exit.jfr
# GC: G1 is default; choose explicitly when it matters
# -XX:+UseZGC                           # latency-critical, large heaps
# investigations only (5-10% overhead):
# -XX:NativeMemoryTracking=summary
```

## Security and governance

| Risk | Control |
|---|---|
| Heap dumps contain secrets / PII | Encrypted storage, access-controlled, retention limit, documented approval |
| JFR contains env vars & system properties | `jfr scrub` before sharing outside prod |
| Attach API lets local users run commands in the JVM | Run JVM as dedicated user; `-XX:+DisableAttachMechanism` only if you accept losing `jcmd` |
| Remote JMX = remote code execution if open | Off by default; TLS + auth + port-forward |
| JDWP = remote code execution | Never in prod images |
| `jstatd` exposes all local JVMs via RMI | Do not run it in prod |

## The architect's checklist

**Design**
- [ ] Every pool, queue and cache is bounded; each dependency has its own bulkhead and timeout.
- [ ] Threads and executors are named; lock ordering rules are documented.

**Build**
- [ ] CI runs `jdeps -jdkinternals`, `jdeprscan`, `jnativescan`; architecture rules checked from bytecode.
- [ ] Images are `jlink`ed with `jdk.jcmd` + `jdk.jfr` (or are full JDKs).

**Run**
- [ ] Baseline options above (OOM handling, GC log, continuous JFR) on every service.
- [ ] Container memory sized from NMT; `MaxRAMPercentage` set.
- [ ] Dashboards: heap after GC, GC pause p99 and CPU %, thread count, direct buffer use, RSS.

**Respond**
- [ ] `diagnostic-bundle.sh` (or equivalent) is in the runbook and was rehearsed.
- [ ] Liveness probes / auto-restarts capture thread dumps before killing.
- [ ] Heap-dump handling is approved by security.
- [ ] Postmortems include the tool evidence.

## Further reading

- JDK tool specifications: `docs.oracle.com/en/java/javase/<version>/docs/specs/man/` (one page per tool)
- *Java Platform, Standard Edition Troubleshooting Guide* (Oracle)
- JEP 328 (JFR), JEP 349 (JFR streaming), JEP 444 (virtual threads), JEP 491 (synchronized without pinning), JEP 483 / 514 / 515 (AOT cache)
- Eclipse MAT, JDK Mission Control, VisualVM, async-profiler
