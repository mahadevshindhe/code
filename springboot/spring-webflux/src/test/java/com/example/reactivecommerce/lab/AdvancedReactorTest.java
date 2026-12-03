package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;
import reactor.util.context.Context;

/** Stage 7 lab: Sinks, request-scoped state across threads, and cleanup on cancellation. */
class AdvancedReactorTest {

    // ---- Sinks: the bridge from imperative code into a Flux ----

    @Test
    void multicastSinkDeliversToCurrentSubscribersOnly() {
        Sinks.Many<String> sink = Sinks.many().multicast().directBestEffort();
        List<String> early = new CopyOnWriteArrayList<>();
        sink.asFlux().subscribe(early::add);

        sink.tryEmitNext("a");
        List<String> late = new CopyOnWriteArrayList<>();
        sink.asFlux().subscribe(late::add);
        sink.tryEmitNext("b");

        assertThat(early).containsExactly("a", "b");
        assertThat(late).containsExactly("b"); // hot: no replay
    }

    @Test
    void emitResultTellsYouWhenNobodyCanTakeTheValue() {
        // No subscriber yet: a buffering unicast sink queues the value for its future subscriber...
        assertThat(Sinks.many().unicast().onBackpressureBuffer().tryEmitNext(1)).isEqualTo(Sinks.EmitResult.OK);
        // ...an onBackpressureError one does not (no demand without a subscriber)
        assertThat(Sinks.many().unicast().onBackpressureError().tryEmitNext(1)).isEqualTo(Sinks.EmitResult.FAIL_ZERO_SUBSCRIBER);

        Sinks.Many<Integer> direct = Sinks.many().multicast().directAllOrNothing();
        // Nobody subscribed: a direct multicast sink has nowhere to put it
        assertThat(direct.tryEmitNext(1)).isEqualTo(Sinks.EmitResult.FAIL_ZERO_SUBSCRIBER);
        direct.tryEmitComplete();
        assertThat(direct.tryEmitNext(2)).isEqualTo(Sinks.EmitResult.FAIL_TERMINATED);
    }

    @Test
    void concurrentTryEmitCanFailAndEmitNextWithBusyLoopRetries() {
        Sinks.Many<Integer> sink = Sinks.many().replay().all();
        Flux.range(0, 1_000)
                .parallel(4).runOn(Schedulers.parallel())
                // tryEmitNext from 4 threads could return FAIL_NON_SERIALIZED; this handler retries for up to 1 s
                .doOnNext(i -> sink.emitNext(i, Sinks.EmitFailureHandler.busyLooping(Duration.ofSeconds(1))))
                .sequential()
                .blockLast(); // test thread
        sink.tryEmitComplete();
        StepVerifier.create(sink.asFlux().count()).expectNext(1_000L).verifyComplete();
    }

    // ---- Request-scoped state: ThreadLocal vs Reactor Context vs ScopedValue ----

    private static final ThreadLocal<String> TENANT_TL = new ThreadLocal<>();
    private static final ScopedValue<String> TENANT_SV = ScopedValue.newInstance();

    @Test
    void threadLocalIsLostWhenTheChainHopsThreads() {
        TENANT_TL.set("acme");
        try {
            String seen = Mono.just("x")
                    .publishOn(Schedulers.parallel())
                    .map(_ -> String.valueOf(TENANT_TL.get()))
                    .block(Duration.ofSeconds(1));
            assertThat(seen).isEqualTo("null");
        } finally {
            TENANT_TL.remove();
        }
    }

    @Test
    void scopedValueIsAlsoBoundToTheThreadThatOpenedTheScope() {
        AtomicReference<String> seen = new AtomicReference<>();
        ScopedValue.where(TENANT_SV, "acme").run(() -> seen.set(Mono.just("x")
                .publishOn(Schedulers.parallel())
                .map(_ -> TENANT_SV.isBound() ? TENANT_SV.get() : "unbound")
                .block(Duration.ofSeconds(1))));
        // ScopedValue fixes ThreadLocal's leaks and mutability, but not thread hops: it is for structured, blocking code
        assertThat(seen).hasValue("unbound");
    }

    @Test
    void reactorContextTravelsWithTheSubscriptionAcrossThreads() {
        Mono<String> chain = Mono.just("x")
                .publishOn(Schedulers.parallel())
                .flatMap(_ -> Mono.deferContextual(ctx -> Mono.just(ctx.<String>get("tenant"))));
        StepVerifier.create(chain.contextWrite(Context.of("tenant", "acme")))
                .expectNext("acme")
                .verifyComplete();
    }

    // ---- Cancellation and cleanup ----

    @Test
    void usingWhenReleasesTheResourceOnCancelToo() {
        AtomicReference<String> cleanup = new AtomicReference<>();
        Flux<Long> ticks = Flux.usingWhen(
                Mono.just("connection"),
                _ -> Flux.interval(Duration.ofMillis(10)),
                _ -> Mono.fromRunnable(() -> cleanup.set("complete")),
                (_, _) -> Mono.fromRunnable(() -> cleanup.set("error")),
                _ -> Mono.fromRunnable(() -> cleanup.set("cancel")));

        StepVerifier.create(ticks.take(3)).expectNextCount(3).verifyComplete();
        // take(3) cancels upstream: the cancel path runs, not the complete path
        assertThat(cleanup).hasValue("cancel");
    }

    @Test
    void timeoutCancelsTheSlowSourceInsteadOfLeavingItRunning() {
        AtomicBoolean cancelled = new AtomicBoolean();
        StepVerifier.withVirtualTime(() -> Mono.never().doOnCancel(() -> cancelled.set(true)).timeout(Duration.ofSeconds(2)))
                .thenAwait(Duration.ofSeconds(2))
                .expectError(java.util.concurrent.TimeoutException.class)
                .verify(Duration.ofSeconds(1));
        assertThat(cancelled).isTrue();
    }
}
