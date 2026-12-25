package com.example.gateway.gateway;

import java.time.Duration;
import java.util.List;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "resilience4j.circuitbreaker.instances.recommendations.wait-duration-in-open-state=1s"})
class ResilienceTest {

    static final WireMockServer downstream = new WireMockServer(options().dynamicPort().containerThreads(100));

    @LocalServerPort
    int port;

    @Autowired
    CircuitBreakerRegistry breakers;

    WebTestClient client;

    @DynamicPropertySource
    static void url(DynamicPropertyRegistry registry) {
        downstream.start();
        registry.add("DOWNSTREAM_URL", downstream::baseUrl);
    }

    @AfterAll
    static void stop() {
        downstream.stop();
    }

    @BeforeEach
    void setUp() {
        downstream.resetAll();
        breakers.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build();
    }

    @Test
    void getIsRetriedOnce() {
        downstream.stubFor(get("/orders/1").inScenario("flaky").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(serviceUnavailable()).willSetStateTo("recovered"));
        downstream.stubFor(get("/orders/1").inScenario("flaky").whenScenarioStateIs("recovered").willReturn(okJson("{}")));

        client.get().uri("/api/v1/orders/1").exchange().expectStatus().isOk();
        downstream.verify(2, getRequestedFor(urlEqualTo("/orders/1")));
    }

    @Test
    void clientErrorsAreNeitherRetriedNorCounted() {
        downstream.stubFor(get("/orders/1").willReturn(badRequest()));

        client.get().uri("/api/v1/orders/1").exchange().expectStatus().isBadRequest();

        downstream.verify(1, getRequestedFor(urlEqualTo("/orders/1")));
        assertThat(breakers.circuitBreaker("orders").getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @Test
    void aTimedOutPaymentIsSentOnceAndReportedAsUnknown() {
        downstream.stubFor(post("/payments").willReturn(ok().withFixedDelay(3500)));

        pay().expectStatus().isEqualTo(504)
                .expectBody().jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains("unknown"));
        downstream.verify(1, postRequestedFor(urlEqualTo("/payments")));
    }

    @Test
    void aFailedPaymentNeverClaimsThatNothingWasCharged() {
        downstream.stubFor(post("/payments").willReturn(serverError()));

        pay().expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains("unknown"));
    }

    @Test
    void anOpenBreakerRejectsPaymentsWithoutSendingThem() {
        breakers.circuitBreaker("payments").transitionToOpenState();

        pay().expectStatus().isEqualTo(503)
                .expectHeader().valueEquals("Retry-After", "10")
                .expectBody().jsonPath("$.detail").value(String.class, detail -> assertThat(detail).contains("No charge"));
        downstream.verify(0, postRequestedFor(urlEqualTo("/payments")));
    }

    @Test
    void breakerOpensOnErrorsAndClosesAfterRecovery() throws InterruptedException {
        CircuitBreaker breaker = breakers.circuitBreaker("recommendations");
        downstream.stubFor(get("/recommendations").willReturn(serverError()));
        for (int i = 0; i < 10; i++) {
            recommend().expectStatus().isOk().expectHeader().valueEquals("X-Degraded", "true");
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        downstream.resetRequests();
        recommend().expectHeader().valueEquals("X-Degraded", "true");
        downstream.verify(0, getRequestedFor(urlEqualTo("/recommendations")));

        downstream.stubFor(get("/recommendations").willReturn(okJson("{\"items\":[1]}")));
        Thread.sleep(1200);
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        for (int i = 0; i < 3; i++) {
            recommend().expectHeader().doesNotExist("X-Degraded");
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void theBulkheadLimitsConcurrentCallsWithoutOpeningTheBreaker() {
        downstream.stubFor(get("/recommendations").willReturn(okJson("{\"items\":[1]}").withFixedDelay(200)));

        WebClient parallel = WebClient.create("http://localhost:" + port);
        List<Boolean> degraded = Flux.range(0, 30)
                .flatMap(i -> parallel.get().uri("/api/v1/recommendations").retrieve().toBodilessEntity(), 30)
                .map(response -> response.getHeaders().containsHeader("X-Degraded"))
                .collectList().block();

        assertThat(degraded).hasSize(30).contains(true, false);
        assertThat(downstream.countRequestsMatching(getRequestedFor(urlEqualTo("/recommendations")).build()).getCount())
                .isLessThan(30);
        assertThat(breakers.circuitBreaker("recommendations").getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @Test
    void fallbacksAreNotReachableFromOutside() {
        for (String name : List.of("recommendations", "orders", "payments")) {
            client.get().uri("/fallback/" + name).exchange().expectStatus().isNotFound();
        }
    }

    private WebTestClient.ResponseSpec recommend() {
        return client.get().uri("/api/v1/recommendations").exchange();
    }

    private WebTestClient.ResponseSpec pay() {
        return client.post().uri("/api/v1/payments").bodyValue("{}").exchange();
    }
}
