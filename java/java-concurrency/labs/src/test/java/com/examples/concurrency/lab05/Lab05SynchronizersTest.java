package com.examples.concurrency.lab05;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab05SynchronizersTest {

    @Test
    void limiterCapsConcurrencyAndRejectsOverflow() throws Exception {
        ConcurrencyLimiter limiter = new ConcurrencyLimiter(3, 50);
        AtomicInteger active = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        CountDownLatch inside = new CountDownLatch(3);
        CountDownLatch release = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
            for (int i = 0; i < 3; i++) {
                pool.submit(() -> limiter.call(() -> {
                    peak.accumulateAndGet(active.incrementAndGet(), Math::max);
                    inside.countDown();
                    release.await();
                    active.decrementAndGet();
                    return null;
                }));
            }
            inside.await();
            assertThat(limiter.available()).isZero();
            assertThatThrownBy(() -> limiter.call(() -> "late")).isInstanceOf(ConcurrencyLimiter.RejectedException.class);
            release.countDown();
        }
        assertThat(peak.get()).isEqualTo(3);
        assertThat(limiter.available()).isEqualTo(3);
    }

    @Test
    void racyCounterLosesUpdatesAtomicMergeDoesNot() throws Exception {
        WordCounter wc = new WordCounter();
        int threads = 8, per = 20_000;
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < per; i++) {
                        wc.add("ok");
                        wc.addHot("hot");
                        wc.addRacy("racy");
                    }
                    return null;
                });
            }
            start.countDown();
        }
        assertThat(wc.count("ok")).isEqualTo(threads * per);
        assertThat(wc.hotCount("hot")).isEqualTo(threads * per);
        // not asserted strictly (a lucky schedule can be exact), but it almost always loses counts
        System.out.println("racy get-then-put counted " + wc.count("racy") + " of " + threads * per);
        assertThat(wc.count("racy")).isLessThanOrEqualTo(threads * per);
    }

    @Test
    void pipelineProcessesEverythingWithBoundedQueue() throws Exception {
        Pipeline<Integer, Integer> p = new Pipeline<>(4, 8, x -> x * x);
        List<Integer> out = p.run(IntStream.rangeClosed(1, 1_000).boxed().toList());
        assertThat(out).hasSize(1_000).containsExactlyInAnyOrderElementsOf(
                IntStream.rangeClosed(1, 1_000).map(x -> x * x).boxed().toList());
    }

    @Test
    void latchStartsEveryoneAndWaitsForAll() throws Exception {
        assertThat(StartingGate.latchRace(10)).hasSize(10);
    }

    @Test
    void barrierRunsActionOncePerRound() throws Exception {
        assertThat(StartingGate.barrierRounds(4, 3)).containsExactly("round-0", "round-1", "round-2");
    }

    @RepeatedTest(20)
    void phaserAdvancesWhilePartiesLeave() throws Exception {
        assertThat(StartingGate.phaserWithLeavers(4, 3)).isEqualTo(3);
    }
}
