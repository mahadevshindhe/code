package com.example.reactivecommerce.order.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.example.reactivecommerce.catalog.application.ProductService;
import com.example.reactivecommerce.order.domain.Order;
import com.example.reactivecommerce.order.domain.OrderSaga;
import com.example.reactivecommerce.platform.error.BusinessRuleException;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.platform.messaging.IdempotentHandler;
import com.example.reactivecommerce.platform.messaging.MessageCodec;
import com.example.reactivecommerce.platform.messaging.Outbox;
import com.example.reactivecommerce.platform.web.RequestParams;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderLine;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderPlaced;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.observation.ObservationRegistry;
import reactor.core.observability.micrometer.Micrometer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class OrderService {

    public static final String SAGA_CONSUMER = "order-saga";

    public record LineRequest(UUID productId, int quantity) {
    }

    public record CursorPage(List<Order> items, String nextCursor) {
    }

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final ProductService products;
    private final Outbox outbox;
    private final IdempotentHandler idempotent;
    private final TransactionalOperator transactional;
    private final Clock clock;
    private final ObservationRegistry observations;
    private final MeterRegistry meters;

    public OrderService(OrderRepository orders, ProductService products, Outbox outbox, IdempotentHandler idempotent,
                        TransactionalOperator transactional, Clock clock, ObservationRegistry observations,
                        MeterRegistry meters) {
        this.orders = orders;
        this.products = products;
        this.outbox = outbox;
        this.idempotent = idempotent;
        this.transactional = transactional;
        this.clock = clock;
        this.observations = observations;
        this.meters = meters;
    }

    /**
     * Accepts an order: prices it, then in ONE transaction stores it and its OrderPlaced event
     * (outbox). The rest happens asynchronously, so the caller gets 202 and polls or subscribes.
     * Idempotent per (customer, Idempotency-Key): a retried request returns the original order.
     * A racing duplicate hits the unique constraint and also gets the original.
     */
    public Mono<Order> place(UUID customerId, String idempotencyKey, List<LineRequest> lines, String carrier) {
        return orders.findByIdempotencyKey(customerId, idempotencyKey)
                .switchIfEmpty(Mono.defer(() -> price(lines)
                        .map(priced -> Order.place(customerId, idempotencyKey, priced, carrier, clock.instant()))
                        .onErrorMap(IllegalArgumentException.class, e -> new BusinessRuleException(e.getMessage()))
                        .flatMap(order -> orders.insert(order)
                                .then(outbox.append(new OrderPlaced(order.id(), customerId,
                                        order.lines().stream().map(l -> new OrderLine(l.productId(), l.quantity())).toList(),
                                        order.total(), carrier)))
                                .thenReturn(order)
                                .as(transactional::transactional))
                        .doOnNext(o -> log.info("Order {} placed: {} line(s), total {}", o.id(), o.lines().size(), o.total()))))
                .onErrorResume(ConflictException.class, _ -> orders.findByIdempotencyKey(customerId, idempotencyKey))
                // One observation per subscription: a timer (commerce.order.place, tagged with the outcome)
                // and a span in the request's trace. tap() sees the real signals, including cancellation.
                .name("commerce.order.place")
                .tap(Micrometer.observation(observations));
    }

    /** Current prices from the catalog (cached reads); the order keeps them, so later price changes do not alter it. */
    private Mono<List<Order.Line>> price(List<LineRequest> lines) {
        return Flux.fromIterable(lines)
                .concatMap(l -> products.get(l.productId())
                        .filter(p -> p.active())
                        .switchIfEmpty(Mono.error(() -> new BusinessRuleException("Product %s is not available".formatted(l.productId()))))
                        .map(p -> new Order.Line(p.id(), l.quantity(), p.price())))
                .collectList();
    }

    /** Owners and admins see an order; anyone else gets 404, which does not reveal that the order exists. */
    public Mono<Order> get(UUID orderId, UUID viewerCustomerId, boolean admin) {
        return orders.findById(orderId)
                .filter(o -> admin || o.customerId().equals(viewerCustomerId))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Order", orderId)));
    }

    /**
     * Keyset pagination. The cursor encodes the last row's (createdAt, id), and the next page is
     * "rows strictly before it". Unlike OFFSET, the cost does not grow with page depth, and rows
     * inserted meanwhile cause no duplicates or skips. Fetches limit + 1 rows to know whether
     * another page exists.
     */
    public Mono<CursorPage> listForCustomer(UUID customerId, String cursor, int limit) {
        Instant before = null;
        UUID beforeId = null;
        if (cursor != null) {
            try {
                String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|", 2);
                before = Instant.parse(parts[0]);
                beforeId = UUID.fromString(parts[1]);
            } catch (RuntimeException e) {
                return Mono.error(RequestParams.invalid("cursor", "is not a valid cursor"));
            }
        }
        return orders.findForCustomer(customerId, before, beforeId, limit + 1)
                .collectList()
                .map(rows -> {
                    if (rows.size() <= limit) {
                        return new CursorPage(rows, null);
                    }
                    Order last = rows.get(limit - 1);
                    String next = Base64.getUrlEncoder().withoutPadding()
                            .encodeToString((last.createdAt() + "|" + last.id()).getBytes(StandardCharsets.UTF_8));
                    return new CursorPage(rows.subList(0, limit), next);
                });
    }

    /**
     * Saga step: load the order, decide, then save the new state plus the outgoing commands, all
     * in one transaction together with the processed-event marker. A crash anywhere replays the
     * whole step, and the step is idempotent.
     */
    public Mono<Void> onSagaMessage(MessageCodec.Decoded decoded) {
        AtomicReference<Order[]> finished = new AtomicReference<>(); // {before, after} when the saga ends
        return idempotent.once(SAGA_CONSUMER, decoded.envelope(), orders.findById(decoded.message().orderId())
                        .flatMap(order -> OrderSaga.decide(order, decoded.message(), clock.instant())
                                .map(decision -> orders.update(decision.order())
                                        .doOnNext(o -> {
                                            log.info("Order {} saga {} -> {} ({})", o.id(), order.sagaStep(), o.sagaStep(), o.status());
                                            if (o.status() != Order.Status.PENDING) {
                                                finished.set(new Order[] {order, o});
                                            }
                                        })
                                        .then(Flux.fromIterable(decision.outgoing()).concatMap(outbox::append).then()))
                                .orElseGet(Mono::empty)))
                // Counted only AFTER the transaction committed: a rolled-back and redelivered step is not counted twice
                .doOnSuccess(_ -> {
                    Order[] change = finished.get();
                    if (change != null) {
                        recordCompletion(change[0], change[1]);
                    }
                });
    }

    /**
     * Business metrics. Tags are bounded enums, never ids or free-text reasons, because every distinct
     * tag value creates a new time series. {@code failed_at} is the step the saga was waiting on.
     */
    private void recordCompletion(Order before, Order after) {
        String outcome = after.status().name().toLowerCase();
        String failedAt = after.status() == Order.Status.CANCELLED ? before.sagaStep().name().toLowerCase() : "none";
        meters.counter("commerce.orders.completed", "outcome", outcome, "failed_at", failedAt).increment();
        Timer.builder("commerce.order.saga.duration")
                .description("Order placed to confirmed or cancelled")
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .register(meters)
                .record(Duration.between(after.createdAt(), after.updatedAt()));
    }
}
