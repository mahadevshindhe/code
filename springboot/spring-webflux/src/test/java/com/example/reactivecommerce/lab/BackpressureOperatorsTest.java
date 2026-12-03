package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscription;

import reactor.core.Exceptions;
import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.test.StepVerifier;

/**
 * Backpressure: what happens when a producer is faster than its consumer.
 *
 * <p>A demand-aware source (database rows, {@code Flux.range}, Reactor Netty) simply slows down.
 * These operators matter for <i>push</i> sources that ignore demand (UI events, market data,
 * message listeners); {@link #pushProducer} simulates one.
 * <ul>
 *   <li><b>limitRate(n)</b>: requests upstream in batches of n, refilling at 75%. Smooths
 *       request(Long.MAX_VALUE) into bounded prefetch.</li>
 *   <li><b>onBackpressureBuffer(max)</b>: absorbs bursts up to max, then errors. Never use it
 *       unbounded on an infinite source.</li>
 *   <li><b>onBackpressureDrop</b>: discards what cannot be delivered (metrics samples, telemetry).</li>
 *   <li><b>onBackpressureLatest</b>: keeps only the newest value (prices, positions, status).</li>
 * </ul>
 */
class BackpressureOperatorsTest {

    @Test
    void limitRateBoundsUpstreamRequests() {
        List<Long> requests = new CopyOnWriteArrayList<>();
        Flux<Integer> flux = Flux.range(1, 100)
                .doOnRequest(requests::add)
                .limitRate(10);

        StepVerifier.create(flux).expectNextCount(100).verifyComplete(); // downstream requested "unbounded"

        assertThat(requests.getFirst()).isEqualTo(10);
        assertThat(requests).allSatisfy(n -> assertThat(n).isLessThanOrEqualTo(10)).hasSizeGreaterThan(10);
    }

    @Test
    void boundedBufferOverflowsButStillDeliversWhatItBuffered() {
        RecordingSubscriber consumer = new RecordingSubscriber(0);
        pushProducer(100).onBackpressureBuffer(10).subscribe(consumer); // the burst happens right here

        assertThat(consumer.received).isEmpty();
        assertThat(consumer.error).isNull(); // overflowed, but the error is queued behind the buffer

        consumer.request(10);
        assertThat(consumer.received).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(Exceptions.isOverflow(consumer.error)).isTrue();
    }

    @Test
    void boundedBufferAbsorbsABurstThatFits() {
        StepVerifier.create(pushProducer(8).onBackpressureBuffer(10), 0)
                .expectSubscription()
                .thenRequest(8)
                .expectNextCount(8)
                .verifyComplete();
    }

    @Test
    void dropDiscardsWhatTheConsumerDidNotRequest() {
        List<Integer> dropped = new CopyOnWriteArrayList<>();
        StepVerifier.create(pushProducer(100).onBackpressureDrop(dropped::add), 5)
                .expectNext(1, 2, 3, 4, 5)
                .verifyComplete();
        assertThat(dropped).hasSize(95).startsWith(6);
    }

    @Test
    void latestKeepsOnlyTheNewestValue() {
        RecordingSubscriber consumer = new RecordingSubscriber(1);
        pushProducer(100).onBackpressureLatest().subscribe(consumer);
        assertThat(consumer.received).containsExactly(1);

        consumer.request(1);
        assertThat(consumer.received).containsExactly(1, 100); // 2..99 were overwritten
        assertThat(consumer.completed).isTrue();
    }

    /** Emits {@code count} values immediately on subscribe, ignoring downstream demand. */
    private static Flux<Integer> pushProducer(int count) {
        return Flux.create(sink -> {
            for (int i = 1; i <= count; i++) {
                sink.next(i);
            }
            sink.complete();
        }, FluxSink.OverflowStrategy.IGNORE);
    }

    /**
     * A consumer whose demand the test controls step by step. StepVerifier's {@code thenRequest}
     * runs inside the preceding onNext, i.e. while the burst is still being pushed, which would
     * hide the behaviour these tests demonstrate.
     */
    static final class RecordingSubscriber extends BaseSubscriber<Integer> {
        final List<Integer> received = new CopyOnWriteArrayList<>();
        final long initialRequest;
        volatile Throwable error;
        volatile boolean completed;

        RecordingSubscriber(long initialRequest) {
            this.initialRequest = initialRequest;
        }

        @Override
        protected void hookOnSubscribe(Subscription subscription) {
            if (initialRequest > 0) {
                request(initialRequest);
            }
        }

        @Override
        protected void hookOnNext(Integer value) {
            received.add(value);
        }

        @Override
        protected void hookOnError(Throwable throwable) {
            error = throwable;
        }

        @Override
        protected void hookOnComplete() {
            completed = true;
        }
    }
}
