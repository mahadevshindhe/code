# Docker

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **container** is a normal Linux process with a restricted view (namespaces) and restricted resources (cgroups). An **image** is its file system plus start instructions, stored as **layers**.

```mermaid
flowchart TB
    subgraph VM["Virtual machines"]
        H1["Hypervisor"] --> G1["Guest OS + app"]
        H1 --> G2["Guest OS + app"]
    end
    subgraph CT["Containers"]
        K["One shared kernel"] --> C1["Process + libraries"]
        K --> C2["Process + libraries"]
    end
```

| | Virtual machine | Container |
|---|---|---|
| Isolation | Own kernel, strong | Shared kernel, weaker |
| Start | Tens of seconds | Under a second, plus the application |
| Size | Gigabytes | Tens to hundreds of megabytes |

For untrusted code, use a VM-based runtime such as gVisor, Kata or Firecracker.

## 2. Why It Matters for an Architect

- **The image is the unit of delivery.** What was tested is exactly what runs.
- **It fixes the runtime too:** JDK version, certificates, time zones. "Works on my machine" mostly disappears.
- **Its content is attack surface.** Each package you do not need must still be patched.
- **Its size and layers affect speed** of pipelines, scaling and recovery.

## 3. A Production Dockerfile for Spring Boot

```dockerfile
# syntax=docker/dockerfile:1
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
 && cp target/*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 10001 app
# From rarely changed to often changed: only the last layer is new in most releases
COPY --from=build /src/extracted/dependencies/ ./
COPY --from=build /src/extracted/spring-boot-loader/ ./
COPY --from=build /src/extracted/snapshot-dependencies/ ./
COPY --from=build /src/extracted/application/ ./
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
```

| Decision | Reason |
|---|---|
| Two stages | Maven, sources and JDK tools do not reach production |
| `pom.xml` copied before `src` | Dependencies are downloaded again only when the POM changes |
| JRE instead of JDK | Smaller, fewer tools for an attacker. But no `jcmd` or `jfr`: see section 6 |
| `USER 10001` as a number | Kubernetes can verify `runAsNonRoot` |
| `ENTRYPOINT` as a JSON array | Java is process 1 and receives SIGTERM. With the shell form, [graceful shutdown](../../10-java-platform-at-scale/spring-boot-production-readiness#5-scenario-zero-downtime-shutdown) may not happen |

Add a `.dockerignore` with at least `target`, `.git` and `.env`, so that they do not become part of the build context.

## 4. Scenario: Layers That Save Time

A registry and a node store each layer once. Only changed layers are transferred. With a fat JAR, every release is one new, large layer.

Measured for a small Spring Boot application:

| Layer | Size | Changes |
|---|---|---|
| Base image with JRE | about 117 MB compressed | Every few weeks |
| `dependencies` (77 JAR files) | about 33 MB | When versions change |
| `snapshot-dependencies` | 0 | |
| `application` | **12 KB** | **Every release** |

```mermaid
flowchart LR
    subgraph Fat["Fat JAR"]
        F1["base"] --> F2["app.jar 33 MB<br/>new every time"]
    end
    subgraph Lay["Layered"]
        L1["base"] --> L2["dependencies 33 MB<br/>cached"] --> L3["application 12 KB<br/>new"]
    end
```

With 20 releases per day and 100 nodes, this decides between gigabytes and almost nothing.

**A layer never forgets.** A file deleted in a later layer is still in the image, so a secret copied in and removed again can be read by anyone with the image. Use `RUN --mount=type=secret` for credentials needed during the build.

## 5. Scenario: Quicker Start with an AOT Cache

Autoscaling and recovery wait for the JVM. Since JDK 24, a training run can store loaded and linked classes. JDK 25 needs one option:

```dockerfile
# before USER in the runtime stage
RUN java -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh -jar app.jar
ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-jar", "app.jar"]
```

`spring.context.exit=onRefresh` ends the application after the beans are created, before it accepts requests.

In five paired runs of the small test application, the start with the cache was faster every time, by **17 % to 67 %**. The laptop was busy and the times varied a lot, so take the direction from this and measure the size of the effect in your own image.

- The training run executes your application **during the build**, without a database. Beans that connect immediately must be switched off in a build profile.
- Training and production need the same JVM and class path, which an image guarantees.
- The cache is an additional 79 MB file here. More to download, less to compute.

If that is not enough, consider a GraalVM **native image**: starts in tens of milliseconds and needs less memory, but builds take minutes, reflection must be declared, and peak throughput can be lower. It suits [serverless](../../08-architecture-styles/serverless) and command-line tools more than large, long-running services.

## 6. Choosing a Base Image

| Base | Size | Comment |
|---|---|---|
| Ubuntu or Debian with JRE | Larger | Compatible, familiar tools |
| Alpine | Small | Uses musl instead of glibc: check native libraries |
| Distroless, or hardened images | Small | No shell or package manager; debugging needs a different approach |
| Own JRE with `jlink` | Smallest | Only required modules; maintenance effort |

**Diagnosis without tools in the image:** start JFR through JVM options, attach an ephemeral debug container (`kubectl debug`), or use protected Actuator endpoints. Decide this *before* the first incident.

**Tags move, digests do not.** `eclipse-temurin:25-jre` is a different image next month. That is desirable for patches and undesirable for reproducibility. Pin the digest (`image:tag@sha256:...`), and let Renovate or Dependabot propose updates. Rebuild regularly even without code changes, because the base image receives security fixes.

## 7. Dockerfile, Buildpacks or Jib?

| | Dockerfile | Cloud Native Buildpacks | Jib |
|---|---|---|---|
| Command | `docker build` | `mvn spring-boot:build-image` | `mvn jib:build` |
| Docker daemon needed | A builder | Yes, or a compatible one | **No** |
| Control | Full | Through settings | Medium |
| Good practice | You must know it | Built in | Built in |
| 40 teams | 40 variants | One builder for all | Shared plugin configuration |

For many teams, buildpacks or Jib give better results on average than 40 handwritten Dockerfiles.

## 8. Memory and CPU in a Container

The JVM reads cgroup limits. Two consequences are often missed:

- By default it uses only **25 %** of the memory limit for the heap.
- With **one CPU or less** it selects the Serial collector.

The calculation is in [JVM Internals and GC](../../10-java-platform-at-scale/jvm-internals-and-gc#4-scenario-the-container-memory-budget).

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| JRE vs JDK image | Smaller, safer | Diagnostic tools at hand |
| Distroless vs full base | Few vulnerabilities | Easy debugging |
| Pinned digest vs moving tag | Reproducible; needs update automation | Always current; surprises |
| JIT vs native image | Peak performance, flexible | Quick start, small |
| One process per container vs several | Clear life cycle, scaling | Fewer parts; signals and logs get mixed |

## 10. Anti-patterns

- **`latest` in production.** Nobody knows what is running, and rollback is impossible.
- **Running as root.**
- **Secrets in `ARG`, `ENV` or a layer.**
- **A different image per environment.** You then deploy something you never tested.
- **Data inside the container.** It disappears; use volumes or managed storage.
- **Starting through a shell script without `exec`.**
- **`-Xmx` equal to the memory limit.**
- **Scanning once.** Yesterday's clean image has new known vulnerabilities today.

## 11. Local Development

Docker Compose starts dependencies, not necessarily the application itself. With `spring-boot-docker-compose`, Boot starts the services from `compose.yaml` and configures the connections. For tests, Testcontainers does the same per test run:

```java
@Testcontainers
@SpringBootTest
class OrderRepositoryTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
}
```

This tests against the real database instead of H2, which behaves differently in locking, JSON and DDL.

## 12. Design Checklist

- [ ] Multi-stage build, no build tools in the final image
- [ ] Layers ordered from rarely to often changed
- [ ] Runs as a numeric non-root user with a read-only file system
- [ ] Java is process 1 and stops cleanly on SIGTERM
- [ ] Base image pinned and updated automatically
- [ ] No secrets in any layer
- [ ] Heap is a percentage of the limit
- [ ] SBOM and signature are created during the build
- [ ] Images in use are rescanned daily
- [ ] There is a way to diagnose a running container
- [ ] Old images are removed by a retention rule

---

## 13. Interview Questions

1. **Container vs virtual machine?**
   Containers share the host's kernel and isolate processes. VMs have their own kernel: stronger isolation, more overhead.

2. **How do you make a Java image smaller and faster to ship?**
   Multi-stage build, JRE instead of JDK, and separate layers for dependencies and application code.

3. **Why does the order of instructions matter?**
   A changed layer invalidates the cache for all later ones. Put what rarely changes first.

4. **Why not run as root?**
   After a break-out, or with a mounted host directory, the attacker would have root rights. Few applications need them.

5. **Your container ignores SIGTERM. Why?**
   A shell is process 1 and does not pass on the signal. Use the JSON form or `exec`.

6. **Tag or digest?**
   Deploy by digest, because it identifies exactly one image. Tags are for people.

7. **How do you speed up JVM start?**
   AOT cache, fewer auto-configurations, enough CPU at start, or a native image for special cases.

8. **How do you debug a distroless container?**
   With an ephemeral debug container, JFR and Actuator, all prepared in advance.

---

## 14. References

- Docker documentation, *Building best practices* and *Build secrets* (docs.docker.com)
- Spring Boot reference, *Container Images* and *Ahead-of-Time Cache* (docs.spring.io)
- Open Container Initiative specifications (opencontainers.org)
- JEP 483 and JEP 514, AOT cache (openjdk.org)
- Google Jib; Cloud Native Buildpacks (buildpacks.io)
- NIST SP 800-190, *Application Container Security Guide*
