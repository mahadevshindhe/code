package com.example.micrometer.order;

import com.example.micrometer.payment.PaymentDeclinedException;
import com.example.micrometer.payment.PaymentGateway;
import io.micrometer.core.annotation.Counted;
import io.micrometer.core.annotation.Timed;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.LongTaskTimer;
import io.micrometer.core.instrument.Meter.MeterProvider;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.annotation.Observed;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One class, every Micrometer meter type, each used where it fits the question being asked:
 * <ul>
 *   <li>Counter              - how many orders were placed / failed? (rate over time)</li>
 *   <li>DistributionSummary  - how big are orders? (distribution of a non-time value)</li>
 *   <li>Gauge                - how many orders are stored / in flight right now?</li>
 *   <li>LongTaskTimer        - how many reports are running and for how long so far?</li>
 *   <li>@Timed / @Counted    - declarative timer and counter via AOP</li>
 *   <li>@Observed            - declarative Observation: timer + span from one annotation</li>
 * </ul>
 */
@Service
public class OrderService {

    /** Allow-list: user input never becomes a tag value directly (unbounded cardinality). */
    static final Set<String> KNOWN_CHANNELS = Set.of("web", "mobile", "partner");
    static final Set<String> KNOWN_PAYMENT_METHODS = Set.of("card", "upi", "wallet");

    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final AtomicInteger inFlight;
    private final PaymentGateway paymentGateway;

    private final MeterProvider<Counter> ordersPlaced;
    private final MeterProvider<Counter> ordersFailed;
    private final DistributionSummary orderAmount;
    private final LongTaskTimer reportTimer;

    public OrderService(MeterRegistry registry, PaymentGateway paymentGateway) {
        this.paymentGateway = paymentGateway;

        // MeterProvider: build once, add the dynamic tags per call; registry caches by name + tags
        this.ordersPlaced = Counter.builder("orders.placed")
                .description("Orders accepted")
                .baseUnit("orders")
                .withRegistry(registry);
        this.ordersFailed = Counter.builder("orders.failed")
                .description("Orders rejected, by reason")
                .withRegistry(registry);

        this.orderAmount = DistributionSummary.builder("orders.amount")
                .description("Order value")
                .baseUnit("usd")
                .publishPercentileHistogram()           // server-side aggregatable buckets
                .serviceLevelObjectives(10, 50, 100, 500, 1000)
                .minimumExpectedValue(1.0)
                .maximumExpectedValue(5_000.0)
                .register(registry);

        this.reportTimer = LongTaskTimer.builder("orders.report.generation")
                .description("Running report jobs")
                .register(registry);

        // Gauges hold a WEAK reference to the observed object: keep a strong one in a field
        Gauge.builder("orders.stored", orders, Map::size)
                .description("Orders held in memory")
                .register(registry);
        this.inFlight = registry.gauge("orders.in.flight", new AtomicInteger());
    }

    public Order place(PlaceOrderRequest request) {
        String channel = normalise(request.channel(), KNOWN_CHANNELS);
        String paymentMethod = normalise(request.paymentMethod(), KNOWN_PAYMENT_METHODS);
        inFlight.incrementAndGet();
        try {
            paymentGateway.charge(paymentMethod, request.amount());
            Order order = new Order(UUID.randomUUID().toString(), channel, paymentMethod, request.amount(), Order.Status.PLACED);
            orders.put(order.id(), order);
            ordersPlaced.withTags("channel", channel).increment();
            orderAmount.record(request.amount().doubleValue());
            return order;
        } catch (PaymentDeclinedException e) {
            ordersFailed.withTags("channel", channel, "reason", "payment_declined").increment();
            throw e;
        } finally {
            inFlight.decrementAndGet();
        }
    }

    /** Timer via TimedAspect; extraTags must stay low-cardinality. */
    @Timed(value = "orders.lookup", description = "Order lookup latency", histogram = true, extraTags = {"store", "memory"})
    public Optional<Order> find(String id) {
        return Optional.ofNullable(orders.get(id));
    }

    /** Counter via CountedAspect; recordFailuresOnly=false counts successes and failures (tag "result"). */
    @Counted(value = "orders.cancel.attempts", description = "Cancel attempts")
    public Order cancel(String id) {
        Order cancelled = orders.computeIfPresent(id, (key, order) -> order.cancelled());
        if (cancelled == null) {
            throw new OrderNotFoundException(id);
        }
        return cancelled;
    }

    /** @Observed creates an Observation: Timer "orders.recent" + span "list-recent-orders". */
    @Observed(name = "orders.recent", contextualName = "list-recent-orders", lowCardinalityKeyValues = {"source", "memory"})
    public List<Order> recent(int limit) {
        return orders.values().stream().limit(limit).toList();
    }

    /** LongTaskTimer: visible WHILE running (active tasks, current duration), unlike a Timer. */
    public String generateReport() {
        return reportTimer.record(() -> {
            sleep(2_000);
            BigDecimal total = orders.values().stream().map(Order::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            return "orders=" + orders.size() + " total=" + total;
        });
    }

    private static String normalise(String value, Set<String> allowed) {
        String lower = value.trim().toLowerCase();
        return allowed.contains(lower) ? lower : "other";
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
