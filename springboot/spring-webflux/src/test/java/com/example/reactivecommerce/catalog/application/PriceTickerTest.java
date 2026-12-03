package com.example.reactivecommerce.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscription;

import com.example.reactivecommerce.catalog.domain.PriceChange;
import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/** Backpressure and concurrency of the shared price stream behind the SSE and WebSocket feeds. */
class PriceTickerTest {

    private final PriceTicker ticker = new PriceTicker();

    @Test
    void slowSubscriberMissesValuesButNeverSlowsTheOthersOrThePublisher() {
        List<Integer> fast = new CopyOnWriteArrayList<>();
        List<Integer> slow = new CopyOnWriteArrayList<>();
        ticker.changes().subscribe(c -> fast.add(c.newPrice().amount().intValue()));
        ticker.changes().subscribe(new BaseSubscriber<>() {
            @Override
            protected void hookOnSubscribe(Subscription subscription) {
                request(1); // a client that stopped reading after one message
            }

            @Override
            protected void hookOnNext(PriceChange value) {
                slow.add(value.newPrice().amount().intValue());
            }
        });

        long start = System.nanoTime();
        for (int i = 1; i <= 1_000; i++) {
            ticker.publish(change(i));
        }

        // The publisher (a request thread) was never blocked waiting for the slow client
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
        assertThat(fast).hasSize(1_000);
        assertThat(slow).containsExactly(1); // best effort: dropped for it, not buffered without bound
    }

    @Test
    void concurrentPublishersLoseNothingForASubscriberWithDemand() {
        List<PriceChange> received = new CopyOnWriteArrayList<>();
        ticker.changes().subscribe(received::add);

        Flux.range(1, 4_000)
                .parallel(8).runOn(Schedulers.parallel())
                .doOnNext(i -> ticker.publish(change(i))) // 8 threads emitting at once: FAIL_NON_SERIALIZED is retried
                .sequential()
                .blockLast(Duration.ofSeconds(10)); // test thread only

        assertThat(received).hasSize(4_000);
    }

    @Test
    void lateSubscriberOnlySeesLaterChanges() {
        ticker.publish(change(1)); // nobody listening: dropped, not an error
        List<PriceChange> received = new CopyOnWriteArrayList<>();
        ticker.changes().subscribe(received::add);
        ticker.publish(change(2));
        assertThat(received).extracting(c -> c.newPrice().amount().intValue()).containsExactly(2);
    }

    private static PriceChange change(int amount) {
        return new PriceChange(UUID.randomUUID(), "SKU-" + amount, new Money(BigDecimal.ONE, "EUR"), new Money(BigDecimal.valueOf(amount), "EUR"), Instant.now());
    }
}
