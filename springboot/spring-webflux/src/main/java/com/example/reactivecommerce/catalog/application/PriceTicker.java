package com.example.reactivecommerce.catalog.application;

import org.springframework.stereotype.Component;

import com.example.reactivecommerce.catalog.domain.PriceChange;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Hot publisher of price changes for live dashboards (SSE).
 *
 * <p>{@code multicast().directBestEffort()} was chosen on purpose:
 * <ul>
 *   <li><b>multicast</b>: every connected client gets the same events. Late subscribers do not
 *       get history; that is ticker semantics, unlike {@code replay()}.</li>
 *   <li><b>directBestEffort</b>: no buffer. A client that is not requesting (slow network) misses
 *       events, and the others are not held back. {@code onBackpressureBuffer()} would let one
 *       slow client grow memory without bound.</li>
 * </ul>
 * Scope is one JVM instance. Stage 6 publishes the same events through Kafka, so clients on
 * every instance see every change.
 */
@Component
public class PriceTicker {

    private final Sinks.Many<PriceChange> sink = Sinks.many().multicast().directBestEffort();

    public void publish(PriceChange change) {
        // Sinks require serialized emission. Two request threads emitting at once get
        // FAIL_NON_SERIALIZED; retrying (a very short spin) resolves it. No subscribers: silently dropped.
        sink.emitNext(change, (signal, result) -> result == Sinks.EmitResult.FAIL_NON_SERIALIZED);
    }

    public Flux<PriceChange> changes() {
        return sink.asFlux();
    }
}
