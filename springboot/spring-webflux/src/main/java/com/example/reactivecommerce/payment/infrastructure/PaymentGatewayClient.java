package com.example.reactivecommerce.payment.infrastructure;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.reactivecommerce.payment.application.PaymentGateway;
import com.example.reactivecommerce.platform.client.PartnerErrors;
import com.example.reactivecommerce.platform.client.PartnerWebClientFactory;
import com.example.reactivecommerce.shared.Money;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.reactor.bulkhead.operator.BulkheadOperator;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import reactor.core.publisher.Mono;

/**
 * Payment provider adapter. Order of the resilience operators, innermost first (the same order as
 * Resilience4j's own annotations: Retry(CircuitBreaker(TimeLimiter(Bulkhead(call))))):
 * <ol>
 *   <li><b>bulkhead</b>: at most N calls in flight to this provider. Excess calls are rejected at
 *       once (BulkheadFullException) instead of queueing, which bounds what a slow provider can tie up</li>
 *   <li><b>timeout</b>: per attempt</li>
 *   <li><b>circuit breaker</b>: counts attempts; when open it fails fast with CallNotPermittedException,
 *       without touching the network</li>
 *   <li><b>retry</b>: transient errors only. An open circuit or a full bulkhead is not retried,
 *       because retrying a rejection only adds load</li>
 * </ol>
 * <ul>
 *   <li><b>POST is retried</b>: that is only safe because of the {@code Idempotency-Key} header.
 *       The provider returns the first result for a repeated key instead of charging twice.</li>
 *   <li><b>402 is a decline</b>: a business answer, returned as a value. It does not count as a
 *       circuit-breaker failure, so a wave of declined cards cannot open the circuit.</li>
 * </ul>
 */
@Component
class PaymentGatewayClient implements PaymentGateway {

    private static final String PARTNER = "payment";

    record AuthorizeRequest(UUID orderId, BigDecimal amount, String currency) {
    }

    record GatewayResponse(String status, String reference, String reason) {
    }

    private final WebClient http;
    private final CircuitBreaker circuitBreaker;
    private final Bulkhead bulkhead;

    PaymentGatewayClient(PartnerWebClientFactory clients, CircuitBreakerRegistry breakers, BulkheadRegistry bulkheads) {
        this.http = clients.create(PARTNER);
        this.circuitBreaker = breakers.circuitBreaker("paymentGateway");
        this.bulkhead = bulkheads.bulkhead("paymentGateway");
    }

    @Override
    public Mono<Authorization> authorize(UUID orderId, Money amount) {
        return http.post().uri("/payments")
                .header("Idempotency-Key", orderId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new AuthorizeRequest(orderId, amount.amount(), amount.currency()))
                .exchangeToMono(response -> response.statusCode().value() == HttpStatus.PAYMENT_REQUIRED.value()
                        ? response.bodyToMono(GatewayResponse.class).map(r -> new Authorization(false, null, r.reason()))
                        : response.statusCode().is2xxSuccessful()
                                ? response.bodyToMono(GatewayResponse.class).map(r -> new Authorization(true, r.reference(), null))
                                : response.createError())
                .transformDeferred(BulkheadOperator.of(bulkhead))
                .timeout(Duration.ofSeconds(2))
                .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
                .retryWhen(PartnerErrors.retryTransient())
                .onErrorMap(PartnerErrors.translate(PARTNER));
    }

    @Override
    public Mono<Void> voidAuthorization(String reference) {
        return http.delete().uri("/payments/{reference}", reference)
                .retrieve()
                .toBodilessEntity()
                .then()
                .transformDeferred(BulkheadOperator.of(bulkhead))
                .timeout(Duration.ofSeconds(2))
                .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
                .retryWhen(PartnerErrors.retryTransient()) // DELETE is idempotent by definition
                .onErrorMap(PartnerErrors.translate(PARTNER));
    }
}
