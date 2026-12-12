# 01. Micrometer Fundamentals

> **One line:** Micrometer is *SLF4J for metrics*. You instrument once against a vendor-neutral API, and a pluggable
> `MeterRegistry` turns the measurements into whatever your monitoring backend speaks (Prometheus, OTLP, Datadog,
> CloudWatch, New Relic, and others).

## 1. Why it exists (architect's view)

Before Micrometer, every monitoring vendor shipped its own client library. Switching from Graphite to Prometheus meant
touching every instrumented class. Micrometer separates three concerns:

| Concern | Who owns it | Micrometer piece |
|---|---|---|
| *What* to measure (business + technical signals) | Application teams | `Counter`, `Timer`, `Gauge`... and `Observation` |
| *How* to name/tag/filter/limit it | Platform team | `MeterFilter`, common tags, conventions |
| *Where* it goes and in what format | Platform/SRE | `MeterRegistry` implementations |

Choosing the backend becomes a **deployment decision, not a code decision**. That's the main architectural value.

## 2. Core building blocks

```
 ┌──────────────────────────── application code ───────────────────────────┐
 │  Counter / Timer / Gauge / DistributionSummary / LongTaskTimer           │
 │  Observation (one API → metrics + traces + logs)                         │
 └──────────────────────────────┬───────────────────────────────────────────┘
                                │ register / record
                  ┌─────────────▼──────────────┐
                  │  MeterFilter chain          │  deny / rename / common tags /
                  │  (accept, map, configure)   │  cardinality cap / histogram config
                  └─────────────┬──────────────┘
                  ┌─────────────▼──────────────┐
                  │  CompositeMeterRegistry     │  (Spring Boot creates this)
                  └──────┬───────────────┬──────┘
            ┌────────────▼───┐     ┌─────▼──────────────┐
            │ Prometheus      │     │ OTLP registry      │ ...one per backend
            │ (pull: scrape)  │     │ (push: every step) │
            └────────────────┘     └────────────────────┘
```

### Meter
A named, tagged measurement instrument. **Identity = name + tags.** Asking the registry for the same name and tags
returns the *same* instance (see `MeterBasicsTest.sameNameAndTagsReturnTheSameMeter`).

### MeterRegistry
Creates and holds meters. Each implementation knows one backend's data model:

- `SimpleMeterRegistry`: in memory, no export. Use it in tests and as a fallback.
- `PrometheusMeterRegistry`: keeps cumulative values and renders the text exposition format on scrape.
- `OtlpMeterRegistry`: pushes to an OpenTelemetry collector every `step`.
- `CompositeMeterRegistry`: fans out to many registries. Spring Boot wires the auto-configured ones into it.

### Tags (dimensions)
Key/value pairs that slice a metric: `http.server.requests{method=GET, uri=/orders/{id}, status=200}`.
This is **dimensional** metrics, unlike hierarchical names (`orders.web.placed`). Every unique combination of tag values
is a separate **time series** stored by your backend. That's where cardinality, and cost, comes from
(see [06](06-naming-tags-cardinality.md)).

### Naming convention
Write names in **dot.separated.lowercase**. Each registry translates them into its backend's convention:

| Micrometer | Prometheus | Notes |
|---|---|---|
| `orders.placed` (Counter, baseUnit=orders) | `orders_placed_orders_total` | `_total` suffix for counters, unit appended |
| `payment.charge` (Timer) | `payment_charge_seconds_count/_sum/_max/_bucket` | Prometheus base unit is seconds |
| `inventory.stock.level` (Gauge, baseUnit=units) | `inventory_stock_level_units` | |

You never hard-code `_total` or `_seconds`. That's the registry's job.

## 3. Push vs pull, and step vs cumulative

| | Pull (Prometheus) | Push (OTLP, Datadog, CloudWatch...) |
|---|---|---|
| Who initiates | Backend scrapes `/actuator/prometheus` | App sends every `step` (default 1m) |
| Value semantics | **Cumulative** counters since start; backend computes `rate()` | Usually **step/delta**: counts per interval |
| Service discovery | Needed (k8s SD, Consul...) | Not needed, but needs egress + auth to the collector |
| Short-lived jobs | Bad (may die before scrape) → Pushgateway | Good |
| Failure mode | Missed scrape = gap; next scrape catches up (cumulative) | Failed push = lost interval unless retried |

Micrometer hides this from your code: `counter.increment()` is identical in both models.

## 4. Micrometer vs OpenTelemetry: how they relate

A frequent architecture question:

- **OpenTelemetry (OTel)** is a CNCF standard: a wire protocol (OTLP), semantic conventions, SDKs, and the Collector.
- **Micrometer** is an instrumentation facade, the default in the Spring ecosystem.

They're **complementary, not competing**, in Spring Boot 4:

- `spring-boot-starter-opentelemetry` = **Micrometer Observation API** in your code
  → **Micrometer Tracing** → **OTel bridge** (`micrometer-tracing-bridge-otel`) → OTel SDK → **OTLP** exporter.
- Metrics can leave through the **OTLP registry** (`micrometer-registry-otlp`) to the same collector.
- Spring's own instrumentation (MVC, WebClient, RestClient, JDBC, Kafka, `@Scheduled`...) is written against the
  Observation API, so it works with whichever backend you choose.

**Decision guide**

| Situation | Recommendation |
|---|---|
| Spring Boot shop, Prometheus/Grafana already in place | Micrometer + Prometheus registry; tracing via OTel bridge |
| Org standardising on OTel Collector as the single ingest point | Micrometer Observation + OTLP for metrics and traces (no code changes) |
| Polyglot estate, OTel Java agent already mandated | Agent for auto-instrumentation; keep Micrometer for custom business meters (bridged) |
| Need vendor portability above all | Instrument against Micrometer/Observation, keep export config-only |

## 5. Module map (Micrometer 1.18 / Micrometer Tracing 1.8 / Spring Boot 4.2)

| Artifact | Purpose |
|---|---|
| `micrometer-core` | Meter types, registries, filters, binders, `@Timed` / `@Counted` |
| `micrometer-observation` | `Observation`, `ObservationRegistry`, conventions, handlers, `@Observed` |
| `micrometer-tracing` + `-bridge-otel` / `-bridge-brave` | Tracer facade, span handlers, propagation, baggage |
| `micrometer-registry-*` | One per backend (prometheus, otlp, datadog, cloudwatch2...) |
| `micrometer-observation-test` | `TestObservationRegistry` + AssertJ assertions |
| `spring-boot-starter-actuator` | Auto-configuration, `/actuator/metrics`, `/actuator/prometheus` |
| `spring-boot-starter-opentelemetry` | Tracing via OTel bridge + OTLP exporters (Boot 4) |
| `spring-boot-starter-aspectj` | Needed for `@Timed`, `@Counted`, `@Observed` aspects (Boot 4 name) |

## Key takeaways
1. Instrument once against Micrometer; choose the backend in configuration.
2. A meter = name + tags; every tag combination is a stored time series.
3. Push vs pull changes operations (discovery, egress, short-lived jobs), not code.
4. In Spring Boot 4, Micrometer (API) and OpenTelemetry (wire + collector) work together.

Next: [02. Meter types](02-meter-types.md)
