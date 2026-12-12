# 08. Testing Instrumentation

> If an alert depends on a metric, a test should depend on it too. Renaming a meter is a breaking change for
> dashboards and alerts, even though the compiler won't notice.

## Test pyramid for observability

| Level | Tool | What it proves | File |
|---|---|---|---|
| Learning tests | `SimpleMeterRegistry` | How Micrometer behaves (identity, filters, buckets) | `basics/MeterBasicsTest` |
| Unit: meters | `SimpleMeterRegistry` | Business code records the right meter, tags and values | `order/OrderServiceTest` |
| Unit: observations | `TestObservationRegistry` | Name, contextual name, low/high key values, error, lifecycle | `payment/PaymentGatewayTest` |
| Integration | `@SpringBootTest` + `@AutoConfigureMetrics` + MockMvc | Wiring: aspects, binders, filters, common tags, Prometheus format | `OrderApiIntegrationTest` |

## 1. Meters with `SimpleMeterRegistry`

```java
MeterRegistry registry = new SimpleMeterRegistry();
OrderService service = new OrderService(registry, new PaymentGateway(ObservationRegistry.NOOP));

service.place(new PlaceOrderRequest("web", "card", new BigDecimal("120")));

assertThat(registry.get("orders.placed").tag("channel", "web").counter().count()).isEqualTo(1);
assertThat(registry.find("orders.placed").tag("channel", "Smart-Fridge-v7").counter()).isNull();
```
- `registry.get(...)` **throws** if the meter is missing (a good failure message); `find(...)` returns null.
- `ObservationRegistry.NOOP` switches off observation side effects when you're only testing meters.

## 2. Observations with `TestObservationRegistry`

```java
TestObservationRegistry registry = TestObservationRegistry.create();
new PaymentGateway(registry).charge("card", new BigDecimal("42.00"));

TestObservationRegistryAssert.assertThat(registry)
        .hasObservationWithNameEqualTo("payment.charge")
        .that()
        .hasContextualNameEqualTo("charge card")
        .hasLowCardinalityKeyValue("outcome", "approved")
        .hasHighCardinalityKeyValue("payment.amount", "42.00")
        .hasBeenStarted().hasBeenStopped()
        .doesNotHaveError();
```
This tests the **instrumentation contract** without a metrics or tracing backend. For span-level assertions
(parent/child, propagation) use `micrometer-tracing-test` (`SimpleTracer`) or `micrometer-tracing-integration-test`.

## 3. Full-context test

```java
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics   // Boot replaces export registries with SimpleMeterRegistry in tests unless you add this
class OrderApiIntegrationTest {
    @Test
    void endToEndMetricsAreExposedInPrometheusFormat() throws Exception {
        mvc.perform(post("/orders")...).andExpect(status().isCreated());
        mvc.perform(get("/actuator/prometheus"))
           .andExpect(content().string(containsString(
               "orders_placed_orders_total{application=\"order-service\",channel=\"web\",region=\"local\"} 1.0")));
    }
}
```
Asserting on the **Prometheus text** is deliberate: it pins exactly what dashboards query (final name, unit suffix,
common tags).

Boot 4 moved `@AutoConfigureMetrics` to `spring-boot-starter-micrometer-metrics-test`
(package `org.springframework.boot.micrometer.metrics.test.autoconfigure`).

## 4. Pitfalls

- Meters are **cached per registry**. Use a fresh `SimpleMeterRegistry` per test, or `registry.clear()`.
- With a shared Spring context across tests, counters accumulate. Assert deltas, or use `@DirtiesContext` sparingly.
- Timers in tests: assert `count()`, not exact durations.
- `@Timed`/`@Counted` aren't applied in plain unit tests (no proxy). Cover them in the Spring context test.

## Run

```bash
./mvnw test            # 20 tests: learning, unit, observation, integration
```
