# Micrometer: Reading Notes for Solution Architects

Concept notes plus a runnable **Spring Boot 4.2 / Micrometer 1.18 / Micrometer Tracing 1.8 / Java 26** Maven project.
Each concept in the docs maps to code you can run and a test that proves it.

## Folder structure

```
spring-boot-micrometer/
├── README.md                        ← you are here: reading path + concept→code map
├── pom.xml                          ← Maven build (Boot 4.2 parent); mvnw / mvnw.cmd wrapper
├── docs/
│   ├── 01-micrometer-fundamentals.md      facade, registries, dimensions, push vs pull, Micrometer vs OTel
│   ├── 02-meter-types.md                  Counter, Gauge, Timer, DistributionSummary, LongTaskTimer, Function*, binders
│   ├── 03-spring-boot-integration.md      auto-config, customisation beans, properties, annotations, security
│   ├── 04-observation-api-and-tracing.md  Observation, conventions, handlers, tracing, sampling, exemplars
│   ├── 05-backends-and-export.md          Prometheus, OTLP collector, topologies, operational concerns
│   ├── 06-naming-tags-cardinality.md      cardinality math, tag rules, naming standard, PR checklist
│   ├── 07-architecture-playbook.md        RED/USE, SLOs and burn rates, ADRs, cost model, anti-patterns, readiness
│   └── 08-testing-instrumentation.md      SimpleMeterRegistry, TestObservationRegistry, @AutoConfigureMetrics
├── infra/
│   ├── compose.yaml                 Prometheus (scrape) + grafana/otel-lgtm (collector, Tempo, Loki, Grafana)
│   ├── prometheus.yml               scrape config for /actuator/prometheus
│   └── alert-rules.yml              SLI recording rules + burn-rate / business alerts
└── src/
    ├── main/java/com/example/micrometer/
    │   ├── MicrometerApplication.java
    │   ├── config/MetricsConfig.java          MeterFilter (cardinality cap, deny), ObservationPredicate
    │   ├── order/                             every meter type + @Timed/@Counted/@Observed
    │   │   ├── OrderService.java
    │   │   ├── OrderController.java           auto-instrumented http.server.requests
    │   │   └── Order, PlaceOrderRequest, OrderNotFoundException
    │   ├── payment/                           Observation API end to end
    │   │   ├── PaymentGateway.java            Observation.createNotStarted(...).observe(...)
    │   │   ├── PaymentContext.java            custom Observation.Context
    │   │   ├── PaymentObservationConvention.java  low vs high cardinality key values
    │   │   ├── SlowPaymentLoggingHandler.java custom ObservationHandler
    │   │   └── PaymentDeclinedException.java
    │   └── inventory/                         MeterBinder, Gauge per tag, FunctionCounter
    │       ├── InventoryMetrics.java
    │       └── InventoryController.java
    ├── main/resources/application.yml         every relevant management.* property, commented
    └── test/java/com/example/micrometer/
        ├── basics/MeterBasicsTest.java        learning tests: one per Micrometer concept
        ├── order/OrderServiceTest.java        meters asserted with SimpleMeterRegistry
        ├── payment/PaymentGatewayTest.java    observations asserted with TestObservationRegistry
        └── OrderApiIntegrationTest.java       full context, Prometheus output asserted
```

## Suggested reading path

| If you have... | Read |
|---|---|
| 30 minutes | 01 → 02 (cheat sheet) → 06 → 07 §6 anti-patterns |
| Half a day | 01 → 08 in order, running the app and tests alongside |
| An architecture review tomorrow | 07 (decisions, cost, checklist) → 06 → 05 |

## Concept → code map

| Concept | Where |
|---|---|
| Counter with dynamic tags (`MeterProvider`) | `OrderService` → `orders.placed`, `orders.failed` |
| Gauge (+ weak reference pitfall) | `OrderService` → `orders.stored`, `orders.in.flight` |
| DistributionSummary with histogram + SLOs | `OrderService` → `orders.amount` |
| LongTaskTimer | `OrderService.generateReport` → `orders.report.generation` |
| `@Timed`, `@Counted`, `@Observed` | `OrderService.find`, `.cancel`, `.recent` |
| MeterBinder, FunctionCounter | `InventoryMetrics` |
| Observation + Context + Convention | `payment/*` |
| Custom ObservationHandler | `SlowPaymentLoggingHandler` |
| Cardinality control (3 layers) | `OrderService.normalise`, `PaymentObservationConvention`, `MetricsConfig` |
| Common tags, histograms, SLO buckets | `application.yml` |
| Excluding actuator from observations | `MetricsConfig.ignoreActuatorRequests` |
| Trace/log correlation | `PaymentGateway.callProvider` log line (traceId-spanId in log pattern) |

## Run it

Requires JDK 26 (matches the sibling projects). Maven or the bundled wrapper.

```bash
./mvnw test                     # 20 tests
./mvnw spring-boot:run          # http://localhost:8080
```

Generate some traffic:
```bash
curl -X POST localhost:8080/orders -H 'Content-Type: application/json' -d '{"channel":"web","paymentMethod":"card","amount":120}'
curl -X POST localhost:8080/orders -H 'Content-Type: application/json' -d '{"channel":"smart-fridge","paymentMethod":"card","amount":30}'   # → channel="other"
curl -X POST localhost:8080/orders -H 'Content-Type: application/json' -d '{"channel":"mobile","paymentMethod":"upi","amount":5000}'      # → 402, declined
curl -X POST "localhost:8080/inventory/SKU-PEN/restock?units=10"
curl -X POST localhost:8080/orders/report                                                            # LongTaskTimer (2s)
curl localhost:8080/orders
```

Look at the results:
```bash
curl localhost:8080/actuator/metrics/orders.placed
curl -s localhost:8080/actuator/prometheus | grep -E "^(orders_|payment_|inventory_)"
```

Sample output captured from this app:
```
orders_placed_orders_total{application="order-service",channel="web",region="local"} 2.0
orders_placed_orders_total{application="order-service",channel="other",region="local"} 1.0
orders_failed_total{application="order-service",channel="web",reason="payment_declined",region="local"} 1.0
payment_charge_seconds_count{error="none",outcome="approved",payment_method="card",team="orders",...} 4
payment_charge_seconds_count{error="PaymentDeclinedException",outcome="declined",payment_method="upi",...} 1
inventory_stock_level_units{application="order-service",region="local",sku="SKU-PEN"} 210.0
```

### Full stack (optional, needs Docker)

```bash
docker compose -f infra/compose.yaml up -d
OTLP_TRACES_EXPORT=true ./mvnw spring-boot:run
```
- Prometheus: http://localhost:9090 (try the queries in docs/07 §8, and the alerts page)
- Grafana: http://localhost:3000 → Explore → Tempo for traces

### Environment switches

| Variable | Default | Effect |
|---|---|---|
| `OTLP_TRACES_EXPORT` | `false` | Export spans to the collector (spans and log correlation work either way) |
| `OTLP_METRICS_EXPORT` | `false` | Also push metrics over OTLP (alongside the Prometheus scrape) |
| `TRACE_SAMPLING` | `1.0` | Head sampling probability |
| `REGION` | `local` | Common tag on every meter |

## Lessons verified while building this

1. **Boot 4:** `management.tracing.export.enabled=false` disables the tracer itself (no traceId in logs). Disable only
   `management.otlp.tracing.export.enabled` instead.
2. `spring-boot-starter-opentelemetry` also brings the **OTLP metrics registry**, which pushes to `localhost:4318`
   unless you disable it.
3. `ObservationHandler.onStop/onError` run **after the scope closes**, so MDC has no traceId there.
4. Tests disable metric export; `@AutoConfigureMetrics` brings the Prometheus registry back for assertions.
