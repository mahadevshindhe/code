package com.example.gateway.gateway;

import java.time.Duration;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/** Redis is unreachable in this test, so every successful call also proves that quotas fail open (F2). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0", "spring.data.redis.port=1", "spring.test.metrics.export=true"})
class PlatformPolicyTest {

    static final WireMockServer services = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @LocalManagementPort
    int managementPort;

    @Autowired
    CircuitBreakerRegistry breakers;

    @Autowired
    MeterRegistry meters;

    WebTestClient client;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        services.start();
        registry.add("JWKS_URI", () -> services.baseUrl() + "/certs");
        registry.add("ORDER_SERVICE_URL", services::baseUrl);
        registry.add("PAYMENT_SERVICE_URL", services::baseUrl);
        registry.add("CUSTOMER_SERVICE_URL", () -> "http://localhost:1"); // stopped
    }

    @AfterAll
    static void stop() {
        services.stop();
    }

    @BeforeEach
    void setUp() {
        services.resetAll();
        TestTokens.serveKeys(services);
        breakers.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build();
    }

    @Test
    void v1IsDeprecatedAndV2IsNot() {
        services.stubFor(get(urlMatching("/v[12]/orders/1001")).willReturn(okJson("{}")));

        call(HttpMethod.GET, "/api/v1/orders/1001", "customer").expectStatus().isOk()
                .expectHeader().valueEquals("Sunset", "Fri, 31 Dec 2027 23:59:59 GMT")
                .expectHeader().exists("Deprecation");
        call(HttpMethod.GET, "/api/v2/orders/1001", "customer").expectStatus().isOk()
                .expectHeader().doesNotExist("Deprecation");
    }

    @Test
    void redisOutageIsVisibleInAMetric() {
        services.stubFor(get("/v2/orders/1001").willReturn(okJson("{}")));
        call(HttpMethod.GET, "/api/v2/orders/1001", "customer").expectStatus().isOk();
        assertThat(meters.counter("quota.store.errors", "policy", "orders-read").count()).isPositive();
    }

    @Test
    void rolesAreEnforced() {
        services.stubFor(get("/settlements").willReturn(okJson("[]")));

        call(HttpMethod.GET, "/api/v2/settlements", "merchant").expectStatus().isOk();
        call(HttpMethod.GET, "/api/v2/settlements", "customer").expectStatus().isForbidden()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
        client.get().uri("/api/v2/settlements").exchange().expectStatus().isUnauthorized();
        call(HttpMethod.GET, "/fallback/payments", "customer").expectStatus().isForbidden();
    }

    @Test
    void anUnknownProviderResultPassesAsAccepted() {
        services.stubFor(post("/payments").willReturn(status(202).withBody("{\"status\":\"PENDING\"}")));
        call(HttpMethod.POST, "/api/v2/payments", "customer").expectStatus().isAccepted();
        services.verify(postRequestedFor(urlEqualTo("/payments")).withHeader("Authorization", matching("Bearer .+")));
    }

    @Test
    void paymentsAreNeverRetriedByTheGateway() {
        services.stubFor(post("/payments").willReturn(serviceUnavailable()));

        call(HttpMethod.POST, "/api/v2/payments", "customer").expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains("unknown"))
                .jsonPath("$.correlationId").exists();
        services.verify(1, postRequestedFor(urlEqualTo("/payments")));
    }

    @Test
    void aStoppedServiceDoesNotAffectOthers() {
        services.stubFor(get("/payments/p-1").willReturn(okJson("{}")));
        for (int i = 0; i < 25; i++) {
            call(HttpMethod.GET, "/api/v2/customers/me", "customer").expectStatus().isEqualTo(503);
        }
        assertThat(breakers.circuitBreaker("customers").getState()).isEqualTo(CircuitBreaker.State.OPEN);
        call(HttpMethod.GET, "/api/v2/payments/p-1", "customer").expectStatus().isOk();
    }

    @Test
    void healthAndMetricsAreOnlyOnTheManagementPort() {
        client.get().uri("/actuator/prometheus").exchange().expectStatus().isUnauthorized();
        WebTestClient management = WebTestClient.bindToServer().baseUrl("http://localhost:" + managementPort).build();
        management.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
        management.get().uri("/actuator/prometheus").exchange().expectStatus().isOk();
    }

    private WebTestClient.ResponseSpec call(HttpMethod method, String path, String role) {
        return client.method(method).uri(path)
                .headers(headers -> headers.setBearerAuth(TestTokens.token(TestTokens.ALICE, role))).exchange();
    }
}
