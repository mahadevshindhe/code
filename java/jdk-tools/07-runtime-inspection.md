# 07. Runtime Inspection and Post-Mortem Analysis

"It works in staging but not in prod" is very often "prod runs with different flags,
properties, GC, heap, or JDK". These tools tell you what a JVM **actually** runs with,
and what to do when it already crashed.

## Which JVM, which flags, which config?

```bash
jcmd                                     # or jps -lvm: PIDs, main class, args, JVM flags
jcmd <pid> VM.version                    # exact JDK build
jcmd <pid> VM.uptime
jcmd <pid> VM.command_line               # full command line incl. -jar and args
jcmd <pid> VM.flags                      # every flag that differs from default (ergonomic or set)
jcmd <pid> VM.flags -all                 # every flag
jcmd <pid> VM.system_properties          # -D props: spring.profiles.active, file.encoding, user.timezone...
jcmd <pid> VM.info                       # all of the above + OS, container limits, memory, events (huge)
jcmd <pid> VM.dynlibs                    # loaded native libraries
jinfo <pid>                              # legacy: flags + properties
```

From `VM.flags` on a plain `java` start on a 16 GB laptop (captured from a demo):

```
-XX:CICompilerCount=4 -XX:ConcGCThreads=3 -XX:G1HeapRegionSize=2097152 -XX:InitialHeapSize=8388608
-XX:MaxHeapSize=4229955584 -XX:MaxRAM=16911986688 ... -XX:+UseCompressedOops -XX:+UseG1GC
```

`MaxHeapSize=4229955584` = 25% of `MaxRAM`: nobody set `-Xmx`, ergonomics did. In a
container the same jar gets a completely different heap, GC and thread counts.

### Changing things without a restart

Only **manageable** flags can change at runtime:

```bash
java -XX:+PrintFlagsFinal -version | grep manageable     # the list
jcmd <pid> VM.set_flag HeapDumpOnOutOfMemoryError true
jcmd <pid> VM.set_flag HeapDumpPath /dumps
jinfo -flag +PrintConcurrentLocks <pid>
jcmd <pid> VM.log output=/tmp/gc.log what=gc*                # enable GC logging live
jcmd <pid> VM.log output=stdout what=class+load=info         # see class loading live
jcmd <pid> VM.log disable                                    # turn all logging off again
```

### Container awareness

```bash
jcmd <pid> VM.info | grep -A12 'container (cgroup) information'
java -XshowSettings:system -version          # Linux: CPU count and memory limit the JVM sees
jfr view container-configuration rec.jfr
jfr view container-cpu-throttling rec.jfr
```

If the JVM sees host CPUs/memory instead of the container's limits, heap and thread pools
are sized wrong. Fix with an explicit `-XX:ActiveProcessorCount=N` / `MaxRAMPercentage`.

---

## Problem: Same artifact, different behaviour per environment

**Symptom.** A service is slower in production than in the performance environment, same
image tag.

**Diagnosis.** Diff the effective configuration, not the deployment YAML:

```bash
for env in perf prod; do
  kubectl --context $env exec deploy/orders -- sh -c 'jcmd 1 VM.flags; jcmd 1 VM.system_properties' \
    | tr ' ' '\n' | sort > $env.txt
done
diff perf.txt prod.txt
```

Typical findings: different `JAVA_TOOL_OPTIONS` injected by a platform team, `-Xmx` from an
old env var overriding `MaxRAMPercentage`, `UseSerialGC` because prod pods got 1 CPU,
`file.encoding` or `user.timezone` differences, an APM agent only in prod
(`jcmd <pid> VM.command_line` shows `-javaagent`).

**Fix.** Make the effective flags part of the release: log them at startup with
`-XX:+PrintCommandLineFlags` (or run `jcmd 1 VM.flags` in a post-start hook), and fail the
deploy when they drift from the reviewed set.

---

## Remote monitoring with JMX: jconsole and VisualVM

```bash
# enable the agent at runtime, local only:
jcmd <pid> ManagementAgent.start_local
# remote (always with TLS + auth in real environments):
jcmd <pid> ManagementAgent.start jmxremote.port=9010 jmxremote.rmi.port=9010 \
     jmxremote.authenticate=true jmxremote.ssl=true jmxremote.password.file=/secure/jmx.pw
jconsole <host>:9010
```

JConsole shows heap/threads/classes/CPU charts, deadlock detection (Threads → *Detect
Deadlock*), and every MBean: `java.lang:type=Memory`, `java.nio:type=BufferPool`,
HikariCP pools, Kafka client metrics, Tomcat thread pools. Over Kubernetes, prefer
`kubectl port-forward` over exposing the port.

## Debugging: jdb

```bash
java -agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005 -jar app.jar
jdb -attach localhost:5005
> threads
> where all
> stop at com.example.OrderService:42
```

A breakpoint stops a production request thread. Use only in non-production or for a
single isolated instance; never leave JDWP open on a public interface (it allows
arbitrary code execution).

## Post-mortem: when the JVM is already dead or will not answer

### hs_err_pid<pid>.log: JVM crash report

A JVM crash (`SIGSEGV`, `EXCEPTION_ACCESS_VIOLATION`, internal error) writes
`hs_err_pid<pid>.log` in the working dir (set `-XX:ErrorFile=/dumps/hs_err_%p.log`).
Read, in order:

1. **Header**: signal and *Problematic frame*: `C [libfoo.so+0x1234]` = native library
   bug; `J`/`j` = JIT-compiled / interpreted Java code; `V [libjvm.so]` = JVM bug (check the
   JDK bug tracker, upgrade).
2. **Current thread** and its stack.
3. **Heap / memory sections**: was the machine out of memory or swap?
4. **Dynamic libraries / VM arguments / environment.**

### Core dumps and jhsdb

When the JVM is hung so badly that `jcmd` cannot attach, or crashed with a core file:

```bash
ulimit -c unlimited                               # before start, so a crash writes a core
gcore <pid>                                       # snapshot a hung process (Linux)
jhsdb jstack --exe $JAVA_HOME/bin/java --core core.12345 --mixed    # Java + native frames
jhsdb jmap   --exe $JAVA_HOME/bin/java --core core.12345 --binaryheap --dumpfile heap.hprof
jhsdb jinfo  --exe $JAVA_HOME/bin/java --core core.12345
jhsdb jstack --pid <pid>                          # live but unresponsive JVM (freezes it while attached)
jhsdb hsdb                                        # GUI debugger for the JVM's internals
```

`jhsdb` (Serviceability Agent) reads the JVM's memory directly instead of asking the JVM,
which is why it works when the JVM cannot cooperate. Use the **same JDK build** as the
crashed process.

## Architect checklist

- [ ] Effective JVM flags are logged at startup and diffed between environments.
- [ ] `-XX:ErrorFile` and `HeapDumpPath` point to a persistent volume; core dumps allowed where policy permits.
- [ ] JMX remote access is off by default; when on, TLS + auth + port-forward only.
- [ ] JDWP is never enabled in production images.
- [ ] Platform-injected options (`JAVA_TOOL_OPTIONS`, agents) are documented and visible.
