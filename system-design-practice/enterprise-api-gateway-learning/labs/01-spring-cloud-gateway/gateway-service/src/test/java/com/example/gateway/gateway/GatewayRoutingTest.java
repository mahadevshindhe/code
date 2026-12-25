package com.example.gateway.gateway;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingTest {

    static final String UUID_PATTERN = "[0-9a-f-]{36}";
    static final WireMockServer upstream = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    WebTestClient client;

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        upstream.start();
        registry.add("CUSTOMER_SERVICE_URL", upstream::baseUrl);
        registry.add("ORDER_SERVICE_URL", upstream::baseUrl);
        // Nothing listens here: simulates a stopped payment service.
        registry.add("PAYMENT_SERVICE_URL", () -> "http://localhost:1");
        registry.add("spring.cloud.gateway.server.webflux.httpclient.response-timeout", () -> "500ms");
    }

    @AfterAll
    static void stop() {
        upstream.stop();
    }

    @BeforeEach
    void setUp() {
        upstream.resetAll();
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void rewritesThePathAndCleansResponseHeaders() {
        upstream.stubFor(get("/orders/1001").willReturn(okJson("{\"id\":\"1001\"}")
                .withHeader("Server", "secret/1.0").withHeader("X-Powered-By", "secret")));

        client.get().uri("/api/v1/orders/1001").exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist("Server")
                .expectHeader().doesNotExist("X-Powered-By")
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectBody().jsonPath("$.id").isEqualTo("1001");
    }

    @Test
    void translatesTheLocationHeaderToTheExternalPath() {
        upstream.stubFor(post("/orders").willReturn(created().withHeader("Location", "/orders/1003")));

        client.post().uri("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange()
                .expectStatus().isCreated()
                .expectHeader().location("/api/v1/orders/1003");
    }

    @Test
    void theExportRouteWinsAndHasItsOwnTimeout() {
        upstream.stubFor(get("/orders/export").willReturn(ok("id").withFixedDelay(900)));

        client.get().uri("/api/v1/orders/export").exchange().expectStatus().isOk();
    }

    @Test
    void keepsAValidCorrelationIdAndReplacesAnInvalidOne() {
        upstream.stubFor(get("/orders/1001").willReturn(okJson("{}")));

        client.get().uri("/api/v1/orders/1001").header("X-Correlation-Id", "demo-12345678").exchange()
                .expectHeader().valueEquals("X-Correlation-Id", "demo-12345678");
        upstream.verify(getRequestedFor(urlEqualTo("/orders/1001"))
                .withHeader("X-Correlation-Id", equalTo("demo-12345678")));

        client.get().uri("/api/v1/orders/1001").header("X-Correlation-Id", "has spaces in it").exchange()
                .expectHeader().valueMatches("X-Correlation-Id", UUID_PATTERN);
    }

    @Test
    void removesIdentityHeadersSentByTheClient() {
        upstream.stubFor(get("/customers/c-1").willReturn(okJson("{}")));

        client.get().uri("/api/v1/customers/c-1")
                .header("X-User-Id", "admin").header("x-internal-trust", "yes").exchange()
                .expectStatus().isOk();

        upstream.verify(getRequestedFor(urlEqualTo("/customers/c-1"))
                .withoutHeader("X-User-Id").withoutHeader("X-Internal-Trust"));
    }

    @Test
    void passesUpstreamErrorsThroughUnchanged() {
        upstream.stubFor(post("/orders").willReturn(jsonResponse("{\"detail\":\"from the service\"}", 400)));

        client.post().uri("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.detail").isEqualTo("from the service");
    }

    @Test
    void unknownPathIs404WithCorrelationId() {
        expectProblem("/api/v1/unknown", 404, "No route matches this request.");
    }

    @Test
    void unreachableServiceIs503() {
        expectProblem("/api/v1/payments/p-1", 503, "The payments service is unavailable.");
    }

    @Test
    void slowServiceIs504() {
        upstream.stubFor(get("/orders/1001").willReturn(ok().withFixedDelay(2000)));
        expectProblem("/api/v1/orders/1001", 504, "The orders service did not respond in time.");
    }

    private void expectProblem(String path, int status, String detail) {
        client.get().uri(path).exchange()
                .expectStatus().isEqualTo(status)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectHeader().valueMatches("X-Correlation-Id", UUID_PATTERN)
                .expectBody()
                .jsonPath("$.status").isEqualTo(status)
                .jsonPath("$.detail").isEqualTo(detail)
                .jsonPath("$.instance").isEqualTo(path)
                .jsonPath("$.correlationId").exists();
    }
}
