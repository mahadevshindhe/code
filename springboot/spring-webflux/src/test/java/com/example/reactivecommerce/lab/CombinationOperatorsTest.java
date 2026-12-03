package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Combination operators.
 * <ul>
 *   <li><b>zip / zipWith</b>: wait for one element from each source and combine them. Independent
 *       calls run concurrently, e.g. price + stock + reviews in one response. Pitfall: an empty
 *       source makes the whole zip empty.</li>
 *   <li><b>merge</b>: subscribe to all at once and interleave by arrival time.</li>
 *   <li><b>concat</b>: subscribe to the next source only when the previous one completes, so
 *       order is preserved. It is lazy: the second source is not called if the first fails.</li>
 *   <li><b>combineLatest</b>: re-emit whenever any source emits, using the latest of each (dashboards).</li>
 *   <li><b>when</b>: wait for side effects to complete (Mono&lt;Void&gt;).</li>
 *   <li><b>then / thenReturn / thenMany</b>: ignore elements, continue after completion.</li>
 * </ul>
 */
class CombinationOperatorsTest {

    record ProductView(String sku, int priceCents, int stock) {
    }

    @Test
    void zipRunsIndependentLookupsConcurrently() {
        Mono<Integer> price = Mono.delay(Duration.ofMillis(300)).thenReturn(1999);
        Mono<Integer> stock = Mono.delay(Duration.ofMillis(200)).thenReturn(42);

        StepVerifier.withVirtualTime(() -> Mono.zip(price, stock)
                        .map(t -> new ProductView("SKU-1", t.getT1(), t.getT2())))
                .expectSubscription()
                .thenAwait(Duration.ofMillis(300)) // max(300, 200), not the 500 a sequential flatMap chain would take
                .expectNext(new ProductView("SKU-1", 1999, 42))
                .verifyComplete();
    }

    @Test
    void zipIsEmptyIfAnySourceIsEmpty() {
        StepVerifier.create(Mono.zip(Mono.just(1), Mono.<Integer>empty())).verifyComplete(); // no element!
        // Make "absent" explicit when the combination must still produce a value:
        StepVerifier.create(Mono.just(1).zipWith(Mono.<Integer>empty().defaultIfEmpty(0), Integer::sum))
                .expectNext(1)
                .verifyComplete();
    }

    @Test
    void mergeInterleavesByTimeWhileConcatPreservesOrder() {
        StepVerifier.withVirtualTime(() -> Flux.merge(
                        Flux.just("slow").delayElements(Duration.ofMillis(200)),
                        Flux.just("fast").delayElements(Duration.ofMillis(100))))
                .thenAwait(Duration.ofMillis(200))
                .expectNext("fast", "slow")
                .verifyComplete();

        StepVerifier.withVirtualTime(() -> Flux.concat(
                        Flux.just("slow").delayElements(Duration.ofMillis(200)),
                        Flux.just("fast").delayElements(Duration.ofMillis(100))))
                .thenAwait(Duration.ofMillis(300))
                .expectNext("slow", "fast")
                .verifyComplete();
    }

    @Test
    void concatDoesNotSubscribeToLaterSourcesAfterAnError() {
        List<String> called = new CopyOnWriteArrayList<>();
        Flux<String> flux = Flux.concat(
                Mono.<String>error(new IllegalStateException("primary failed")),
                Mono.fromCallable(() -> {
                    called.add("secondary");
                    return "x";
                }));

        StepVerifier.create(flux).expectError(IllegalStateException.class).verify();
        assertThat(called).isEmpty();
    }

    @Test
    void combineLatestUsesTheLatestValueOfEachSource() {
        StepVerifier.withVirtualTime(() -> Flux.combineLatest(
                        Flux.just(100, 101).delayElements(Duration.ofMillis(100)),  // price at 100, 200 ms
                        Flux.just("USD", "EUR").delayElements(Duration.ofMillis(150)), // currency at 150, 300 ms
                        (price, currency) -> price + currency))
                .thenAwait(Duration.ofMillis(300))
                .expectNext("100USD", "101USD", "101EUR")
                .verifyComplete();
    }

    @Test
    void whenWaitsForSideEffectsThenContinues() {
        List<String> effects = new CopyOnWriteArrayList<>();
        Mono<Void> audit = Mono.fromRunnable(() -> effects.add("audit"));
        Mono<Void> metrics = Mono.fromRunnable(() -> effects.add("metrics"));

        StepVerifier.create(Mono.when(audit, metrics).thenReturn("done")).expectNext("done").verifyComplete();
        assertThat(effects).containsExactlyInAnyOrder("audit", "metrics");
    }

    @Test
    void thenIgnoresElementsButPropagatesErrors() {
        StepVerifier.create(Flux.range(1, 3).then()).verifyComplete();
        StepVerifier.create(Flux.range(1, 3).thenMany(Flux.just("next"))).expectNext("next").verifyComplete();
        StepVerifier.create(Mono.error(new IllegalStateException()).then(Mono.just("never")))
                .expectError(IllegalStateException.class)
                .verify();
    }
}
