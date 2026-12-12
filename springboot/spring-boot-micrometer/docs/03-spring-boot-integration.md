# 03. Micrometer in Spring Boot 4

## 1. What the starters give you

```xml
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-actuator</artifactId></dependency>
<dependency><groupId>io.micrometer</groupId><artifactId>micrometer-registry-prometheus</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-opentelemetry</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-aspectj</artifactId></dependency>
```

Auto-configuration then provides:

| Bean / feature | Notes |
|---|---|
| `MeterRegistry` (a `CompositeMeterRegistry`) | One child per `micrometer-registry-*` on the classpath |
| `ObservationRegistry` | With a `DefaultMeterObservationHandler` (→ timers) and tracing handlers (→ spans) |
| Built-in binders | JVM, process, system, logback, Tomcat, Hikari, executors, caches... |
| HTTP server/client observations | `http.server.requests`, `http.client.requests` (RestClient, WebClient, RestTemplate built from the builders) |
| `/actuator/metrics`, `/actuator/prometheus` | Once exposed via `management.endpoints.web.exposure.include` |
| `TimedAspect`, `CountedAspect`, `ObservedAspect` | When `management.observations.annotations.enabled=true` and AspectJ is present |
| Log correlation | `traceId`/`spanId` in the log pattern and MDC when a tracer is active |

> **Boot 4 module note:** Actuator's metric support moved into `spring-boot-micrometer-metrics`,
> `spring-boot-micrometer-observation` and `spring-boot-micrometer-tracing(-opentelemetry)`. Test helpers moved to
> `spring-boot-starter-micrometer-metrics-test` (`@AutoConfigureMetrics`). The AOP starter is now
> `spring-boot-starter-aspectj`.

## 2. Inject and use `MeterRegistry`

```java
@Service
public class OrderService {
    public OrderService(MeterRegistry registry, PaymentGateway gateway) {
        this.ordersPlaced = Counter.builder("orders.placed").withRegistry(registry);
        ...
    }
}
```

Register meters **once** (constructor or `MeterBinder`), then record on the hot path. Registration does a map lookup
plus filter evaluation; recording is just an atomic add.

## 3. Customisation hooks: where the platform team plugs in

Spring Boot automatically applies beans of these types:

| Bean type | Use for | Example here |
|---|---|---|
| `MeterFilter` | Deny/accept meters, rename, cap cardinality, per-meter histogram config | `MetricsConfig` |
| `MeterRegistryCustomizer<T>` | Registry-specific tweaks (common tags for one registry, config) | see below |
| `MeterBinder` | A group of custom meters | `InventoryMetrics` |
| `ObservationPredicate` | Skip observations (e.g. actuator, health checks) | `MetricsConfig.ignoreActuatorRequests` |
| `ObservationHandler` | Add behaviour on start/stop/error (logging, auditing) | `SlowPaymentLoggingHandler` |
| `ObservationFilter` | Mutate the context before handlers see it (add/remove key values) | |
| `GlobalObservationConvention` | Change name/tags of Spring's built-in observations | |

```java
@Bean
MeterFilter orderChannelCardinalityLimit() {
    return MeterFilter.maximumAllowableTags("orders", "channel", 10, MeterFilter.deny());
}

@Bean
MeterRegistryCustomizer<PrometheusMeterRegistry> prometheusOnlyTags() {
    return registry -> registry.config().commonTags("scrape", "pull");
}

@Bean
ObservationPredicate ignoreActuatorRequests() {
    return (name, ctx) -> !(ctx instanceof ServerRequestObservationContext s
            && s.getCarrier().getRequestURI().startsWith("/actuator"));
}
```

> **Ordering caveat:** a `MeterFilter` only affects meters registered *after* it's added. Spring Boot adds filter
> beans before any binder runs. If you add filters by hand at runtime, you'll get inconsistent results.

## 4. Configuration reference (the properties that matter)

```yaml
management:
  endpoints.web.exposure.include: health,info,metrics,prometheus
  metrics:
    tags:                                # common tags on EVERY meter
      application: ${spring.application.name}
      region: ${REGION:local}
    enable:
      jvm.compilation: false             # property alternative to a deny MeterFilter
    distribution:
      percentiles-histogram:
        http.server.requests: true       # prefix match: applies to all meters starting with this name
      slo:
        http.server.requests: 50ms,100ms,250ms,500ms
      minimum-expected-value.http.server.requests: 5ms
      maximum-expected-value.http.server.requests: 2s
      percentiles:                       # client-side; NOT aggregatable, avoid for multi-replica
        some.local.timer: 0.95,0.99
  observations:
    annotations.enabled: true            # @Timed / @Counted / @Observed
    key-values:
      team: orders                       # low-cardinality key value on every observation
    enable:
      spring.security: false             # switch off observations by name prefix
    http.server.requests.name: http.server.requests
  tracing:
    sampling.probability: 0.1
  prometheus.metrics.export.enabled: true
  otlp:
    metrics.export:
      enabled: false
      url: http://collector:4318/v1/metrics
      step: 30s
```

All files in this repo use these exact property names, verified against Boot 4.2.0 metadata.

## 5. Annotation-driven instrumentation

| Annotation | Produces | Aspect |
|---|---|---|
| `@Timed` | Timer (`exception` + `class`/`method` tags) | `TimedAspect` |
| `@Counted` | Counter (`result`, `exception` tags) | `CountedAspect` |
| `@Observed` | Observation → Timer + span (+ handlers) | `ObservedAspect` |
| `@MeterTag` / `@ObservationKeyValue` | Turn a method parameter into a tag/key value | |

```java
@Timed(value = "orders.lookup", histogram = true)
public Optional<Order> find(String id) { ... }

@Counted("orders.cancel.attempts")
public Order cancel(String id) { ... }

@Observed(name = "orders.recent", contextualName = "list-recent-orders",
          lowCardinalityKeyValues = {"source", "memory"})
public List<Order> recent(int limit) { ... }
```

**Limits (Spring AOP proxies):**
- Only **public methods on Spring beans**, called **from another bean**. A self-invocation (`this.find()`) bypasses the
  proxy, so nothing is recorded.
- Not on `private`/`final` methods.
- Annotation tags are static. For tags known only at runtime, use the programmatic API or `@MeterTag` with a
  value resolver.

**When to use which:** prefer `@Observed` for new code (one annotation, metrics *and* tracing). Use `@Timed` when you
only want a metric and no span. Use the programmatic API when you need outcome tags decided inside the method.

## 6. Auto-instrumented `http.server.requests`

Every MVC/WebFlux endpoint gets a timer with these tags:
`method`, `uri` (**the template**, e.g. `/orders/{id}`), `status`, `outcome` (SUCCESS, CLIENT_ERROR, SERVER_ERROR...),
`exception`, plus your common tags.

The `uri` tag uses the template, which keeps cardinality bounded. Unmatched requests map to `UNKNOWN` / `NOT_FOUND`
instead of the raw path. Don't break this by building URLs with path variables in a `RestClient` call (use URI
templates there too).

## 7. Inspecting metrics locally

```bash
curl localhost:8080/actuator/metrics                                  # list names
curl "localhost:8080/actuator/metrics/orders.placed?tag=channel:web"  # drill down by tag
curl localhost:8080/actuator/prometheus | grep orders_                 # what Prometheus scrapes
```

## 8. Securing the endpoints

- Expose only what you need. `/actuator/prometheus` reveals class names, pool names, URIs and versions.
- Serve actuator on a separate management port (`management.server.port=8081`) that's reachable only inside the
  cluster network, or protect it with Spring Security (role `ACTUATOR`, or mTLS from Prometheus).
- Never put secrets, PII, emails, tokens or user IDs in tags. They become queryable, long-retention data.

Next: [04. Observation API and tracing](04-observation-api-and-tracing.md)
