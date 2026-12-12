# 06. Naming, Tags and Cardinality: the Governance Chapter

> Cardinality is the #1 cause of observability incidents and runaway bills. It's an architecture concern, not a
> developer detail.

## 1. Cardinality math

```
series(metric) = Π (distinct values of each tag)  ×  (buckets, if histogram)  ×  instances
```

Example: `http.server.requests` with a histogram:

| Tag | Values |
|---|---|
| uri | 40 endpoints |
| method | 4 |
| status | 8 |
| exception | 5 |
| buckets | ~70 (bounded by min/max expected values) |
| pods | 20 |

40 × 4 × 8 × 5 × 70 × 20 = **8.96 million potential series**. In practice the combinations are sparse, but one bad
tag (say `userId` with 1M values) multiplies **everything** by 1M.

## 2. Tag rules

| ✅ Good tag values (bounded, < ~100) | ❌ Never a tag |
|---|---|
| `method`, `status`, `outcome`, `uri` **template** | user id, email, order id, session id, request id |
| `channel` (allow-listed), `payment.method` | raw URL path, query string, free text from clients |
| `region`, `az`, `application`, `version` | exception **message** (use the exception class name) |
| `tenant.tier` (gold/silver/bronze) | tenant id, when tenants number in the thousands |
| `sku` for a fixed catalogue of 20 | sku for an open catalogue of 2M products |

Where the unbounded data goes instead:
- **Trace span attributes** (high-cardinality key values on an Observation)
- **Structured logs** correlated by trace id
- **Exemplars** for "show me one example request"

## 3. Defence in depth (all implemented here)

**Layer 1: normalise at the source.** User input never becomes a tag directly (`OrderService.normalise`):
```java
static final Set<String> KNOWN_CHANNELS = Set.of("web", "mobile", "partner");
String channel = KNOWN_CHANNELS.contains(lower) ? lower : "other";
```
Test: `OrderServiceTest.unknownChannelIsCollapsedToOtherToBoundCardinality`.

**Layer 2: low vs high cardinality in Observations.** The amount goes to spans only (`PaymentObservationConvention`).

**Layer 3: a circuit breaker in `MeterFilter`** (`MetricsConfig`):
```java
MeterFilter.maximumAllowableTags("orders", "channel", 10, MeterFilter.deny());
```
After 10 distinct `channel` values, new `orders.*` series are dropped (and Micrometer logs a warning).
Test: `MeterBasicsTest.cardinalityLimitDropsNewTagValuesOnceTheCapIsReached`.

Boot also caps `http.server.requests` and `http.client.requests` URI tags with
`management.metrics.web.server.max-uri-tags` / `management.metrics.web.client.max-uri-tags` (default 100).

**Layer 4: platform guard rails.** Prometheus `sample_limit` per scrape job, collector `filter` processors, and vendor
per-metric quotas. Alert on `scrape_samples_scraped` growth.

## 4. Naming conventions (write a standard and publish it)

```
<domain>.<entity>.<action|property>       orders.placed, payment.charge, inventory.stock.level
```

- Lowercase, dot-separated; Micrometer converts to `snake_case` with unit suffixes per backend.
- **No units or types in the name** (`orders.placed`, not `orders_placed_total_count`). Set `baseUnit` instead.
- **No tag values in the name** (`orders.web.placed` ❌ → `orders.placed{channel=web}` ✅). Aggregation needs the
  dimension.
- Use the same tag key for the same concept everywhere (`outcome`, never `result` in one place and `status` in
  another).
- Prefer OpenTelemetry semantic-convention keys where one exists (`http.request.method`, `server.address`) when the
  org standardises on OTel.
- Always set `description`. It shows up as `# HELP` in Prometheus and in metric catalogues.

## 5. Common tags: identity of the emitter

Set these at the platform level, not per meter:
```yaml
management.metrics.tags:
  application: ${spring.application.name}
  region: ${REGION}
  # environment / version: usually added by the scraper (k8s labels) or the collector (resource attributes)
```
Avoid duplicating what the scraper adds (`pod`, `namespace`, `instance`). Double-labelling wastes series and
confuses queries.

## 6. Review checklist for a new metric (use it in PR reviews)

- [ ] What question does it answer, and which dashboard or alert uses it?
- [ ] Right meter type (rate → counter, level → gauge, latency → timer)?
- [ ] Every tag bounded? Max values per tag written down?
- [ ] Histogram really needed? If yes, min/max expected values set?
- [ ] Name follows the convention; `description` and `baseUnit` set?
- [ ] No PII or secrets in name, tags or values?
- [ ] Unit test asserts the meter exists with the expected tags?

Next: [07. Architecture playbook](07-architecture-playbook.md)
