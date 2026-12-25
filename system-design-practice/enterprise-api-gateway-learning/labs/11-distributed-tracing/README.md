# Lab 11 – Distributed Tracing

> **Implemented.** This document is the specification, and the code in this folder is one solution. To practise, try an exercise first and compare afterwards.

## Implementation status

- [x] Structure created
- [x] Architecture documented
- [x] Implementation: Java tests that need no Docker pass
- [ ] Run against the Compose stack (`tests/`)
- [ ] Completed

## 1. Lab overview

### Objective

Follow one request through the gateway and three services with OpenTelemetry and Jaeger, and use the trace to find a latency problem.

### Business scenario

Order creation at Meridian Pay sometimes takes three seconds. Each team shows green dashboards. The architects need evidence of where the time goes.

### Learning outcomes

- Explain traces, spans, context propagation and sampling
- Export spans over OTLP through a collector
- Connect trace ID, correlation ID and logs
- Diagnose sequential calls and slow dependencies from a trace

### Prerequisites

- Tools from [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md#prerequisites), including the Windows notes
- Free host ports: 16686, 8080
- Labs 01 and 10

### Technologies

Spring Boot OpenTelemetry starter, OpenTelemetry Collector, Jaeger v2, WireMock. Versions: [TECHNOLOGY_STACK.md](../../TECHNOLOGY_STACK.md).

### Background reading

- [distributed-tracing](../../docs/observability/distributed-tracing.md)
- [logging](../../docs/observability/logging.md)

## 2. Architecture

### Components

```mermaid
flowchart LR
  C["Client"] --> G["gateway-service"]
  G --> O["order-service"]
  O --> P["payment-service"]
  O --> I["inventory stub"]
  G & O & P -->|"OTLP"| CO["OpenTelemetry Collector"]
  CO --> J["Jaeger"]
```

### Request flow

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant O as Order
  participant I as Inventory stub
  participant P as Payment
  C->>G: POST /api/v1/orders
  Note over G: Start trace, add correlation.id
  G->>O: traceparent
  O->>I: Check stock, traceparent
  I-->>O: 200
  O->>P: Reserve payment, traceparent
  P-->>O: 201
  O-->>C: 201 + X-Correlation-Id
```

### Component responsibilities

| Folder | Responsibility | Port |
|---|---|---|
| `architecture/` | Trace design, attributes and sampling decisions | - |
| `gateway-service/` | Gateway with tracing and correlation attribute | 8080 |
| `order-service/` | Calls inventory and payment through instrumented clients | 8082 |
| `payment-service/` | Leaf service with adjustable delay | 8083 |
| `services/` | WireMock mappings for the inventory dependency | - |
| `tests/` | Propagation tests and Jaeger API assertions | - |

Decisions and failure behaviour: [architecture/architecture.md](architecture/architecture.md).

### API examples

```http
POST /orders HTTP/1.1
Host: order-service:8082
traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01
X-Correlation-Id: demo-12345678
```

## 3. Implementation plan

### Folder structure

```text
11-distributed-tracing/
├── README.md
├── docker-compose.yml
├── architecture/
├── gateway-service/
├── order-service/
├── payment-service/
├── services/
└── tests/

Structure of each Java service:
<service>/
├── pom.xml
├── mvnw, mvnw.cmd, .mvn/
├── Dockerfile
└── src/
    ├── main/java/com/example/gateway/<service>/
    ├── main/resources/application.yml
    └── test/java/com/example/gateway/<service>/
```

### Configuration files

| File | Purpose |
|---|---|
| `*/src/main/resources/application.yml` | Service name, OTLP endpoint, sampling |
| `../../docker/monitoring/otel-collector.yaml` | Receivers, processors, exporter |
| `collector/tail-sampling.yaml` | Tail sampling for exercise 6 |

Key properties:

```yaml
management:
  tracing:
    sampling:
      probability: 1.0
  opentelemetry:
    tracing:
      export:
        otlp:
          endpoint: http://otel-collector:4318/v1/traces
```

### Docker services

| Service | Image | Profile | Host port |
|---|---|---|---|
| `jaeger` | `jaegertracing/jaeger:2.23.0` | default | 16686 |
| `otel-collector` | `otel/opentelemetry-collector-contrib:0.167.0` | default | none |
| `inventory` | `wiremock/wiremock:3.13.3` | default | none |
| `gateway-service` | Built from source | `app` | 8080 |
| `order-service` | Built from source | `app` | none |
| `payment-service` | Built from source | `app` | none |

### REST endpoints

| Method | Path | Trace content |
|---|---|---|
| POST | `/api/v1/orders` | Gateway, order, inventory, payment |
| GET | `/api/v1/orders/{id}` | Gateway, order |

### Security requirements

- At the public edge, start a new trace instead of trusting an external `traceparent`; record the external one as a link if needed.
- No tokens, card data or personal data in span attributes; add a redaction processor in the collector.
- Do not publish Jaeger beyond localhost, since it has no authentication by default.

### Error handling requirements

- Mark spans with 5xx as errors; 4xx on a server span is not automatically an error.
- An unavailable collector must not affect requests; spans are dropped.

## 4. Practical exercises

1. **First trace.** Export all requests and find one in Jaeger.
2. **Propagation.** Build an HTTP client without the injected builder, watch the trace break, and repair it.
3. **Correlation.** Add the correlation ID as an attribute and find a trace by it.
4. **Logs.** Output trace ID and span ID in logs and move from trace to log and back.
5. **Diagnosis.** Add a sequential dependency with 300 ms, find it in the trace, and parallelise the calls.
6. **Sampling.** Compare 10% head sampling with tail sampling that keeps errors and slow requests.
7. **Collector outage.** Stop the collector under load and measure request latency.

## 5. Testing

### cURL commands

Bash:

```bash
curl -i -X POST http://localhost:8080/api/v1/orders -H "Content-Type: application/json" -H "X-Correlation-Id: demo-12345678" -d '{"customerId":"c-1","amount":"42.50","currency":"GBP"}'
curl -s http://localhost:16686/api/services
curl -sG http://localhost:16686/api/traces --data-urlencode 'service=gateway-service' --data-urlencode 'tags={"correlation.id":"demo-12345678"}'
```

PowerShell:

```powershell
$body = @{ customerId = 'c-1'; amount = '42.50'; currency = 'GBP' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/orders -ContentType 'application/json' -Headers @{ 'X-Correlation-Id' = 'demo-12345678' } -Body $body
Start-Process http://localhost:16686
```

### Postman scenarios

- Generate the correlation ID in a pre-request script.
- A second request queries Jaeger and asserts the number of services in the trace.

### Test cases and expected status codes

P = positive, N = negative, F = failure scenario.

| ID | Type | Case | Expected |
|---|---|---|---|
| P1 | Positive | Create an order | One trace with gateway, order and payment |
| P2 | Positive | Correlation ID | Searchable as attribute |
| P3 | Positive | Log lines | Contain the same trace ID |
| N1 | Negative | Invalid `traceparent` | Ignored, new trace |
| N2 | Negative | Authorisation header sent | Not in any span |
| F1 | Failure | Payment returns 500 | Error span visible |
| F2 | Failure | Payment delayed by 2 s | Delay attributed to the payment span |
| F3 | Failure | Collector stopped | Requests succeed, latency unchanged |

Export is asynchronous, so tests poll Jaeger with a time limit instead of asserting immediately.

## 6. Execution

### Start

The commands are identical in PowerShell and Bash. Run them from the repository root:

```bash
cd labs/11-distributed-tracing
docker compose --profile app up -d --build
```

### Health checks

```bash
docker compose ps
docker compose --profile app ps
```

### URLs

| Purpose | URL |
|---|---|
| Gateway | http://localhost:8080 |
| Jaeger | http://localhost:16686 |

### Run the tests

Bash:

```bash
# in each Java service folder
./mvnw verify
```

PowerShell:

```powershell
# in each Java service folder
.\mvnw.cmd verify
```

Tests against the running stack, in the lab folder. Scripts (`*.sh`) need Bash, on Windows Git Bash or WSL, and partly `jq`:

```bash
# all test cases
./tests/smoke.sh --with-failures
# exercise 5
PARALLEL_CALLS=true docker compose --profile app up -d
# exercise 2
BROKEN_PROPAGATION=true docker compose --profile app up -d
# exercise 6
docker compose -f docker-compose.yml -f compose.tail-sampling.yml --profile app up -d
```

### Stop and clean up

```bash
docker compose --profile app down
# also deletes the data volumes of this lab
docker compose --profile app down -v
```

## 7. Architecture review

| Topic | Consideration |
|---|---|
| Design trade-offs | Full detail versus storage cost |
| Production | Tail sampling, persistent storage, collector redundancy |
| Scalability | Tail sampling needs all spans of a trace in one collector |
| Security | Redaction and access control |
| Observability | Monitor dropped spans and collector queue |
| Improvements | Exemplars, messaging propagation, span metrics |

## 8. Completion checklist

- [ ] OTLP export from gateway and services
- [ ] Collector with batching and redaction
- [ ] Unbroken trace across all services
- [ ] Correlation ID as span attribute
- [ ] Trace ID in logs
- [ ] Latency problem found and fixed
- [ ] Head and tail sampling compared
- [ ] Edge policy for external `traceparent`
- [ ] Collector outage without effect on requests
- [ ] Automated tests for P1–P3, N1–N2, F1–F3

---

[Repository index](../../README.md) · [Previous lab](../10-observability/README.md) · [Next lab](../12-gateway-high-availability/README.md)
