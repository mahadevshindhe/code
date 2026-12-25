package com.example.gateway.basics;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import com.example.httpbin.HttpBinServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import redis.embedded.RedisServer;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayBasicsApplicationTests {

    static final DisposableServer upstream = HttpBinServer.start(0);

    static final int redisPort = TestSocketUtils.findAvailableTcpPort();

    static RedisServer redis;

    @LocalServerPort
    int port;

    WebTestClient client;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("httpbin.uri", () -> "http://localhost:" + upstream.port());
        registry.add("websocket.uri", () -> "ws://localhost:" + upstream.port());
        registry.add("spring.data.redis.port", () -> redisPort);
    }

    @BeforeAll
    static void startRedis() throws IOException {
        redis = new RedisServer(redisPort);
        redis.start();
    }

    @AfterAll
    static void stopServers() throws IOException {
        redis.stop();
        upstream.disposeNow();
    }

    @BeforeEach
    void createClient() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
            // Generous: the first Redis-backed request also initialises the Redis client
            .responseTimeout(Duration.ofSeconds(30)).build();
    }

    WebTestClient.ResponseSpec get(String path, String host) {
        return client.get().uri(path).header("Host", host).exchange();
    }

    @Test
    void pathRoute() {
        client.get().uri("/get").exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$.uri").isEqualTo("/get");
    }

    @Test
    void hostRoute() {
        get("/headers", "www.myhost.org")
            .expectStatus().isOk()
            .expectBody().jsonPath("$.uri").isEqualTo("/headers");
    }

    @Test
    void unmatchedRequestIsNotFound() {
        get("/headers", "www.unknown.org").expectStatus().isNotFound();
    }

    @Test
    void rewriteRoute() {
        get("/foo/get", "www.rewrite.org")
            .expectStatus().isOk()
            .expectBody().jsonPath("$.uri").isEqualTo("/get");
    }

    @Test
    void circuitBreakerTimesOut() {
        get("/delay/3", "www.circuitbreaker.org").expectStatus().isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
    }

    @Test
    void circuitBreakerFallsBack() {
        get("/delay/3", "www.circuitbreakerfallback.org")
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo("This is a fallback");
    }

    @Test
    void limitedRouteRequiresAuthentication() {
        get("/anything/1", "www.limited.org").expectStatus().isUnauthorized();
    }

    @Test
    void rateLimiterRejectsBurst() {
        var statuses = IntStream.range(0, 20)
            .mapToObj(i -> client.get().uri("/anything/1")
                .headers(h -> {
                    h.setBasicAuth("user", "password");
                    h.set("Host", "www.limited.org");
                })
                .exchange().returnResult(Void.class).getStatus())
            .toList();

        // The limiter allows requests when Redis is down, so a 429 also proves Redis was used.
        assertThat(statuses).contains(HttpStatus.OK, HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void webSocketRoute() {
        AtomicReference<String> reply = new AtomicReference<>();
        new ReactorNettyWebSocketClient()
            .execute(URI.create("ws://localhost:" + port + "/echo"),
                    session -> session.send(Mono.just(session.textMessage("hello")))
                        .then(session.receive().next().map(WebSocketMessage::getPayloadAsText)
                            .doOnNext(reply::set).then()))
            .block(Duration.ofSeconds(10));
        assertThat(reply).hasValue("hello");
    }

    @Test
    void actuatorListsRoutes() {
        client.get().uri("/actuator/gateway/routes").exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$[?(@.route_id == 'rewrite_route')]").exists();
    }

}
