# 01. JDK Tools Overview

## The toolbox at a glance

Everything below ships in `$JAVA_HOME/bin` of a full JDK (not a JRE or a `jlink` image
unless you add the modules: see [08](08-build-and-packaging-tools.md)).

### Runtime diagnostics (attach to a running JVM)

| Tool | Purpose | Status / note |
|---|---|---|
| **`jcmd`** | Swiss-army knife: threads, heap, GC, JFR, flags, NMT, metaspace, class loaders, compiler | **Preferred.** Replaces most of the others |
| `jps` | List running JVMs (PID + main class) | `jcmd` with no args does the same |
| `jstack` | Thread dump | Same as `jcmd <pid> Thread.print` |
| `jmap` | Heap histogram / heap dump | Prefer `jcmd GC.class_histogram` / `GC.heap_dump` |
| `jinfo` | Show / change flags and system properties | Prefer `jcmd VM.flags`, `VM.set_flag` |
| `jstat` | Sample GC / class-loading / JIT counters every N ms | Still the best quick GC "top" |
| `jstatd` | RMI server exposing `jstat` data remotely | Rarely used; security risk |
| `jfr` | Read, summarize, view, scrub, print JFR recordings | Pair with `jcmd JFR.start` |
| `jhsdb` | Serviceability Agent: debug **core dumps** and hung JVMs that refuse attach | Post-mortem |
| `jconsole` | GUI JMX client: memory, threads, MBeans | Ships with JDK |
| `jdb` | Command-line debugger over JDWP | Last resort in prod |

Not in the JDK but part of the same story: **JDK Mission Control** (JMC, reads JFR files),
**VisualVM** (profiler / heap dump viewer), **Eclipse MAT** (heap dump analysis).

### Build, analysis and packaging

| Tool | Purpose |
|---|---|
| `javac`, `java`, `jar`, `javadoc` | Compile, run, archive, document |
| `javap` | Disassemble class files: bytecode, constant pool, class version |
| `jdeps` | Package/module dependencies, JDK-internal API usage, module list for `jlink` |
| `jdeprscan` | Find uses of deprecated (for-removal) JDK APIs |
| `jnativescan` (JDK 24+) | Find code that calls restricted native methods (JNI / FFM) |
| `jlink` | Build a custom, minimal Java runtime image |
| `jpackage` | Build native installers (msi, exe, deb, rpm, pkg, dmg) |
| `jmod`, `jimage` | Create JMOD files, inspect the runtime `modules` image |
| `jshell` | REPL: try an API, a regex, a date format in seconds |
| `jwebserver` (JDK 18+) | Static file HTTP server for testing |
| `keytool`, `jarsigner` | Keystores, certificates, signing jars |
| `serialver`, `rmiregistry`, `kinit/klist/ktab` | Legacy serialization / RMI / Kerberos helpers |

## How attaching works (and why it fails)

`jcmd`, `jstack`, `jmap`, `jinfo` use the **Attach API**: the tool asks the target JVM
to start an attach listener, then sends it commands over a local socket / named pipe.
`jstat` reads the JVM's **perf data** memory-mapped file (`hsperfdata_<user>`) instead.

Common failures and causes:

| Error | Cause | Fix |
|---|---|---|
| `AttachNotSupportedException` / "Unable to open socket file" | Tool runs as a different OS user than the JVM | Run as the same user: `sudo -u app jcmd <pid> ...` |
| PID visible in `ps` but not in `jps` | Different user, or different `/tmp` (container namespace), or `-XX:-UsePerfData` | Exec into the container; use `jcmd <pid>` directly |
| Works on host, not in container | JVM is PID 1 in its own namespace, tmp dir not shared | `kubectl exec <pod> -- jcmd 1 Thread.print` |
| Nothing works | `-XX:+DisableAttachMechanism` | Only signals remain: `kill -3 <pid>` prints a thread dump to stdout |
| Version mismatch errors | `jcmd` from JDK X attaching to JDK Y | Use the tools from the same JDK as the target |

`kill -3 <pid>` (SIGQUIT) works even when attach is disabled: the JVM prints a thread dump
to its own stdout (so look in the container logs, not your terminal).

## jcmd: learn one tool well

```bash
jcmd                          # list JVMs (same as jps -l)
jcmd <pid> help               # all commands this JVM supports
jcmd <pid> help GC.heap_dump  # options of one command
jcmd <main-class> Thread.print   # target by main class name instead of PID
```

The commands an architect uses most:

| Area | Command |
|---|---|
| Identity | `VM.version`, `VM.uptime`, `VM.command_line`, `VM.flags`, `VM.system_properties`, `VM.info` |
| Threads | `Thread.print -l`, `Thread.dump_to_file [-format=json] <file>` |
| Heap / GC | `GC.heap_info`, `GC.class_histogram`, `GC.heap_dump <file>`, `GC.run` |
| Off-heap | `VM.native_memory summary`, `VM.metaspace`, `VM.classloader_stats`, `System.map` (Linux) |
| JFR | `JFR.start`, `JFR.check`, `JFR.dump`, `JFR.stop`, `JFR.view` (JDK 21+) |
| JIT | `Compiler.codecache`, `Compiler.queue`, `Compiler.directives_*` |
| Logging | `VM.log list`, `VM.log output=... what=gc*` (turn on GC logging without restart) |
| Change at runtime | `VM.set_flag <manageable flag> <value>` (e.g. `HeapDumpOnOutOfMemoryError`) |

## Overhead and safety in production

| Action | Pause / overhead | Safe in prod? |
|---|---|---|
| `Thread.print` | Short safepoint (ms) | Yes, repeatedly |
| `GC.heap_info`, `VM.flags`, `jstat` | ~none | Yes |
| `GC.class_histogram` | Full GC + heap walk (100 ms – seconds on big heaps) | Yes, but not in a loop |
| `GC.heap_dump` | Stop-the-world for seconds to minutes; writes file ≈ used heap | Carefully: take the pod out of the LB first. File contains PII/secrets |
| `JFR.start settings=default` | ~1% | Yes, always-on is recommended |
| `JFR.start settings=profile` | ~2-3% | Yes, for minutes |
| NMT `summary` | ~5-10% memory/CPU | Enable for investigations, not always |
| `jhsdb` on a live process | Freezes the process while attached | Only when it is already dead/hung |

## Architect takeaways

- Standardize on **`jcmd`**: one tool, one syntax, works for every scenario in this module.
- **Ship a full JDK (or a jlink image with `jdk.jcmd` and `jdk.jfr`) in production images.**
  A JRE-only image with no tools turns a 5 minute diagnosis into a redeploy.
- Decide upfront: who may attach to prod JVMs, how files (dumps, recordings) leave the
  pod, and how PII in heap dumps is handled. Put it in the runbook ([09](09-production-playbook.md)).
