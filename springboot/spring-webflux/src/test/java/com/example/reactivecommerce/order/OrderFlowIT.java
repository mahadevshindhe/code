package com.example.reactivecommerce.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.reactivecommerce.TestAuth;
import com.example.reactivecommerce.TestcontainersConfiguration;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.shared.events.Topics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * The order saga end to end over real Kafka: outbox, relay, listeners, idempotent consumers,
 * compensation, the DLT and choreographed notifications. Assertions poll for an eventually
 * consistent outcome, because the flow is asynchronous by design.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class OrderFlowIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(45);

    @Autowired
    WebTestClient client;

    @Autowired
    JwtTokenIssuer tokens;

    @Autowired
    DatabaseClient db;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    ConsumerFactory<String, String> consumers;

    @Autowired
    MeterRegistry meters;

    WebTestClient admin;
    UUID customerId;
    String customerToken;

    @BeforeEach
    void newCustomer() {
        // A cold, loaded CI JVM can take several seconds on its first requests; this IT waits on async flows anyway
        client = client.mutate().responseTimeout(Duration.ofSeconds(30)).build();
        admin = client.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, TestAuth.admin(tokens)).build();
        customerId = UUID.fromString(admin.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("email", "buyer-" + UUID.randomUUID() + "@example.com", "fullName", "Buyer"))
                .exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString());
        customerToken = TestAuth.customer(tokens, customerId);
    }

    @Test
    void happyPathConfirmsTheOrderAndNotifiesTheCustomer() {
        UUID product = product("10.00", 10);
        Map<?, ?> accepted = place(key(), product, 2, null).expectStatus().isAccepted()
                .expectHeader().exists(HttpHeaders.LOCATION)
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(accepted.get("status")).isEqualTo("PENDING");
        String orderId = accepted.get("id").toString();

        Map<?, ?> order = await(() -> order(orderId), o -> !"PENDING".equals(o.get("status")));
        assertThat(order.get("status")).isEqualTo("CONFIRMED");
        assertThat(order.get("sagaStep")).isEqualTo("COMPLETED");
        assertThat(order.get("trackingNumber").toString()).startsWith("FASTSHIP-");
        assertThat(stock(product).get("reserved")).isEqualTo(2);
        assertThat(paymentStatus(orderId)).isEqualTo("AUTHORIZED");

        List<?> notifications = await(this::notifications, n -> n.size() >= 2);
        assertThat(notifications.stream().<Object>map(n -> ((Map<?, ?>) n).get("type")).toList()).containsExactly("OrderConfirmed", "OrderPlaced");
    }

    @Test
    void retriedRequestWithTheSameIdempotencyKeyReturnsTheSameOrder() {
        UUID product = product("5.00", 10);
        String key = key();
        Object first = place(key, product, 1, null).expectStatus().isAccepted().expectBody(Map.class).returnResult().getResponseBody().get("id");
        Object again = place(key, product, 1, null).expectStatus().isAccepted().expectBody(Map.class).returnResult().getResponseBody().get("id");
        Object other = place(key(), product, 1, null).expectStatus().isAccepted().expectBody(Map.class).returnResult().getResponseBody().get("id");
        assertThat(again).isEqualTo(first);
        assertThat(other).isNotEqualTo(first);
    }

    @Test
    void declinedPaymentCancelsTheOrderAndReleasesStock() {
        UUID product = product("3000.00", 5); // 2 x 3000 = 6000 > the simulator's card limit
        String orderId = placedOrderId(product, 2, null);

        Map<?, ?> order = await(() -> order(orderId), o -> !"PENDING".equals(o.get("status")));
        assertThat(order.get("status")).isEqualTo("CANCELLED");
        assertThat(order.get("failureReason")).isEqualTo("Amount exceeds card limit");
        await(() -> stock(product), s -> Integer.valueOf(0).equals(s.get("reserved"))); // compensation ran
    }

    @Test
    void failedShipmentVoidsThePaymentAndReleasesStock() {
        UUID product = product("20.00", 5);
        String orderId = placedOrderId(product, 1, "brokenpost");

        Map<?, ?> order = await(() -> order(orderId), o -> !"PENDING".equals(o.get("status")));
        assertThat(order.get("status")).isEqualTo("CANCELLED");
        await(() -> paymentStatus(orderId), "VOIDED"::equals);
        await(() -> stock(product), s -> Integer.valueOf(0).equals(s.get("reserved")));
    }

    @Test
    void sagaOutcomesAreCountedOnceWithBoundedTags() {
        Counter cancelledAtPayment = meters.counter("commerce.orders.completed", "outcome", "cancelled", "failed_at", "awaiting_payment");
        double before = cancelledAtPayment.count();
        long placedBefore = placeTimerCount();

        String orderId = placedOrderId(product("3000.00", 5), 2, null); // declined by the card limit
        await(() -> order(orderId), o -> "CANCELLED".equals(o.get("status")));

        await(cancelledAtPayment::count, c -> c >= before + 1);
        assertThat(cancelledAtPayment.count()).isEqualTo(before + 1);
        assertThat(placeTimerCount()).isEqualTo(placedBefore + 1); // tap(Micrometer.observation(...)) on place()
    }

    private long placeTimerCount() {
        return meters.find("commerce.order.place").timers().stream().mapToLong(Timer::count).sum();
    }

    @Test
    void oneOrderIsOneTraceAcrossKafkaHops() {
        String orderId = placedOrderId(product("2.00", 5), 1, null);
        await(() -> order(orderId), o -> !"PENDING".equals(o.get("status")));

        // Written by the HTTP request (OrderPlaced) and by the saga listener after a Kafka hop (ReserveInventory)
        Map<String, String> traceparents = db.sql("SELECT event_type, traceparent FROM outbox_events WHERE message_key = :key")
                .bind("key", orderId)
                .map((row, meta) -> Map.entry(row.get("event_type", String.class), String.valueOf(row.get("traceparent", String.class))))
                .all().collectMap(Map.Entry::getKey, Map.Entry::getValue).block(Duration.ofSeconds(5));

        assertThat(traceparents.get("OrderPlaced")).matches("00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}"); // flags: bit 0 sampled, bit 1 random trace id (Trace Context Level 2)
        String traceId = traceparents.get("OrderPlaced").substring(3, 35);
        assertThat(traceparents.get("ReserveInventory")).contains(traceId);
        assertThat(traceparents.values()).allSatisfy(tp -> assertThat(tp).contains(traceId)); // every hop, same trace
    }

    @Test
    void concurrentDuplicatesOfOneRequestCreateExactlyOneOrder() {
        UUID product = product("4.00", 50);
        String key = key();
        // A client retrying aggressively: 10 copies of one request in flight at once
        List<Object> ids = Flux.range(0, 10)
                .flatMap(_ -> Mono.fromCallable(() -> place(key, product, 1, null).expectStatus().isAccepted()
                                .expectBody(Map.class).returnResult().getResponseBody().get("id"))
                        .subscribeOn(Schedulers.boundedElastic()), 10)
                .collectList()
                .block(Duration.ofSeconds(60));

        assertThat(ids).hasSize(10);
        assertThat(Set.copyOf(ids)).hasSize(1); // losers of the unique-constraint race get the winner's order
        Long placedEvents = db.sql("SELECT count(*) AS n FROM outbox_events WHERE message_key = :key AND event_type = 'OrderPlaced'")
                .bind("key", ids.getFirst().toString())
                .map((row, meta) -> row.get("n", Long.class)).one().block(Duration.ofSeconds(5));
        assertThat(placedEvents).isEqualTo(1); // and only one saga started
    }

    @Test
    void liveNotificationsStreamOnlyTheCustomersOwnEvents() {
        UUID product = product("6.00", 10);
        Flux<ServerSentEvent<Map<String, Object>>> mine = asCustomer(client.get().uri("/api/v1/notifications/live")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .exchange().expectStatus().isOk()
                .returnResult(new ParameterizedTypeReference<ServerSentEvent<Map<String, Object>>>() { })
                .getResponseBody();

        // Another customer's order happens while my stream is open: none of its events may reach me
        String mineToken = customerToken;
        newCustomer();
        String othersOrder = placedOrderId(product, 1, null);
        customerToken = mineToken;
        String myOrder = Mono.delay(Duration.ofMillis(500)) // let the change stream open before my order's first event
                .then(Mono.fromCallable(() -> placedOrderId(product, 1, null)).subscribeOn(Schedulers.boundedElastic()))
                .block(Duration.ofSeconds(30));

        List<Map<String, Object>> received = mine
                .mapNotNull(ServerSentEvent::data) // heartbeats carry no data
                .takeUntil(n -> "OrderConfirmed".equals(n.get("type")))
                .collectList()
                .block(TIMEOUT);

        assertThat(received).extracting(n -> n.get("orderId")).containsOnly(myOrder).doesNotContain(othersOrder);
        assertThat(received).extracting(n -> n.get("type")).endsWith("OrderConfirmed");
    }

    @Test
    void insufficientStockCancelsTheOrder() {
        UUID product = product("1.00", 1);
        String orderId = placedOrderId(product, 2, null);
        Map<?, ?> order = await(() -> order(orderId), o -> !"PENDING".equals(o.get("status")));
        assertThat(order.get("status")).isEqualTo("CANCELLED");
        assertThat(order.get("failureReason").toString()).startsWith("Insufficient stock");
    }

    @Test
    void redeliveredCommandHasNoSecondEffect() throws Exception {
        UUID product = product("2.00", 10);
        String orderId = placedOrderId(product, 3, null);
        await(() -> order(orderId), o -> "CONFIRMED".equals(o.get("status")));

        // Replay the exact ReserveInventory message (same eventId), as Kafka would after a rebalance
        String envelope = db.sql("SELECT envelope FROM outbox_events WHERE message_key = :k AND event_type = 'ReserveInventory'")
                .bind("k", orderId).map(r -> r.get(0, String.class)).one().block();
        kafka.send(Topics.INVENTORY_COMMANDS, orderId, envelope).get();
        Thread.sleep(3000); // give the consumer time to (not) act

        assertThat(stock(product).get("reserved")).isEqualTo(3);
    }

    @Test
    void poisonMessageEndsUpOnTheDeadLetterTopic() throws Exception {
        String poison = "not-json-" + UUID.randomUUID();
        try (Consumer<String, String> dlt = consumers.createConsumer("dlt-test-" + UUID.randomUUID(), null)) {
            dlt.subscribe(List.of(Topics.deadLetter(Topics.INVENTORY_COMMANDS)));
            kafka.send(Topics.INVENTORY_COMMANDS, "poison", poison).get();

            long deadline = System.nanoTime() + TIMEOUT.toNanos();
            while (System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> r : dlt.poll(Duration.ofMillis(500))) {
                    if (poison.equals(r.value())) {
                        // The listener wraps the failure; the root cause has its own header
                        String cause = new String(r.headers().lastHeader("kafka_dlt-exception-cause-fqcn").value());
                        assertThat(cause).endsWith("UnreadableMessageException");
                        assertThat(new String(r.headers().lastHeader("kafka_dlt-original-topic").value()))
                                .isEqualTo(Topics.INVENTORY_COMMANDS);
                        return;
                    }
                }
            }
            fail("poison message did not reach the DLT");
        }
    }

    @Test
    void myOrdersArePagedWithACursorAndInvisibleToOthers() {
        UUID product = product("1.00", 10);
        String o1 = placedOrderId(product, 1, null);
        String o2 = placedOrderId(product, 1, null);
        String o3 = placedOrderId(product, 1, null);

        Map<?, ?> page1 = asCustomer(client.get().uri("/api/v1/orders?limit=2")).exchange().expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(ids(page1)).containsExactly(o3, o2); // newest first
        Map<?, ?> page2 = asCustomer(client.get().uri("/api/v1/orders?limit=2&cursor={c}", page1.get("nextCursor"))).exchange()
                .expectStatus().isOk().expectBody(Map.class).returnResult().getResponseBody();
        assertThat(ids(page2)).containsExactly(o1);
        assertThat(page2.get("nextCursor")).isNull();

        client.get().uri("/api/v1/orders/{id}", o1)
                .header(HttpHeaders.AUTHORIZATION, TestAuth.customer(tokens, UUID.randomUUID())).exchange()
                .expectStatus().isNotFound(); // someone else's order does not "exist"
        asCustomer(client.get().uri("/api/v1/orders?cursor=garbage")).exchange().expectStatus().isBadRequest();
    }

    // ---- helpers ----

    private WebTestClient.ResponseSpec place(String key, UUID product, int quantity, String carrier) {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("lines", List.of(Map.of("productId", product, "quantity", quantity))));
        if (carrier != null) {
            body.put("carrier", carrier);
        }
        return client.post().uri("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, customerToken)
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange();
    }

    private String placedOrderId(UUID product, int quantity, String carrier) {
        return place(key(), product, quantity, carrier).expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    private <S extends WebTestClient.RequestHeadersSpec<?>> S asCustomer(S spec) {
        spec.header(HttpHeaders.AUTHORIZATION, customerToken);
        return spec;
    }

    private Map<?, ?> order(String id) {
        return asCustomer(client.get().uri("/api/v1/orders/{id}", id)).exchange().expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
    }

    private List<?> notifications() {
        return asCustomer(client.get().uri("/api/v1/notifications")).exchange().expectStatus().isOk()
                .expectBody(List.class).returnResult().getResponseBody();
    }

    private Map<?, ?> stock(UUID product) {
        return admin.get().uri("/api/v1/inventory/{id}", product).exchange().expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
    }

    private String paymentStatus(String orderId) {
        return db.sql("SELECT status FROM payments WHERE order_id = :id").bind("id", UUID.fromString(orderId))
                .map(r -> r.get(0, String.class)).one().block();
    }

    private UUID product(String price, int stock) {
        String sku = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        UUID id = UUID.fromString(admin.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("sku", sku, "name", "Product " + sku, "category", "orders-it",
                        "price", Map.of("amount", price, "currency", "EUR")))
                .exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString());
        admin.post().uri("/api/v1/inventory/{id}/restock", id).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("quantity", stock)).exchange().expectStatus().isOk();
        return id;
    }

    private static List<Object> ids(Map<?, ?> page) {
        return ((List<?>) page.get("items")).stream().<Object>map(i -> ((Map<?, ?>) i).get("id")).toList();
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    /** Polls until the condition holds. Test code only: the test thread may sleep. */
    private static <T> T await(Supplier<T> probe, Predicate<T> done) {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        T last = null;
        while (System.nanoTime() < deadline) {
            last = probe.get();
            if (last != null && done.test(last)) {
                return last;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return fail("condition not met within %s; last value: %s", TIMEOUT, last);
    }
}
