# 04. The Observation API and Distributed Tracing

> **One line:** *Instrument once, observe many ways.* An `Observation` describes "something happened, with this name,
> these key values, this duration and maybe this error". **Handlers** turn it into metrics, spans, logs or audit events.

## 1. Why Observation (Micrometer 1.10+, Spring Boot 3+)

Before, a team instrumented the same code three times: a `Timer` for metrics, a `Span` for tracing, a log line for
debugging. With three APIs, three sets of names and tags drifted apart. The Observation API makes it one call:

```
                Observation.start()  ──► scope (traceId in MDC) ──► stop()/error()
                         │
     ┌───────────────────┼──────────────────────────┬───────────────────────────┐
     ▼                   ▼                          ▼                           ▼
DefaultMeterObservation  TracingObservationHandler  PropagatingSender/Receiver  your ObservationHandler
Handler → Timer          → Span                     → inject/extract headers   → logs, audit...
"payment.charge"         "charge card"              (traceparent)              SlowPaymentLoggingHandler
```

All of Spring's own instrumentation uses this API (MVC, WebFlux, RestClient, WebClient, JDBC via datasource-micrometer,
Kafka, RabbitMQ, `@Scheduled`, Spring Security, Spring Data repositories), so your custom observations sit naturally
next to it in a trace.

## 2. Vocabulary

| Term | Meaning |
|---|---|
| `ObservationRegistry` | Holds handlers, predicates, filters. Boot auto-configures it. `ObservationRegistry.NOOP` disables everything |
| `Observation` | One unit of work. Lifecycle: `createNotStarted` → `start` → `openScope` → (`event`) → `error` → `stop` |
| `Observation.Context` | Mutable bag of data that travels through the lifecycle. Subclass it for domain data |
| **Low-cardinality** key values | Bounded values (method, outcome, status). Become **metric tags** *and* span attributes |
| **High-cardinality** key values | Unbounded values (order id, amount, user id). Span attributes **only**, never metric tags |
| `ObservationConvention` | Decides name, contextual name and key values from the context. Keeps naming separate from business code |
| `ObservationHandler` | Reacts to lifecycle events (`onStart`, `onError`, `onEvent`, `onScopeOpened`, `onStop`) |
| `ObservationPredicate` | Decides whether an observation is recorded at all |
| `ObservationFilter` | Mutates the context just before `stop` (e.g. add a region key value) |
| **Name vs contextual name** | Name → metric name (`payment.charge`); contextual name → span name (`charge card`) |

## 3. Programmatic usage: the full pattern (see `payment/`)

**Step 1: a context carrying domain data**
```java
public class PaymentContext extends Observation.Context {
    private final String method;
    private final BigDecimal amount;
    private String outcome = "unknown";
    // getters/setters
}
```

**Step 2: a convention (naming policy, separate from code)**
```java
public class PaymentObservationConvention implements ObservationConvention<PaymentContext> {
    public String getName() { return "payment.charge"; }
    public String getContextualName(PaymentContext c) { return "charge " + c.getMethod(); }
    public KeyValues getLowCardinalityKeyValues(PaymentContext c) {
        return KeyValues.of("payment.method", c.getMethod(), "outcome", c.getOutcome());
    }
    public KeyValues getHighCardinalityKeyValues(PaymentContext c) {
        return KeyValues.of("payment.amount", c.getAmount().toPlainString());
    }
    public boolean supportsContext(Observation.Context c) { return c instanceof PaymentContext; }
}
```

**Step 3: observe**
```java
PaymentContext context = new PaymentContext(method, amount);
Observation.createNotStarted(customConvention, PaymentObservationConvention.INSTANCE, () -> context, registry)
        .observe(() -> callProvider(context));
```

`observe()` = `start()` + `openScope()` + run + `error(e)` on exception + `stop()`. Key values are read from the
convention **at stop**. That's why `outcome`, set inside `callProvider`, ends up as a tag.

**Result in Prometheus** (verified by running this app):
```
payment_charge_seconds_count{error="none",outcome="approved",payment_method="card",team="orders",...} 4
payment_charge_seconds_count{error="PaymentDeclinedException",outcome="declined",payment_method="upi",...} 1
```
The `error` tag comes from `DefaultMeterObservationHandler`; `team` comes from `management.observations.key-values`.
The high-cardinality `payment.amount` is **absent** from metrics but present on the span.

**Manual lifecycle** (when the work doesn't fit in a lambda, e.g. callbacks):
```java
Observation obs = Observation.createNotStarted("inventory.reserve", registry)
        .lowCardinalityKeyValue("warehouse", "eu-1")
        .start();
try (Observation.Scope scope = obs.openScope()) {
    obs.event(Observation.Event.of("stock.checked"));
    reserve();
} catch (Exception e) {
    obs.error(e);
    throw e;
} finally {
    obs.stop();
}
```

## 4. Custom handler: a third signal from the same instrumentation point

```java
@Component
class SlowPaymentLoggingHandler implements ObservationHandler<PaymentContext> {
    public void onStart(PaymentContext ctx) { ctx.put(START, System.nanoTime()); }
    public void onError(PaymentContext ctx) { log.warn("Payment failed ..."); }
    public void onStop(PaymentContext ctx)  { if (slow) log.info("Slow payment ..."); }
    public boolean supportsContext(Observation.Context ctx) { return ctx instanceof PaymentContext; }
}
```

> ⚠️ **Lesson verified in this repo:** `onError` and `onStop` run **after the scope has closed**, so the MDC no longer
> holds `traceId`/`spanId` and those log lines aren't correlated. Code that runs *inside* `observe(...)`
> (`PaymentGateway.callProvider`) logs **with** the trace id:
> ```
> INFO ... [order-service] [nio-8089-exec-1] [120aa022430a1411878bb70122be8423-fc4c3291de875c35] c.e.m.payment.PaymentGateway : Charging method=card
> ```
> To correlate inside a handler, read the span from the context (`TracingObservationHandler.TracingContext`) or log in
> `onScopeOpened`.

## 5. Overriding conventions (governance without code changes)

- **Per call site**: pass a `customConvention` (see `PaymentGatewayTest.customConventionOverridesTheDefaultName`).
- **Globally for Spring's built-in observations**: register a bean extending e.g.
  `DefaultServerRequestObservationConvention` and override `getLowCardinalityKeyValues` to add a `tenant.tier` tag,
  or rename `http.server.requests` with `management.observations.http.server.requests.name`.
- **Documented observations**: enumerate names and keys in an `ObservationDocumentation` enum. The
  `micrometer-docs-generator` can generate a catalogue of all metrics and spans from it, useful for a platform metrics
  catalogue.

## 6. Distributed tracing with Micrometer Tracing

### How a trace is formed
1. Incoming HTTP request: the server observation **extracts** `traceparent` (W3C) and continues the trace, or starts a
   new one.
2. Each nested observation (`orders.recent`, `payment.charge`) becomes a **child span** because the parent is in
   scope (thread-local, propagated through `context-propagation`).
3. Outgoing `RestClient`/`WebClient`/Kafka calls **inject** `traceparent` into headers.
4. Finished spans are batched and exported over OTLP to a collector → Tempo/Jaeger/Zipkin/vendor.

### Key configuration
```yaml
management:
  tracing:
    sampling.probability: 0.1          # head-based: 10% of traces
    propagation.type: w3c              # w3c (default) or b3, or both for migration
    baggage:
      remote-fields: tenant-id         # propagated across services
      correlation.fields: tenant-id    # also put into MDC → logs
  otlp.tracing.export.enabled: true
  opentelemetry.tracing.export.otlp.endpoint: http://collector:4318/v1/traces
```

> ⚠️ **Boot 4 trap (verified):** `management.tracing.export.enabled=false` doesn't just stop export. It disables
> the tracer, so no spans are created and **no traceId appears in logs**. To run without a collector, turn off only
> the exporter: `management.otlp.tracing.export.enabled=false`. That's what `application.yml` here does.

### Sampling strategies (architect decision)

| Strategy | Where | Pros | Cons |
|---|---|---|---|
| Head-based probability (Micrometer `sampling.probability`) | App, at trace start | Cheap, simple | Misses rare errors/slow traces |
| Parent-based | App | Consistent decision across services | Needs the edge to decide well |
| Tail-based | OTel Collector (`tail_sampling` processor) | Keep 100% of errors and slow traces | Collector needs memory and state; all spans must be exported first |
| Rate-limited | App/collector | Predictable cost | Can bias towards hot endpoints |

Common production setup: **app samples 100% (or high), collector does tail sampling** (keep errors, latency > p99,
plus 5% baseline).

### Exemplars: linking metrics to traces
With tracing active, Prometheus histograms carry **exemplars** (a trace id attached to a bucket sample). In Grafana
you click a latency spike and jump straight to a trace from that bucket. Requirements: histogram buckets enabled, the
OpenMetrics format, and Prometheus started with `--enable-feature=exemplar-storage` (set in `infra/compose.yaml`).

### Async and reactive propagation
- `@Async`, executors: wrap with `ContextSnapshotFactory` / Boot's context-propagating task decorator
  (`spring.task.execution` executors are decorated automatically when tracing is on).
- Reactor: enable `Hooks.enableAutomaticContextPropagation()` (Boot does this with
  `spring.reactor.context-propagation=auto`).
- Virtual threads: thread-locals work per virtual thread; propagation to child tasks still needs context capture.

## 7. Choosing: Observation vs Timer vs annotations

| Need | Use |
|---|---|
| Latency + trace span for a business operation | `Observation` (programmatic) or `@Observed` |
| Pure business count/amount, no span | `Counter` / `DistributionSummary` |
| Metric-only timing of an internal hot loop (span would be noise) | `Timer` / `@Timed` |
| Outcome-dependent tags | Programmatic `Observation` with a context + convention |
| Library code shipped to other teams | `Observation` + `ObservationDocumentation` + overridable convention |

Next: [05. Backends and export](05-backends-and-export.md)
