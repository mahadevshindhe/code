package com.example.reactivecommerce.platform.client;

import java.time.Duration;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.example.reactivecommerce.platform.error.ApplicationException;
import com.example.reactivecommerce.platform.error.ErrorCode;
import com.example.reactivecommerce.platform.error.ExternalServiceException;

import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.netty.handler.timeout.ReadTimeoutException;
import reactor.util.retry.Retry;
import reactor.util.retry.RetryBackoffSpec;

/**
 * Shared failure policy for partner calls. Order in a pipeline: retry first (it needs the
 * raw transport exception to decide whether a failure is transient), then translate.
 *
 * <pre>
 * http.get()...retrieve().bodyToMono(Dto.class)
 *     .retryWhen(PartnerErrors.retryTransient())     // only for idempotent operations!
 *     .onErrorMap(PartnerErrors.translate("payment"))
 * </pre>
 */
public final class PartnerErrors {

    private PartnerErrors() {
    }

    /**
     * Transient failures are worth a retry: connection failures and resets, timeouts, 502/503/504
     * and 429. A 4xx (other than 429) is a contract or business error; retrying it changes nothing.
     */
    public static boolean isTransient(Throwable error) {
        return switch (error) {
            case WebClientResponseException e -> switch (e.getStatusCode().value()) {
                case 429, 502, 503, 504 -> true;
                default -> false;
            };
            case WebClientRequestException _, TimeoutException _ -> true;
            default -> false;
        };
    }

    /**
     * Two retries with exponential backoff and jitter. Jitter matters: without it, every instance
     * retries a recovering partner at the same moment, a self-inflicted thundering herd. The
     * original exception is rethrown when retries run out, so translation still sees it.
     */
    public static RetryBackoffSpec retryTransient() {
        return Retry.backoff(2, Duration.ofMillis(100))
                .maxBackoff(Duration.ofSeconds(1))
                .jitter(0.5)
                .filter(PartnerErrors::isTransient)
                .onRetryExhaustedThrow((spec, signal) -> signal.failure());
    }

    /** Converts transport and HTTP errors into the application's error model. */
    public static Function<Throwable, Throwable> translate(String partner) {
        return error -> switch (error) {
            case ApplicationException e -> e;
            case CallNotPermittedException e -> new ExternalServiceException(partner, "circuit open, failing fast", e);
            case BulkheadFullException e -> new ExternalServiceException(partner, "too many concurrent calls", e);
            case WebClientResponseException e -> new ExternalServiceException(partner,
                    "responded %d %s".formatted(e.getStatusCode().value(), e.getStatusText()), e);
            case TimeoutException e -> new ExternalServiceException(ErrorCode.UPSTREAM_TIMEOUT, partner, "timed out", e);
            case WebClientRequestException e when e.getCause() instanceof ReadTimeoutException ->
                    new ExternalServiceException(ErrorCode.UPSTREAM_TIMEOUT, partner, "response timed out", e);
            case WebClientRequestException e -> new ExternalServiceException(partner, "unreachable: " + e.getMessage(), e);
            default -> error;
        };
    }
}
