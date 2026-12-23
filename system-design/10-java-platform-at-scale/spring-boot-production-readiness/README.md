# Spring Boot Production Readiness

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A service is **production-ready** when the platform can start, check, observe, limit and stop it without a human. Working features are only half of it.

| Question the platform asks | Your answer |
|---|---|
| Can I send you traffic? | **Readiness** probe |
| Are you beyond repair? | **Liveness** probe |
| How are you doing? | Metrics, logs, traces |
| Please stop | **Graceful shutdown** |
| How much may you use? | Pools, timeouts, resource limits |
| What are you running? | Build info, validated configuration |

```mermaid
stateDiagram-v2
    [*] --> Starting
    Starting --> WarmingUp: context started, port open
    WarmingUp --> Ready: runners finished, readiness UP
    Ready --> NotReady: required local state missing
    NotReady --> Ready: recovered
    Ready --> Draining: SIGTERM
    Draining --> Stopped: requests finished or timeout
    Ready --> Broken: unrecoverable, liveness DOWN
    Broken --> Starting: restarted by platform
    Stopped --> [*]
```

**Spring Boot Actuator** provides the endpoints behind most of these answers.

## 2. Why It Matters for an Architect

- **Deployments are the most frequent risky event.** Without a clean start and stop, each one loses requests.
- **Wrong probes turn small faults into outages.** Restarting every pod because the database is slow is self-inflicted.
- **Actuator is an attack surface.** Heap dumps and environment details contain secrets.
- **A shared baseline scales across teams.** Put these settings in a common starter or template instead of in 40 repositories.

## 3. Know Your Defaults

Defaults changed over the years, and old blog posts are often wrong. In **Spring Boot 4.2**:

| Setting | Default | Comment |
|---|---|---|
| `server.shutdown` | `graceful` | Was `immediate` before Boot 3.4 |
| `spring.lifecycle.timeout-per-shutdown-phase` | `30s` | Must fit into the platform's grace period |
| `management.endpoint.health.probes.enabled` | `true` | Earlier versions enabled it only on Kubernetes |
| `management.endpoints.web.exposure.include` | `health` | Everything else is opt-in |
| `management.endpoint.heapdump.access` | `none` | Must be enabled *and* exposed |
| `management.endpoint.env.show-values` | `never` | Keep it that way |
| `server.tomcat.threads.max` | `200` | Not a request limit with virtual threads |
| `spring.threads.virtual.enabled` | `false` | Opt-in |
| `spring.jpa.open-in-view` | `true` | Set to `false`: it can hold a connection for the whole request |
| HTTP client timeouts | not set by Boot | **Set them** |

## 4. Scenario: Liveness vs Readiness

The database is down for 60 seconds. What should happen?

```mermaid
flowchart TB
    DB["Database down for 60 s"] --> Q{"Where is the<br/>database check?"}
    Q -->|"in liveness"| L["All pods fail liveness"] --> L2["All pods restart together"] --> L3["Cold caches, connection storm:<br/>outage lasts minutes"]
    Q -->|"in readiness"| R["All pods leave rotation"] --> R2["Clients get 503 from the balancer,<br/>even for pages that need no database"]
    Q -->|"in neither"| N["Pods stay in rotation"] --> N2["Breaker opens, fallbacks work,<br/>recovery is immediate"]
```

| Probe | Fails when | Consequence | Include |
|---|---|---|---|
| **Startup** | Start takes too long | Restart | Same endpoint as liveness, more patience |
| **Liveness** | Only a restart can help | Restart | Internal state only. **Never a dependency** |
| **Readiness** | *This instance* cannot serve | Out of rotation | Local state: warm cache, loaded model |

If **all** instances share a dependency, putting it in readiness takes out all of them at once. Handle it with a [circuit breaker](../../09-microservices-patterns/circuit-breaker-resilience4j) and an alert instead. Boot's default `readiness` group contains only the application's own state.

A custom check of *local* state:

```java
@Component
class PriceCacheHealthIndicator implements HealthIndicator {      // component name: "priceCache"
    private final PriceCache cache;

    PriceCacheHealthIndicator(PriceCache cache) { this.cache = cache; }

    @Override
    public Health health() {
        return cache.isLoaded() ? Health.up().build() : Health.outOfService().build();
    }
}
```

In Boot 4 these types are in `org.springframework.boot.health.contributor`. In Boot 3 they were in `org.springframework.boot.actuate.health`.

**Warm-up** fits in an `ApplicationRunner`. The web server is already listening, but readiness turns `UP` only after all runners finish:

```java
@Bean
ApplicationRunner warmUp(PriceCache cache) {
    return args -> cache.loadTopSellers();
}
```

In a test with a 3-second runner, `/actuator/health/readiness` first returned `503 {"status":"OUT_OF_SERVICE"}` and then `200 {"status":"UP"}`.

> **Code:** [`HealthChecker`](../../03-load-balancing-and-proxies/load-balancers/src/main/java/com/sysdesign/lb/health/HealthChecker.java) shows the other side: rise and fall thresholds, and `detectionTime` for how long a dead instance keeps receiving traffic.

## 5. Scenario: Zero-Downtime Shutdown

Every deployment causes a few 502s, although shutdown is graceful. The cause is a **race**: Kubernetes sends SIGTERM and removes the endpoint *at the same time*, and proxies learn about it a little later.

```mermaid
sequenceDiagram
    participant K as Kubernetes
    participant L as Load balancer
    participant P as Pod
    K->>P: start termination, run preStop sleep 10 s
    K->>L: remove endpoint
    L->>P: a few late requests
    P-->>L: still served
    Note over L: routing updated
    K->>P: SIGTERM after preStop
    Note over P: refuses new requests,<br/>finishes active ones (max 20 s)
    P-->>K: exit 0
    Note over K: SIGKILL only if the grace period<br/>(45 s) is exceeded
```

The numbers must add up:

```
preStop 10 s + shutdown phase 20 s + margin 15 s = terminationGracePeriodSeconds 45 s
```

The Kubernetes default grace period is 30 s. A 10 s `preStop` and Boot's default 30 s phase already exceed it, and slow requests are killed.

In a test on Boot 4.2.1, shutdown was triggered during a 3-second request. The request finished with 200, a new connection was refused, and the process ended with exit code 0.

Graceful shutdown covers web requests. Check other work too:

| Work | What to do |
|---|---|
| `@Async` and scheduled tasks | `spring.task.execution.shutdown.await-termination: true` with a period |
| Kafka and Rabbit listeners | Containers stop with the context; keep each record's work shorter than the phase |
| Long jobs | Make them resumable: checkpoint and be [idempotent](../../07-distributed-systems/idempotency) |
| WebSocket and SSE clients | Close them and let clients reconnect with jitter |

> **Code:** `close()` in [`LoadLevelingQueue`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/async/LoadLevelingQueue.java) drains a queue with a deadline, the same idea by hand.

## 6. Scenario: Exposing Actuator Safely

```mermaid
flowchart LR
    NET["Internet"] --> ING["Ingress"] --> APP["Port 8080<br/>application"]
    subgraph Pod["Pod"]
        APP
        MGT["Port 8081<br/>Actuator"]
    end
    KUBE["Kubelet probes"] --> MGT
    PROM["Prometheus"] --> MGT
    ING -.-x|"no route"| MGT
```

| Endpoint | Risk | Rule |
|---|---|---|
| `health` | Low without details | Expose; `show-details: never` or `when-authorized` |
| `prometheus`, `metrics` | Reveals structure and volume | Internal only |
| `loggers` | Can be changed remotely | Authenticated operators |
| `env`, `configprops` | Configuration and possibly secrets | Do not expose |
| `heapdump`, `threaddump` | **Contains passwords, tokens and personal data** | Do not expose |
| `shutdown` | Stops the service | Do not expose |

A separate port is a network boundary, not authentication. Add a network policy, and Spring Security for anything beyond health and metrics.

> **Trade-off:** with a separate port, probes can succeed while the *main* port is stuck. `management.endpoint.health.probes.add-additional-paths: true` serves `/livez` and `/readyz` on the main port and avoids this.

## 7. Scenario: One Slow Dependency

A partner slows from 50 ms to 30 s. Without a timeout, each request waits, and every thread or connection is soon taken.

```mermaid
flowchart LR
    REQ["Request"] --> L1["Rate limit"] --> L2["Server<br/>max connections"] --> L3["Concurrency limit<br/>per dependency"] --> L4["Connect and<br/>read timeout"] --> DEP["Partner"]
    L3 -.->|full| F["Fallback or 503"]
    L4 -.->|slow| F
```

Every layer needs a limit, and outer limits should be reached before inner resources run out. Details are in [Retry, Timeout and Bulkhead](../../09-microservices-patterns/retry-timeout-bulkhead).

> **Code:** [`GracefulDegradation`](../../01-fundamentals/availability-and-reliability/src/main/java/com/sysdesign/availability/degradation/GracefulDegradation.java) returns a fallback after a timeout and marks the result as degraded.

## 8. Reference Configuration

```yaml
# application.yaml, Spring Boot 4.x
spring:
  application.name: pricing
  threads.virtual.enabled: true
  lifecycle.timeout-per-shutdown-phase: 20s
  jpa.open-in-view: false
  http.clients:
    connect-timeout: 500ms
    read-timeout: 1s
  datasource.hikari:
    maximum-pool-size: 20
    connection-timeout: 1000

management:
  server.port: 8081
  endpoints.web.exposure.include: health,info,prometheus
  endpoint.health:
    probes.add-additional-paths: true              # /livez and /readyz on the main port
    group.readiness.include: readinessState,priceCache
  metrics.distribution.percentiles-histogram:
    http.server.requests: true                     # needed for p99 across instances
```

The `prometheus` endpoint also needs `micrometer-registry-prometheus` on the class path.

```yaml
# Kubernetes container (excerpt)
terminationGracePeriodSeconds: 45                  # pod level
containers:
  - name: pricing
    resources:
      requests: { cpu: "1", memory: 2Gi }
      limits:   { memory: 2Gi }                    # no CPU limit: avoids throttling, needs sane requests
    lifecycle:
      preStop:
        sleep: { seconds: 10 }
    startupProbe:
      httpGet: { path: /livez, port: 8080 }
      periodSeconds: 5
      failureThreshold: 30                         # up to 150 s to start
    livenessProbe:
      httpGet: { path: /livez, port: 8080 }
      periodSeconds: 10
      failureThreshold: 3
    readinessProbe:
      httpGet: { path: /readyz, port: 8080 }
      periodSeconds: 5
```

Configuration should fail at startup, not on the first request:

```java
@Validated
@ConfigurationProperties("pricing")
record PricingProperties(
        @NotNull URI baseUrl,
        @NotNull Duration timeout,
        @Min(1) @Max(200) int maxConcurrent) {}
```

Report an unrecoverable state yourself, and use it rarely:

```java
AvailabilityChangeEvent.publish(events, this, LivenessState.BROKEN);   // Kubernetes restarts the pod
```

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Dependency in readiness vs not | Stops hopeless traffic; can remove all pods | Allows partial service; needs fallbacks |
| Separate management port vs same | Easy to isolate; may hide a stuck main port | Honest probes; must be protected in the app |
| CPU limit vs request only | Predictable neighbours; throttling hurts p99 | Uses spare CPU; needs good requests |
| Fail on startup vs start degraded | Errors found at deploy time | Starts during a dependency outage |
| Long vs short drain time | Fewer lost requests; slower rollouts | Fast rollouts; long requests are cut |
| Shared starter vs per-team settings | Consistent, upgraded once | Flexible; drifts apart |

## 10. Anti-patterns

- **Checking the database in liveness.**
- **Using one endpoint for both probes.**
- **`exposure.include: "*"`** in production.
- **No `startupProbe` for a slow starter:** liveness kills it during startup, forever.
- **Grace period shorter than preStop plus drain time.**
- **Starting Java through a shell script without `exec`.** The shell gets SIGTERM, and the JVM is killed without a shutdown.
- **Running Flyway from every replica with a long migration.** See [Schema Migrations](../../05-databases/schema-migrations-flyway).
- **High-cardinality metric tags** such as user ID. They overload Prometheus.
- **Same image, different build per environment.**

## 11. Design Checklist

- [ ] Liveness has no external dependency
- [ ] Readiness covers warm-up and local state only, or the exception is documented
- [ ] A startup probe covers the slowest realistic start
- [ ] preStop + drain time fits inside the grace period
- [ ] The JVM receives SIGTERM (process 1 or `exec`)
- [ ] Background work stops cleanly or can resume
- [ ] Only the needed Actuator endpoints are exposed, on an internal path
- [ ] Every client, pool and queue has a limit and a timeout
- [ ] Configuration is typed and validated at startup
- [ ] Latency histograms, error rate and saturation have dashboards and alerts
- [ ] Logs are structured and carry a trace ID
- [ ] A rolling deployment under load was tested with zero failed requests

---

## 12. Interview Questions

1. **Liveness vs readiness?**
   Liveness failure restarts the instance; readiness failure only stops traffic. Liveness asks "is a restart the cure?", readiness asks "can this instance serve now?".

2. **Should readiness check the database?**
   Usually not. All instances share it, so all leave rotation together. Use a circuit breaker, fallbacks and alerts.

3. **Why do 502s appear during deployments despite graceful shutdown?**
   Routing updates lag behind termination. A short `preStop` sleep keeps serving until the endpoint is removed.

4. **What happens to requests during graceful shutdown?**
   The server refuses new ones and waits for active ones up to the phase timeout. What remains is cut off.

5. **How do you secure Actuator?**
   Expose the minimum, keep it on an internal network path, authenticate the rest, and never expose heap dumps or environment values.

6. **How do you prevent slow requests just after a deployment?**
   Warm up before readiness, use slow start at the balancer, give the pod enough CPU for JIT compilation, and roll out gradually.

7. **Which metrics do you alert on?**
   User-facing symptoms: error rate and latency against the SLO. Saturation of pools, heap and CPU helps with the diagnosis.

8. **How do you get 40 teams to do all this?**
   A shared starter with safe defaults, a service template and an automated check in the pipeline. Documents alone do not work.

---

## 13. References

- Spring Boot reference, *Production-ready Features*, *Graceful Shutdown* and *Kubernetes Probes* (docs.spring.io)
- Kubernetes documentation, *Configure Liveness, Readiness and Startup Probes* and *Pod Lifecycle*
- Michael Nygard, *Release It!* (2nd ed., 2018)
- Google, *Site Reliability Engineering*, chapter 27, *Reliable Product Launches at Scale*
- Susan Fowler, *Production-Ready Microservices* (2016)
- OWASP, *Security Misconfiguration* (owasp.org)
