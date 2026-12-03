package com.example.reactivecommerce.lab;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * One scenario run through the four "map to a publisher" operators, so their differences show
 * up in the output rather than in prose.
 *
 * <p>Scenario: four product ids arrive at t = 0, 150, 300, 450 ms (a user typing, or messages
 * arriving). Each needs a remote price lookup with latency 400, 100, 300, 200 ms.
 *
 * <pre>
 * operator            emits (item@ms)                                      why
 * flatMap             item-2@250 item-1@400 item-3@600 item-4@650          eager, concurrent, completion order
 * flatMapSequential   item-1@400 item-2@400 item-3@600 item-4@650          eager, concurrent, source order (buffers)
 * concatMap           item-1@400 item-2@500 item-3@800 item-4@1000         one at a time, source order
 * switchMap           item-2@250 item-4@650                                a new item cancels the in-flight lookup
 * </pre>
 *
 * Every timing uses Reactor's parallel-scheduler clock, so tests replay it exactly in virtual time.
 */
public final class OperatorComparison {

    public enum Strategy { FLAT_MAP, FLAT_MAP_SEQUENTIAL, CONCAT_MAP, SWITCH_MAP }

    /** An item and the milliseconds since subscription at which it was emitted. */
    public record Emission(String item, long atMillis) {
    }

    static final Duration SOURCE_INTERVAL = Duration.ofMillis(150);
    static final List<Duration> LOOKUP_LATENCY = List.of(
            Duration.ofMillis(400), Duration.ofMillis(100), Duration.ofMillis(300), Duration.ofMillis(200));

    private OperatorComparison() {
    }

    public static Flux<Emission> run(Strategy strategy) {
        Flux<Integer> productIds = Flux.interval(Duration.ZERO, SOURCE_INTERVAL)
                .take(LOOKUP_LATENCY.size())
                // interval is a push source: it cannot wait for demand. concatMap requests one element
                // at a time, so without this buffer the second tick fails with OverflowException.
                // The same applies to concatMap over any push source (sinks, listeners).
                .onBackpressureBuffer(LOOKUP_LATENCY.size())
                .map(i -> i.intValue() + 1);
        Function<Integer, Mono<String>> priceLookup = id ->
                Mono.delay(LOOKUP_LATENCY.get(id - 1)).thenReturn("item-" + id);

        Flux<String> results = switch (strategy) {
            case FLAT_MAP -> productIds.flatMap(priceLookup);
            case FLAT_MAP_SEQUENTIAL -> productIds.flatMapSequential(priceLookup);
            case CONCAT_MAP -> productIds.concatMap(priceLookup);
            case SWITCH_MAP -> productIds.switchMap(priceLookup::apply); // its signature lacks "? extends Publisher"
        };
        return results.timed().map(t -> new Emission(t.get(), t.elapsedSinceSubscription().toMillis()));
    }
}
