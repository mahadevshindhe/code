# 02. Meter Types: Choosing the Right Instrument

> Pick the meter from the **question you'll ask on the dashboard**, not from the code you're writing.

| Question | Meter | Code in this repo |
|---|---|---|
| How often does X happen? (rate) | `Counter` | `OrderService` → `orders.placed`, `orders.failed` |
| How many/much is there *right now*? | `Gauge` | `OrderService` → `orders.stored`, `orders.in.flight`; `InventoryMetrics` |
| How long does X take? How often? | `Timer` | `@Timed` on `OrderService.find`; `payment.charge` via Observation |
| How big is X? (non-time distribution) | `DistributionSummary` | `OrderService` → `orders.amount` |
| How long have *in-progress* tasks been running? | `LongTaskTimer` | `OrderService.generateReport` |
| Count kept by someone else (monotonic) | `FunctionCounter` | `InventoryMetrics` → `inventory.restocks` |
| Time kept by someone else | `FunctionTimer` | (e.g. cache load time from Caffeine stats) |

---

## 1. Counter

Monotonically increasing. Query it as a **rate**, never as an absolute value. The value resets on restart, and
`rate()`/`increase()` handle that.

```java
Counter.builder("orders.placed")
        .description("Orders accepted")
        .baseUnit("orders")
        .tag("channel", "web")
        .register(registry)
        .increment();
```

**Dynamic tags, the modern way (`MeterProvider`, Micrometer 1.12+):** build once, add the varying tags per call.

```java
// field
private final MeterProvider<Counter> ordersPlaced =
        Counter.builder("orders.placed").baseUnit("orders").withRegistry(registry);
// hot path
ordersPlaced.withTags("channel", channel).increment();
```

PromQL: `sum by (channel) (rate(orders_placed_orders_total[5m]))`

**Don't** use a counter for something that can go down (queue size → gauge), and **don't** count durations
(→ timer).

## 2. Gauge

A sampled *current value*, read when the registry publishes or gets scraped. You don't "set" a gauge; you point it at
state.

```java
// Observe an object with a function
Gauge.builder("orders.stored", orders, Map::size).register(registry);

// Or let the registry wrap a number you mutate
AtomicInteger inFlight = registry.gauge("orders.in.flight", new AtomicInteger());
inFlight.incrementAndGet();
```

**Pitfalls**
- Micrometer keeps a **weak reference** to the observed object. If nothing else references it, it's garbage
  collected and the gauge reports `NaN`. Keep the object in a field (as `OrderService` does).
- Gauge functions run **on the scrape thread**. Keep them O(1). Never run a database query in a gauge function; cache
  the value instead.
- Gauges of *things you could count* (e.g. "total orders") are wrong. Use a counter so the rate survives restarts.
- Sum gauges with care across instances: `sum(orders_in_flight)` is meaningful; `sum(cpu_usage)` usually isn't.

## 3. Timer

Records **count, total time and max** of short-lived events. With histogram options it also records the
**latency distribution**.

```java
Timer timer = Timer.builder("db.query")
        .tag("table", "orders")
        .publishPercentileHistogram()                 // buckets → aggregatable percentiles
        .serviceLevelObjectives(Duration.ofMillis(100), Duration.ofMillis(250))
        .minimumExpectedValue(Duration.ofMillis(1))
        .maximumExpectedValue(Duration.ofSeconds(5))
        .register(registry);

timer.record(() -> repository.findAll());           // wrap code
timer.record(Duration.ofMillis(42));                  // record a known duration

Timer.Sample sample = Timer.start(registry);          // start/stop split, tags known only at the end
String outcome = callSomething();
sample.stop(registry.timer("checkout", "outcome", outcome));
```

Declaratively, through `TimedAspect` (enabled by `management.observations.annotations.enabled=true`):

```java
@Timed(value = "orders.lookup", histogram = true, extraTags = {"store", "memory"})
public Optional<Order> find(String id) { ... }
```

Prometheus output: `_count`, `_sum`, `_max`, and `_bucket{le=...}` if histograms are on.

### Percentiles: the most important design decision in this file

| Option | How | Aggregatable across instances? | Cost |
|---|---|---|---|
| `publishPercentiles(0.95, 0.99)` | Computed **in the app** | ❌ **No.** You can't average p99s | Low (1 series per percentile) |
| `publishPercentileHistogram()` | Buckets; backend computes `histogram_quantile` | ✅ **Yes** | ~70-280 bucket series per tag combination |
| `serviceLevelObjectives(...)` | Only the buckets you name | ✅ Yes, for "% under X ms" | Very low |

**Architect rule:** for anything running more than one replica, use **histograms or SLO buckets**, never
client-side percentiles. Bound the bucket range with `minimumExpectedValue` / `maximumExpectedValue` to control cost.

PromQL p99 across all pods:
```promql
histogram_quantile(0.99, sum by (le, uri) (rate(http_server_requests_seconds_bucket[5m])))
```

## 4. DistributionSummary

Same as a Timer, for values that **aren't time**: payload bytes, order value, batch size, items per cart.

```java
DistributionSummary.builder("orders.amount")
        .baseUnit("usd")
        .publishPercentileHistogram()
        .serviceLevelObjectives(10, 50, 100, 500, 1000)
        .minimumExpectedValue(1.0)
        .maximumExpectedValue(5_000.0)
        .register(registry)
        .record(order.amount().doubleValue());
```

`scale(…)` lets you record in one unit and publish in another.

## 5. LongTaskTimer

A Timer only reports *after* the task finishes. A 2-hour batch job that hangs is invisible to it.
A `LongTaskTimer` reports **active task count** and **current duration while tasks run**.

```java
LongTaskTimer reportTimer = LongTaskTimer.builder("orders.report.generation").register(registry);
return reportTimer.record(() -> buildReport());

// or manually
LongTaskTimer.Sample s = reportTimer.start();
try { ... } finally { s.stop(); }
```

Use for: batch jobs, migrations, long polls, file uploads, `@Scheduled` jobs. Alert on `_max` (oldest running task).
`@Timed(longTask = true)` exists too.

## 6. FunctionCounter / FunctionTimer / TimeGauge

Wrap counts and timings that **another library already maintains**, without double bookkeeping:

```java
FunctionCounter.builder("inventory.restocks", restocks, LongAdder::sum).register(registry);
FunctionTimer.builder("cache.loads", cache, c -> c.stats().loadCount(),
        c -> c.stats().totalLoadTime(), TimeUnit.NANOSECONDS).register(registry);
TimeGauge.builder("uptime", runtime, TimeUnit.MILLISECONDS, RuntimeMXBean::getUptime).register(registry);
```

## 7. MeterBinder: packaging a set of meters

Micrometer's own JVM, system, Tomcat, Hikari, Kafka metrics are all `MeterBinder`s. Spring Boot calls
`bindTo(registry)` for every `MeterBinder` **bean**, once the registry is fully configured (filters applied).

```java
@Component
public class InventoryMetrics implements MeterBinder {
    public void bindTo(MeterRegistry registry) {
        stockBySku.forEach((sku, level) -> Gauge.builder("inventory.stock.level", level, AtomicInteger::get)
                .tag("sku", sku).register(registry));
    }
}
```

Prefer a `MeterBinder` over registering meters in a `@PostConstruct`. It's ordered correctly, testable, and
reusable as a library.

## 8. Built-in binders you get free with Spring Boot

`jvm.memory.*`, `jvm.gc.*`, `jvm.threads.*` (including virtual threads), `jvm.classes.*`, `process.cpu.usage`,
`system.cpu.usage`, `process.uptime`, `logback.events`, `tomcat.*`, `hikaricp.*`, `executor.*`, `cache.*`,
`http.server.requests`, `http.client.requests`, `spring.data.repository.invocations`, `kafka.*`, `mongodb.*`...

## Cheat sheet

```
increments only?               → Counter (query with rate)
current level, goes up & down? → Gauge (point at state, keep strong ref)
how long, short tasks?         → Timer (+ histogram/SLO buckets)
how long, still running?       → LongTaskTimer
how big, not time?             → DistributionSummary
someone else keeps the count?  → FunctionCounter / FunctionTimer
group of related meters?       → MeterBinder bean
```

Runnable proof of every bullet: `src/test/java/com/example/micrometer/basics/MeterBasicsTest.java`.

Next: [03. Spring Boot integration](03-spring-boot-integration.md)
