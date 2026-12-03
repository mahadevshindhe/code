package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.example.reactivecommerce.platform.error.ExternalServiceException;

import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.util.retry.Retry;

/**
 * Error handling. Errors are signals that travel downstream until an operator handles them.
 * <ul>
 *   <li><b>onErrorReturn</b>: static fallback value. Use only when a default really is correct.</li>
 *   <li><b>onErrorResume</b>: fallback publisher (cache, secondary service), usually filtered by type.</li>
 *   <li><b>onErrorMap</b>: translate a technical error into a domain error at the adapter boundary.</li>
 *   <li><b>doOnError</b>: side effect only (log, metric). The error keeps propagating.</li>
 *   <li><b>retry / retryWhen</b>: re-subscribe. Only safe when the operation is idempotent. Prefer
 *       {@code Retry.backoff(...).jitter(...).filter(transient)}, never an immediate retry loop.</li>
 *   <li><b>timeout</b>: fail if nothing arrives in time; it cancels the slow source.</li>
 * </ul>
 */
class ErrorHandlingOperatorsTest {

    @Test
    void onErrorReturnProvidesAStaticFallback() {
        StepVerifier.create(Mono.<Integer>error(new IOException()).onErrorReturn(0)).expectNext(0).verifyComplete();
    }

    @Test
    void onErrorResumeSwitchesToAFallbackForSelectedErrorsOnly() {
        Mono<String> fromCache = Mono.just("cached-price");
        StepVerifier.create(Mono.<String>error(new IOException("timeout")).onErrorResume(IOException.class, _ -> fromCache))
                .expectNext("cached-price")
                .verifyComplete();
        StepVerifier.create(Mono.<String>error(new IllegalArgumentException("bug")).onErrorResume(IOException.class, _ -> fromCache))
                .expectError(IllegalArgumentException.class) // bugs must not be masked by fallbacks
                .verify();
    }

    @Test
    void onErrorMapTranslatesAtTheBoundary() {
        StepVerifier.create(Mono.error(new IOException("connection reset"))
                        .onErrorMap(IOException.class, e -> new ExternalServiceException("payment-gateway", "unreachable", e)))
                .expectErrorSatisfies(e -> assertThat(e).isInstanceOf(ExternalServiceException.class).hasCauseInstanceOf(IOException.class))
                .verify();
    }

    @Test
    void doOnErrorObservesWithoutHandling() {
        List<String> logged = new CopyOnWriteArrayList<>();
        StepVerifier.create(Mono.error(new IOException("x")).doOnError(e -> logged.add(e.getMessage())))
                .expectError(IOException.class)
                .verify();
        assertThat(logged).containsExactly("x");
    }

    @Test
    void retryResubscribesSoTheSourceMustBeLazy() {
        AtomicInteger attempts = new AtomicInteger();
        Mono<String> flaky = Mono.fromCallable(() -> {
            if (attempts.incrementAndGet() < 3) {
                throw new IOException("transient");
            }
            return "ok";
        });

        StepVerifier.create(flaky.retry(5)).expectNext("ok").verifyComplete();
        assertThat(attempts).hasValue(3);
    }

    @Test
    void retryWhenWithExponentialBackoffAndExhaustion() {
        AtomicInteger attempts = new AtomicInteger();
        StepVerifier.withVirtualTime(() -> Mono.fromCallable(() -> {
                            attempts.incrementAndGet();
                            throw new IOException("still down");
                        })
                        .retryWhen(Retry.backoff(3, Duration.ofMillis(100))
                                .filter(IOException.class::isInstance))) // retry transient errors only
                .expectSubscription()
                .thenAwait(Duration.ofSeconds(5))
                .expectErrorSatisfies(e -> {
                    assertThat(Exceptions.isRetryExhausted(e)).isTrue();
                    assertThat(e).hasCauseInstanceOf(IOException.class);
                })
                .verify();
        assertThat(attempts).hasValue(4); // 1 call + 3 retries
    }

    @Test
    void retryWhenSkipsNonTransientErrors() {
        AtomicInteger attempts = new AtomicInteger();
        StepVerifier.create(Mono.fromCallable(() -> {
                            attempts.incrementAndGet();
                            throw new IllegalArgumentException("declined: invalid card");
                        })
                        .retryWhen(Retry.backoff(3, Duration.ofMillis(100)).filter(IOException.class::isInstance)))
                .expectError(IllegalArgumentException.class)
                .verify();
        assertThat(attempts).hasValue(1);
    }

    @Test
    void timeoutFailsAndCancelsTheSlowSource() {
        AtomicInteger cancelled = new AtomicInteger();
        StepVerifier.withVirtualTime(() -> Mono.delay(Duration.ofSeconds(10))
                        .doOnCancel(cancelled::incrementAndGet)
                        .timeout(Duration.ofSeconds(2)))
                .expectSubscription()
                .thenAwait(Duration.ofSeconds(2))
                .expectError(TimeoutException.class)
                .verify();
        assertThat(cancelled).hasValue(1);
    }

    @Test
    void timeoutWithFallback() {
        StepVerifier.withVirtualTime(() -> Mono.delay(Duration.ofSeconds(10)).thenReturn("live")
                        .timeout(Duration.ofSeconds(2), Mono.just("degraded")))
                .thenAwait(Duration.ofSeconds(2))
                .expectNext("degraded")
                .verifyComplete();
    }
}
