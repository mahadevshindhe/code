package com.example.reactivecommerce.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.payment.application.PaymentGateway.Authorization;
import com.example.reactivecommerce.platform.client.PartnerProperties;
import com.example.reactivecommerce.platform.client.PartnerWebClientFactory;
import com.example.reactivecommerce.platform.error.ErrorCode;
import com.example.reactivecommerce.platform.error.ExternalServiceException;
import com.example.reactivecommerce.shared.Money;
import com.example.reactivecommerce.simulator.PartnerSimulator;

import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import reactor.core.publisher.Flux;
import reactor.netty.DisposableServer;
import reactor.test.StepVerifier;

/**
 * Failure-injection scenarios for the payment client: the real adapter over real HTTP against the
 * simulator's deterministic faults. Small breaker and bulkhead sizes make each scenario quick to
 * trigger.
 */
class PaymentResilienceScenarioTest {

    private static final Money OK = Money.of("10.00", "EUR");
    private static final Money DECLINED = Money.of("6000.00", "EUR");
    private static final Money OUTAGE = new Money(PartnerSimulator.FAIL_AMOUNT, "EUR");
    private static final Money SLOW = new Money(PartnerSimulator.SLOW_AMOUNT, "EUR");

    private static DisposableServer simulator;
    private PartnerWebClientFactory clients;
    private PaymentGatewayClient gateway;
    private CircuitBreaker breaker;

    @BeforeAll
    static void startSimulator() {
        simulator = PartnerSimulator.start(0);
    }

    @AfterAll
    static void stopSimulator() {
        simulator.disposeNow();
    }

    @BeforeEach
    void freshResilienceState() {
        clients = new PartnerWebClientFactory(WebClient.builder(), new PartnerProperties(Map.of("payment",
                new PartnerProperties.Endpoint(URI.create("http://127.0.0.1:" + simulator.port() + "/payments"),
                        Duration.ofSeconds(1), Duration.ofSeconds(5), 50, Duration.ofSeconds(2)))));
        CircuitBreakerRegistry breakers = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(6).minimumNumberOfCalls(6).failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .ignoreExceptions(BulkheadFullException.class)
                .build());
        BulkheadRegistry bulkheads = BulkheadRegistry.of(BulkheadConfig.custom()
                .maxConcurrentCalls(2).maxWaitDuration(Duration.ZERO).build());
        gateway = new PaymentGatewayClient(clients, breakers, bulkheads);
        breaker = breakers.circuitBreaker("paymentGateway");
    }

    @Test
    void outageIsRetriedThenReportedAsUnavailable() {
        StepVerifier.create(gateway.authorize(UUID.randomUUID(), OUTAGE))
                .expectErrorSatisfies(e -> assertThat(e).isInstanceOf(ExternalServiceException.class)
                        .hasMessage("payment: responded 503 Service Unavailable"))
                .verify(Duration.ofSeconds(10));
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isEqualTo(3); // 1 call + 2 retries, each recorded
    }

    @Test
    void openCircuitFailsFastWithoutCallingTheProvider() {
        // Two outage calls = 6 failed attempts: the window is full and 100% failed, so the breaker opens
        for (int i = 0; i < 2; i++) {
            StepVerifier.create(gateway.authorize(UUID.randomUUID(), OUTAGE)).expectError().verify(Duration.ofSeconds(10));
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        long start = System.nanoTime();
        StepVerifier.create(gateway.authorize(UUID.randomUUID(), OK)) // would succeed, but is never sent
                .expectErrorSatisfies(e -> assertThat(e).hasMessage("payment: circuit open, failing fast"))
                .verify(Duration.ofSeconds(5));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(500));
        assertThat(breaker.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(1);
    }

    @Test
    void declinesAreBusinessOutcomesAndNeverOpenTheCircuit() {
        Flux.range(0, 8).concatMap(_ -> gateway.authorize(UUID.randomUUID(), DECLINED))
                .as(StepVerifier::create)
                .expectNextCount(8)
                .verifyComplete();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();
        StepVerifier.create(gateway.authorize(UUID.randomUUID(), DECLINED))
                .assertNext(a -> assertThat(a).isEqualTo(new Authorization(false, null, "Amount exceeds card limit")))
                .verifyComplete();
    }

    @Test
    void slowProviderTimesOutPerAttempt() {
        StepVerifier.create(gateway.authorize(UUID.randomUUID(), SLOW))
                .expectErrorSatisfies(e -> assertThat(((ExternalServiceException) e).errorCode()).isEqualTo(ErrorCode.UPSTREAM_TIMEOUT))
                .verify(Duration.ofSeconds(15)); // 3 attempts x 2 s timeout, plus backoff
    }

    @Test
    void bulkheadRejectsExcessConcurrentCallsImmediately() {
        List<String> outcomes = Flux.range(0, 6)
                .flatMap(_ -> gateway.authorize(UUID.randomUUID(), SLOW)
                        .map(_ -> "ok")
                        .onErrorResume(e -> reactor.core.publisher.Mono.just(e.getMessage())), 6)
                .collectList()
                .block(Duration.ofSeconds(20)); // test thread only

        // 2 permits: those calls reach the slow provider and time out. The other 4 are rejected without a network call.
        assertThat(outcomes).filteredOn("payment: too many concurrent calls"::equals).hasSize(4);
        // The breaker saw only the admitted calls' 6 timed-out attempts (2 calls x 3 attempts), never the 4 rejections.
        // Those 6 real failures DO open it, as they should.
        assertThat(breaker.getMetrics().getNumberOfBufferedCalls()).isEqualTo(6);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isEqualTo(6);
    }
}
