# 08. Build, Analysis and Packaging Tools

The runtime tools explain incidents. These tools prevent them: they answer "what does this
code really compile to", "what does this jar depend on", "will it run on the next JDK",
and "how small and fast-starting can the deployment be".

## javap: see what the compiler generated

```bash
javap -cp target/classes com.jdktools.bytecode.HiddenCostsDemo        # members
javap -c -p -cp target/classes com.jdktools.bytecode.HiddenCostsDemo  # bytecode, incl. private
javap -v -cp target/classes com.jdktools.bytecode.HiddenCostsDemo     # + constant pool, version, flags
javap -c -p -cp app.jar com.example.Foo                               # works on jars too
```

### Problem: "primitive" code that allocates

[`HiddenCostsDemo`](src/main/java/com/jdktools/bytecode/HiddenCostsDemo.java):

```java
static Long sumBoxed(int n) {
    Long sum = 0L;
    for (int i = 0; i < n; i++) { sum += i; }
    return sum;
}
```

`javap -c -p` shows a call to `Long.valueOf` (allocation outside the -128..127 cache) and
`longValue` **inside the loop**:

```
  static java.lang.Long sumBoxed(int);
     7: iload_2
     8: iload_0
     9: if_icmpge     29
    12: aload_1
    13: invokevirtual #13   // Method java/lang/Long.longValue:()J
    16: iload_2
    17: i2l
    18: ladd
    19: invokestatic  #7    // Method java/lang/Long.valueOf:(J)Ljava/lang/Long;
    22: astore_1
    23: iinc          2, 1
    26: goto          7
```

`sumPrimitive` with `long sum` is just `ladd`. Escape analysis sometimes removes the boxing,
but you cannot rely on it; JFR `allocation-by-site` shows when it does not.

Other things `javap` settles in seconds:

```
invokedynamic ... makeConcatWithConstants   # "a" + b: indy string concat (JEP 280), not StringBuilder
invokedynamic ... typeSwitch                # pattern-matching switch
major version: 65                           # class file version: 65 = Java 21, 69 = Java 25, 70 = Java 26
```

**`UnsupportedClassVersionError ... class file version 65.0, this version of the Java
Runtime only recognizes up to 61.0`** = jar built for Java 21, run on Java 17. `javap -v`
on a class from each jar finds the offending dependency.

## jdeps: dependency analysis

```bash
jdeps -s target/classes                          # summary
#   classes -> java.base
#   classes -> java.management
jdeps --print-module-deps --ignore-missing-deps target/jdk-tools-1.0.0.jar
#   java.base,java.management                    # feed this to jlink
jdeps -jdkinternals --multi-release 21 app.jar   # use of JDK internal APIs (sun.misc.*, com.sun.*)  -> breaks on upgrade
jdeps -verbose:class -cp 'lib/*' app.jar         # class-level graph
jdeps --dot-output deps/ -cp 'lib/*' app.jar     # Graphviz files for architecture diagrams
jdeps -cp 'lib/*' -recursive --package com.acme.billing app.jar   # who uses this package
```

**Architect uses.** Verify layering (does `domain` depend on `infrastructure`?), find
uses of JDK internals before an upgrade, produce the module list for `jlink`, find which
third-party jars pull in `java.desktop` or `java.sql` unexpectedly.

## jdeprscan and jnativescan: upgrade readiness

```bash
jdeprscan --release 25 --for-removal app.jar           # APIs deprecated for removal in JDK 25
jdeprscan --release 25 --class-path 'lib/*' app.jar    # include dependencies
jdeprscan --list --for-removal --release 25            # what is scheduled for removal

jnativescan --class-path 'lib/*' app.jar               # JDK 24+: restricted native methods (JNI, FFM)
#   Directory target/classes:
#     <no restricted methods>
```

`jnativescan` matters because JDK 24+ warns on JNI / FFM use without
`--enable-native-access`, and a future release will block it. Run both tools in CI on
every dependency upgrade; JFR's `deprecated-methods-for-removal` view catches what is
actually called at runtime.

## jlink: custom runtime images

```bash
jlink --add-modules $(jdeps --print-module-deps --ignore-missing-deps app.jar),jdk.jcmd,jdk.jfr \
      --strip-debug --no-header-files --no-man-pages \
      --output build/runtime
build/runtime/bin/java -cp app.jar com.example.Main
```

Measured with this module (`java.base,java.management` + diagnostics):

| Runtime | Size |
|---|---|
| Full JDK 26 | 373 MB |
| `jlink` image incl. `jdk.jcmd` + `jdk.jfr` | 48 MB |

**Keep `jdk.jcmd` and `jdk.jfr` in the image** (a few MB): without them every incident
needs a redeploy with a debug image. Add `jdk.crypto.ec` / `jdk.crypto.cryptoki` if TLS
uses them, `jdk.localedata` for non-English locales, `jdk.zipfs` for nested jars. Test the
image: missing modules show up at runtime as `ClassNotFoundException`.

Multi-stage Dockerfile pattern:

```dockerfile
FROM eclipse-temurin:25-jdk AS jre
RUN jlink --add-modules java.base,java.logging,java.management,java.naming,java.net.http,java.sql,jdk.crypto.ec,jdk.jcmd,jdk.jfr,jdk.unsupported \
          --strip-debug --no-header-files --no-man-pages --output /jre
FROM debian:stable-slim
COPY --from=jre /jre /opt/java
COPY app.jar /app/app.jar
ENTRYPOINT ["/opt/java/bin/java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
```

## Startup: CDS and the AOT cache

Class Data Sharing stores parsed/linked classes in an archive mapped at startup.
JDK 24+ (JEP 483) extends it to an **AOT cache** with loaded and linked classes, and JDK
25 (JEP 514/515) makes it a single step and adds method profiles:

```bash
java -XX:AOTCacheOutput=app.aot -jar app.jar     # training run: exercise the app, then exit
#   AOTCache creation is complete: app.aot 11337728 bytes
java -XX:AOTCache=app.aot -jar app.jar           # production runs start faster
java -Xshare:dump / -XX:ArchiveClassesAtExit=app.jsa   # older JDKs: AppCDS
jcmd <pid> VM.cds                                # CDS status / dynamic dump from a running JVM
```

Use it for services where startup and warm-up matter: autoscaling, serverless, CLI tools.
The cache must be created with the same JDK and the same classpath as production.

## jpackage: native installers

```bash
jpackage --name OrderAdmin --input target --main-jar order-admin.jar \
         --main-class com.acme.Main --type msi --win-menu --win-shortcut   # Windows
jpackage ... --type deb --linux-shortcut                                   # Linux
jpackage ... --type dmg --mac-sign                                         # macOS
```

Bundles a jlinked runtime with the app: desktop tools, on-prem agents, CLIs for customers
who should not install a JDK.

## Small tools worth knowing

| Tool | Use |
|---|---|
| `jshell` | Prove a point in seconds: `"a,b,,".split(",").length`, `Duration.parse("PT1H")`, regex tests, `/open Script.jsh` |
| `java Main.java` | Run a single source file (JDK 11+), multi-file programs (JDK 22+): great for ops scripts |
| `jwebserver -p 8000 -d /tmp/site` | Serve static files: test frontends, share a heap report on a LAN |
| `jar --describe-module`, `jar tf` | Inspect jars / module descriptors |
| `keytool -list -v -keystore truststore.p12` | Debug TLS trust issues; `-printcert -sslserver host:443` shows a server's chain |
| `jarsigner -verify -verbose app.jar` | Check jar signatures |
| `jmod`, `jimage list` | Inspect JMOD files and the runtime `modules` image |
| `javadoc` | API docs; `-Xdoclint` in CI catches broken docs |

## Architect checklist

- [ ] CI runs `jdeps -jdkinternals`, `jdeprscan --for-removal` and `jnativescan` against the next JDK.
- [ ] Architecture rules (layering) are checked from bytecode (`jdeps`, ArchUnit), not by convention.
- [ ] Production images are `jlink`ed **with** `jdk.jcmd` and `jdk.jfr`.
- [ ] Startup-sensitive services evaluate the AOT cache.
- [ ] The class file target (`--release`) matches the oldest runtime the artifact must support.
