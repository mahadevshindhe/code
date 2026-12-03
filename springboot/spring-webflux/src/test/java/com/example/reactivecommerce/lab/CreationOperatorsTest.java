package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.util.function.Tuples;

/**
 * Creation operators: how values, callbacks and legacy APIs enter a reactive pipeline.
 *
 * <table>
 *   <tr><th>Operator</th><th>Use when</th><th>Avoid when</th></tr>
 *   <tr><td>just</td><td>value already computed</td><td>value is expensive or time-dependent (eager!)</td></tr>
 *   <tr><td>justOrEmpty</td><td>nullable/Optional result</td><td>-</td></tr>
 *   <tr><td>fromCallable</td><td>lazy, possibly throwing computation</td><td>it blocks: add subscribeOn(boundedElastic)</td></tr>
 *   <tr><td>fromIterable</td><td>in-memory collection</td><td>huge or I/O-backed collection</td></tr>
 *   <tr><td>defer</td><td>build the publisher per subscriber (retry, time capture)</td><td>-</td></tr>
 *   <tr><td>create</td><td>bridge a multi-value callback/listener API</td><td>a single async result (use Mono.fromFuture)</td></tr>
 *   <tr><td>generate</td><td>synchronous, stateful, demand-driven generation</td><td>async sources</td></tr>
 *   <tr><td>empty / error</td><td>"no result" / failure as a signal</td><td>throwing from inside operators</td></tr>
 *   <tr><td>interval</td><td>periodic ticks (heartbeats, polling)</td><td>slow consumers: it errors when not requested</td></tr>
 * </table>
 */
class CreationOperatorsTest {

    @Test
    void justAndJustOrEmpty() {
        StepVerifier.create(Flux.just("SKU-1", "SKU-2")).expectNext("SKU-1", "SKU-2").verifyComplete();
        StepVerifier.create(Mono.justOrEmpty(Optional.empty())).verifyComplete();
        StepVerifier.create(Mono.justOrEmpty((String) null)).verifyComplete(); // Mono.just(null) would throw NPE
    }

    @Test
    void fromCallableTurnsExceptionsIntoErrorSignals() {
        Mono<Integer> parse = Mono.fromCallable(() -> Integer.parseInt("not-a-number"));
        StepVerifier.create(parse).expectError(NumberFormatException.class).verify();
    }

    @Test
    void fromIterable() {
        StepVerifier.create(Flux.fromIterable(List.of(1, 2, 3)).reduce(Integer::sum)).expectNext(6).verifyComplete();
    }

    @Test
    void createBridgesListenerApisAndUnregistersOnCancel() {
        LegacyPriceFeed feed = new LegacyPriceFeed();
        Flux<String> prices = Flux.create(sink -> {
            Consumer<String> listener = sink::next;
            feed.register(listener);
            sink.onDispose(() -> feed.unregister(listener)); // cleanup on cancel, error or complete
        });

        StepVerifier.create(prices)
                .then(() -> feed.publish("A:100"))
                .expectNext("A:100")
                .then(() -> feed.publish("A:101"))
                .expectNext("A:101")
                .thenCancel()
                .verify();

        assertThat(feed.listeners).isEmpty(); // no leaked listener
    }

    @Test
    void generateProducesStatefulValuesOnDemand() {
        // Fibonacci; the state is the (previous, current) pair. Generation stops at the demanded count.
        Flux<Long> fibonacci = Flux.generate(
                () -> Tuples.of(0L, 1L),
                (state, sink) -> {
                    sink.next(state.getT1());
                    return Tuples.of(state.getT2(), state.getT1() + state.getT2());
                });

        StepVerifier.create(fibonacci.take(7)).expectNext(0L, 1L, 1L, 2L, 3L, 5L, 8L).verifyComplete();
    }

    @Test
    void emptyAndError() {
        StepVerifier.create(Mono.empty()).verifyComplete();
        // The Supplier form builds the exception lazily: no cost unless this branch is subscribed
        StepVerifier.create(Mono.error(() -> new IllegalStateException("x"))).expectError(IllegalStateException.class).verify();
    }

    @Test
    void intervalInVirtualTime() {
        StepVerifier.withVirtualTime(() -> Flux.interval(Duration.ofMinutes(1)).take(3))
                .expectSubscription()
                .expectNoEvent(Duration.ofMinutes(1))
                .expectNext(0L)
                .thenAwait(Duration.ofMinutes(2))
                .expectNext(1L, 2L)
                .verifyComplete(); // three minutes "pass" instantly
    }

    /** Stand-in for a callback-style SDK (a market-data client, a JMS listener...). */
    static final class LegacyPriceFeed {
        final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();

        void register(Consumer<String> listener) {
            listeners.add(listener);
        }

        void unregister(Consumer<String> listener) {
            listeners.remove(listener);
        }

        void publish(String price) {
            listeners.forEach(l -> l.accept(price));
        }
    }
}
