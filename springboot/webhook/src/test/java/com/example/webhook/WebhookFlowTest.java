package com.example.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.example.webhook.dispatcher.DeliveryAttempt;
import com.example.webhook.dispatcher.DeliveryAttemptRepository;
import com.example.webhook.dispatcher.OutboundEvent;
import com.example.webhook.dispatcher.OutboundEventRepository;
import com.example.webhook.receiver.InboundEvent;
import com.example.webhook.receiver.InboundEventRepository;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/** Receiver -> inbox -> outbox -> signed delivery to a subscriber that fails twice, then accepts. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "webhook.inbound.secret=" + TestProps.INBOUND_SECRET,
        "webhook.inbound.poll-interval-ms=100",
        "webhook.outbound.secret=test-outbound-secret-0123456789abcdef",
        "webhook.outbound.poll-interval-ms=100",
        "webhook.outbound.base-delay=200ms",
        "webhook.outbound.max-delay=1s",
        "webhook.outbound.max-attempts=3"})
class WebhookFlowTest {

    // Not @Container: JUnit would stop it while the cached Spring context's pollers still use it.
    // Started once per JVM; Testcontainers' Ryuk removes it at exit.
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17.5-alpine");

    static {
        postgres.start();
    }

    /** Subscriber: status codes are scripted per event type; every request is recorded. */
    static final HttpServer subscriber = startSubscriber();
    static final Map<String, AtomicInteger> callsByType = new ConcurrentHashMap<>();
    static final List<Map<String, String>> received = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void subscriberUrl(DynamicPropertyRegistry registry) {
        registry.add("webhook.outbound.target-url",
                () -> "http://localhost:" + subscriber.getAddress().getPort() + "/hooks");
    }

    @AfterAll
    static void stopSubscriber() {
        subscriber.stop(0);
    }

    @LocalServerPort
    int port;
    @Autowired
    InboundEventRepository inbound;
    @Autowired
    OutboundEventRepository outbound;
    @Autowired
    DeliveryAttemptRepository attempts;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void acceptsOnceThenDedupesAndDeliversWithRetries() throws Exception {
        String id = UUID.randomUUID().toString();
        String body = "{\"type\":\"order.flaky\",\"orderId\":42}";

        assertThat(post(id, body, Instant.now(), TestProps.INBOUND_SECRET).statusCode()).isEqualTo(202);
        assertThat(post(id, body, Instant.now(), TestProps.INBOUND_SECRET).statusCode()).isEqualTo(200);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(inbound.findById(id)).get().extracting(InboundEvent::getStatus)
                    .isEqualTo(InboundEvent.Status.PROCESSED);
            assertThat(outbound.findAll()).filteredOn(e -> e.getPayload().contains("order.flaky"))
                    .singleElement()
                    .satisfies(e -> {
                        assertThat(e.getStatus()).isEqualTo(OutboundEvent.Status.DELIVERED);
                        assertThat(e.getAttempts()).isEqualTo(3);
                        assertThat(attempts.findByEventIdOrderByAttemptNo(e.getId()))
                                .extracting(DeliveryAttempt::getStatusCode).containsExactly(503, 503, 200);
                    });
        });
        // Exactly one outbound event despite the duplicate inbound request.
        assertThat(callsByType.get("order.flaky")).hasValue(3);

        Map<String, String> delivery = received.getLast();
        byte[] deliveredBody = delivery.get("body").getBytes(StandardCharsets.UTF_8);
        assertThat(delivery.get("signature")).isEqualTo(HmacSigner.sign("test-outbound-secret-0123456789abcdef",
                delivery.get("eventId"), Long.parseLong(delivery.get("timestamp")), deliveredBody));
    }

    @Test
    void permanentRejectionIsNotRetriedAndExhaustionDeadLetters() throws Exception {
        assertThat(post(UUID.randomUUID().toString(), "{\"type\":\"order.reject\"}", Instant.now(),
                TestProps.INBOUND_SECRET).statusCode()).isEqualTo(202);
        assertThat(post(UUID.randomUUID().toString(), "{\"type\":\"order.fail\"}", Instant.now(),
                TestProps.INBOUND_SECRET).statusCode()).isEqualTo(202);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(outbound.findAll()).filteredOn(e -> e.getPayload().contains("order.reject"))
                    .singleElement().satisfies(e -> {
                        assertThat(e.getStatus()).isEqualTo(OutboundEvent.Status.FAILED);
                        assertThat(e.getAttempts()).isEqualTo(1);
                    });
            assertThat(outbound.findAll()).filteredOn(e -> e.getPayload().contains("order.fail"))
                    .singleElement().satisfies(e -> {
                        assertThat(e.getStatus()).isEqualTo(OutboundEvent.Status.DEAD_LETTER);
                        assertThat(e.getAttempts()).isEqualTo(3);
                        assertThat(e.getLastStatusCode()).isEqualTo(500);
                    });
        });
    }

    @Test
    void rejectsBadSignatureStaleTimestampAndBadJson() throws Exception {
        String body = "{\"type\":\"order.created\"}";
        assertThat(post("evt-bad", body, Instant.now(), "wrong-secret-wrong-secret-wrong-secret").statusCode())
                .isEqualTo(401);
        assertThat(post("evt-stale", body, Instant.now().minus(Duration.ofMinutes(10)), TestProps.INBOUND_SECRET)
                .statusCode()).isEqualTo(401);
        assertThat(post("evt-json", "{not json", Instant.now(), TestProps.INBOUND_SECRET).statusCode())
                .isEqualTo(400);
        assertThat(inbound.findAllById(List.of("evt-bad", "evt-stale", "evt-json"))).isEmpty();
    }

    private HttpResponse<String> post(String id, String body, Instant at, String secret) throws Exception {
        long ts = at.getEpochSecond();
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/webhooks/events"))
                .header("Content-Type", "application/json")
                .header("X-Event-Id", id)
                .header("X-Timestamp", Long.toString(ts))
                .header("X-Signature-256", HmacSigner.sign(secret, id, ts, bytes))
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpServer startSubscriber() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/hooks", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String type = body.replaceAll("(?s).*\"type\":\"([^\"]+)\".*", "$1");
                int call = callsByType.computeIfAbsent(type, t -> new AtomicInteger()).incrementAndGet();
                received.add(Map.of("body", body,
                        "eventId", exchange.getRequestHeaders().getFirst("X-Event-Id"),
                        "timestamp", exchange.getRequestHeaders().getFirst("X-Timestamp"),
                        "signature", exchange.getRequestHeaders().getFirst("X-Signature-256")));
                int status = switch (type) {
                    case "order.flaky" -> call < 3 ? 503 : 200;
                    case "order.reject" -> 400;
                    case "order.fail" -> 500;
                    default -> 200;
                };
                exchange.sendResponseHeaders(status, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
