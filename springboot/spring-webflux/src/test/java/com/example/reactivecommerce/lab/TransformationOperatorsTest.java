package com.example.reactivecommerce.lab;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.example.reactivecommerce.lab.OperatorComparison.Emission;
import com.example.reactivecommerce.lab.OperatorComparison.Strategy;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Transformation operators.
 *
 * <ul>
 *   <li><b>map</b>: synchronous 1:1 transform. Never return a Mono/Flux from map: that yields a
 *       nested {@code Flux<Mono<T>>} whose inner publishers nobody subscribes to.</li>
 *   <li><b>flatMap</b>: async 1:N; inner publishers run <i>concurrently</i> (default 256) and
 *       results interleave in completion order. Default choice when order does not matter. Bound
 *       it with {@code flatMap(f, concurrency)} to protect downstream systems.</li>
 *   <li><b>flatMapSequential</b>: concurrent like flatMap, but results come out in source order
 *       (faster results are buffered).</li>
 *   <li><b>concatMap</b>: one inner at a time, in order. Use when order or rate matters
 *       (per-aggregate updates, strict sequencing); the cost is latency.</li>
 *   <li><b>switchMap</b>: a new source element cancels the previous inner. Use for "only the
 *       latest matters" (type-ahead search, latest price).</li>
 *   <li><b>handle</b>: map + filter (+ error) in one synchronous step, via a SynchronousSink.</li>
 *   <li><b>cast</b>: type-narrowing for a Flux of a supertype.</li>
 * </ul>
 */
class TransformationOperatorsTest {

    private static final Duration ENOUGH = Duration.ofSeconds(2);

    @Test
    void mapIsSynchronousOneToOne() {
        StepVerifier.create(Flux.just("a", "b").map(String::toUpperCase)).expectNext("A", "B").verifyComplete();
    }

    @Test
    void mapReturningAPublisherIsTheNestedPublisherAntiPattern() {
        Flux<Mono<Integer>> nested = Flux.just(1, 2).map(Mono::just); // emits Mono objects, not values
        StepVerifier.create(nested).expectNextCount(2).verifyComplete();
        StepVerifier.create(Flux.just(1, 2).flatMap(Mono::just)).expectNext(1, 2).verifyComplete(); // correct
    }

    @Test
    void flatMapEmitsInCompletionOrder() {
        StepVerifier.withVirtualTime(() -> OperatorComparison.run(Strategy.FLAT_MAP))
                .thenAwait(ENOUGH)
                .expectNext(new Emission("item-2", 250), new Emission("item-1", 400),
                        new Emission("item-3", 600), new Emission("item-4", 650))
                .verifyComplete();
    }

    @Test
    void flatMapSequentialIsConcurrentButPreservesSourceOrder() {
        StepVerifier.withVirtualTime(() -> OperatorComparison.run(Strategy.FLAT_MAP_SEQUENTIAL))
                .thenAwait(ENOUGH)
                .expectNext(new Emission("item-1", 400), new Emission("item-2", 400), // item-2 waited in a buffer
                        new Emission("item-3", 600), new Emission("item-4", 650))
                .verifyComplete();
    }

    @Test
    void concatMapRunsOneAtATime() {
        StepVerifier.withVirtualTime(() -> OperatorComparison.run(Strategy.CONCAT_MAP))
                .thenAwait(ENOUGH)
                .expectNext(new Emission("item-1", 400), new Emission("item-2", 500),
                        new Emission("item-3", 800), new Emission("item-4", 1000)) // slowest: latencies add up
                .verifyComplete();
    }

    @Test
    void switchMapCancelsTheStaleInnerPublisher() {
        StepVerifier.withVirtualTime(() -> OperatorComparison.run(Strategy.SWITCH_MAP))
                .thenAwait(ENOUGH)
                .expectNext(new Emission("item-2", 250), new Emission("item-4", 650)) // 1 and 3 were superseded
                .verifyComplete();
    }

    @Test
    void handleCombinesMapAndFilter() {
        Flux<Integer> quantities = Flux.just("3", "abc", "-1", "7")
                .handle((raw, sink) -> {
                    try {
                        int q = Integer.parseInt(raw);
                        if (q > 0) {
                            sink.next(q); // 0 or 1 emission per element
                        }
                    } catch (NumberFormatException ignored) {
                        // skip malformed input
                    }
                });
        StepVerifier.create(quantities).expectNext(3, 7).verifyComplete();
    }

    @Test
    void castNarrowsTheElementType() {
        Flux<Object> mixed = Flux.just("a", "b");
        StepVerifier.create(mixed.cast(String.class).map(String::length)).expectNext(1, 1).verifyComplete();
        StepVerifier.create(Flux.<Object>just(1).cast(String.class)).expectError(ClassCastException.class).verify();
    }
}
