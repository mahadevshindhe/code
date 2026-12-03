package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Filtering operators.
 * <ul>
 *   <li><b>filter</b>: synchronous predicate.</li>
 *   <li><b>filterWhen</b>: asynchronous predicate (a lookup per element). It runs the lookups one
 *       by one; for high volume, prefer a batch query followed by a synchronous filter.</li>
 *   <li><b>distinct</b>: remembers every key it has seen, so memory grows with cardinality.
 *       Avoid on unbounded streams (use distinctUntilChanged or a bounded window).</li>
 *   <li><b>take(n)</b>: cancels upstream after n elements, and also caps upstream demand at n.</li>
 *   <li><b>skip(n)</b>, <b>next()</b>: Flux to its first element as a Mono, cancelling the rest.</li>
 * </ul>
 */
class FilteringOperatorsTest {

    @Test
    void filter() {
        StepVerifier.create(Flux.range(1, 6).filter(i -> i % 2 == 0)).expectNext(2, 4, 6).verifyComplete();
    }

    @Test
    void filterWhenUsesAnAsyncPredicate() {
        Set<String> inStock = Set.of("SKU-1", "SKU-3");
        Flux<String> available = Flux.just("SKU-1", "SKU-2", "SKU-3")
                .filterWhen(sku -> Mono.just(inStock.contains(sku))); // stands in for an inventory lookup
        StepVerifier.create(available).expectNext("SKU-1", "SKU-3").verifyComplete();
    }

    @Test
    void distinct() {
        StepVerifier.create(Flux.just("a", "b", "a", "c", "b").distinct()).expectNext("a", "b", "c").verifyComplete();
    }

    @Test
    void takeCancelsUpstreamAndLimitsItsDemand() {
        AtomicLong requested = new AtomicLong();
        Flux<Integer> firstThree = Flux.range(1, 1_000_000)
                .doOnRequest(requested::addAndGet)
                .take(3);

        StepVerifier.create(firstThree).expectNext(1, 2, 3).verifyComplete();
        assertThat(requested).hasValue(3); // the million-element source produced only 3
    }

    @Test
    void skipAndNext() {
        StepVerifier.create(Flux.range(1, 5).skip(3)).expectNext(4, 5).verifyComplete();
        StepVerifier.create(Flux.range(1, 5).next()).expectNext(1).verifyComplete();
    }
}
