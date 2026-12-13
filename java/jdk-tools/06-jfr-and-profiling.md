# 06. Java Flight Recorder and Profiling

JFR is a profiler and event recorder **built into the JVM**: CPU samples, allocations,
GC, locks, I/O, exceptions, class loading, threads, container metrics. Overhead is ~1%
with the `default` settings and ~2-3% with `profile`, so it is designed to run **in
production, all the time**. It needs no agent and no restart.

## Recording

At startup:

```bash
# continuous, in-memory ring buffer: dump it when something happens
-XX:StartFlightRecording=name=bg,settings=default,maxage=6h,maxsize=500m,disk=true,dumponexit=true,filename=/dumps/exit.jfr

# fixed-length profile of a run
-XX:StartFlightRecording=duration=60s,filename=rec.jfr,settings=profile
```

On a running JVM:

```bash
jcmd <pid> JFR.start name=perf settings=profile duration=2m filename=/tmp/perf.jfr
jcmd <pid> JFR.check                                  # active recordings
jcmd <pid> JFR.dump name=bg filename=/tmp/now.jfr     # snapshot of the continuous recording (e.g. last 6 h)
jcmd <pid> JFR.stop name=perf
jcmd <pid> JFR.view hot-methods                       # JDK 21+: views on the live JVM, no file needed
```

`settings=default` vs `settings=profile`: profile samples CPU more often, records lock
contention (`jdk.JavaMonitorEnter` > 10 ms) and more allocation data. Custom settings:
`jfr configure` creates a `.jfc` file.

## Reading a recording

```bash
jfr summary rec.jfr                       # event types and counts
jfr view hot-methods rec.jfr              # where CPU goes (execution samples)
jfr view allocation-by-site rec.jfr       # who allocates
jfr view contention-by-site rec.jfr       # lock contention
jfr view gc-pauses rec.jfr
jfr view exception-by-type rec.jfr        # hidden exceptions used for control flow
jfr view latencies-by-type rec.jfr        # socket/file I/O, waits
jfr view all-views rec.jfr                # everything
jfr print --events jdk.ExecutionSample rec.jfr | head
jfr print --json --events jdk.GarbageCollection rec.jfr > gc.json
jfr scrub --exclude-events jdk.InitialEnvironmentVariable,jdk.InitialSystemProperty rec.jfr clean.jfr  # remove secrets before sharing
```

`jfr view` (JDK 21+) has ~80 built-in views grouped into *JVM* (gc, safepoints,
compilations, tlabs), *Environment* (cpu-load, container-cpu-throttling,
container-memory-usage, system-processes) and *Application* (hot-methods,
allocation-by-*, contention-by-*, exception-by-*, file/socket reads & writes,
memory-leaks-by-*, pinned-threads, thread-cpu-load). Run `jfr help view` for the list.

For visual analysis open the file in **JDK Mission Control** (flame graph, automated
analysis with rule-based findings), IntelliJ, or convert to a flame graph with
async-profiler's `jfrconv`.

---

## Problem: The batch job got slow and nobody knows why

**Symptom.** A nightly job that cleans and de-duplicates customer emails went from
minutes to hours as data grew. The code "looks fine".

**Reproduce.** [`HotMethodDemo`](src/main/java/com/jdktools/profiling/HotMethodDemo.java):

```java
for (String email : raw) {
    if (email.matches(EMAIL_REGEX) && !result.contains(email)) {   // result is an ArrayList
        result.add(email);
    }
}
```

```bash
java -XX:StartFlightRecording=filename=rec.jfr,settings=profile \
     -cp target/classes com.jdktools.profiling.HotMethodDemo
round 10: kept 18,000 of 40,000 in 2834 ms
```

**Evidence 1: CPU.**

```
jfr view hot-methods rec.jfr
                                Java Methods that Execute the Most
Method                                                                   Samples Percent
------------------------------------------------------------------------ ------- -------
java.util.ArrayList.indexOfRange(Object, int, int)                         3,905  94.23%
java.util.regex.Pattern$BmpCharPropertyGreedy.match(Matcher, int, ...)        35   0.84%
java.util.regex.Pattern.clazz(boolean)                                        17   0.41%
java.util.regex.Pattern.compile(String)                                       15   0.36%
```

94% of CPU in `ArrayList.indexOfRange` = `List.contains` in a loop = O(n²).

**Evidence 2: allocation.**

```
jfr view allocation-by-site rec.jfr
Method                                                         Allocation Pressure
-------------------------------------------------------------- -------------------
java.util.regex.Pattern$BitClass.<init>()                                   65.36%
java.util.regex.Pattern.compile()                                           13.53%
java.util.regex.Pattern.newCharProperty(Pattern$CharPredicate)               3.34%
```

~85% of all allocations are regex compilation: `String.matches` compiles the pattern on
every call. That is GC pressure the CPU profile alone would not show.

**Fix.** `HashSet` for de-duplication, a `static final Pattern`:

```java
static final Pattern EMAIL = Pattern.compile(EMAIL_REGEX);
...
if (EMAIL.matcher(email).matches() && seen.add(email)) { result.add(email); }
```

| Version | Time per round (40,000 emails) |
|---|---|
| `List.contains` + `String.matches` | ~2,800 – 4,200 ms |
| `HashSet` + precompiled `Pattern` | ~35 ms |

`HotMethodDemoTest` proves both versions return the same list in the same order.

## Other hidden costs JFR exposes quickly

| View | Finds |
|---|---|
| `exception-by-type`, `exception-count` | Exceptions thrown and caught by the thousand (parsing via `NumberFormatException`, `NoSuchElementException`) |
| `file-reads-by-path`, `socket-reads-by-host` | Chatty I/O, unexpected remote calls |
| `latencies-by-type` | Where threads wait (socket read, `Thread.sleep`, `park`) |
| `thread-cpu-load` | Which thread pool burns CPU |
| `container-cpu-throttling` | CPU limits too low |
| `deprecated-methods-for-removal` | APIs that will break on the next JDK |
| `method-timing`, `method-calls` | JDK 25+: exact timing/counts for methods you choose via `jdk.MethodTiming#filter` |

## JFR streaming: JFR as a metrics source

Since JDK 14 the JVM can stream events to code in-process or from a file (e.g. to push GC
pauses or lock contention to your metrics system):

```java
try (var rs = new jdk.jfr.consumer.RecordingStream()) {
    rs.enable("jdk.GarbageCollection");
    rs.enable("jdk.JavaMonitorEnter").withThreshold(java.time.Duration.ofMillis(20));
    rs.onEvent("jdk.JavaMonitorEnter", e -> log.warn("lock wait {} at {}", e.getDuration(), e.getStackTrace()));
    rs.startAsync();
}
```

Custom business events (`extends jdk.jfr.Event`) put "order placed / payment failed" on the
same timeline as GC pauses and lock waits.

## Architect checklist

- [ ] Every production JVM runs a continuous `default` recording with `maxage`/`maxsize` and `dumponexit`.
- [ ] Runbook: "slow? → `JFR.dump` the continuous recording" before restarting anything.
- [ ] Performance tests produce a JFR file per run; regressions are compared view by view.
- [ ] `jfr scrub` before recordings leave the production network.
- [ ] Key business operations are custom JFR events.
