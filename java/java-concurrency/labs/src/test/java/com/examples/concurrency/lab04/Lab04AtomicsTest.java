package com.examples.concurrency.lab04;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab04AtomicsTest {

    private static void runConcurrently(int threads, Runnable body) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            Thread.ofPlatform().start(() -> {
                try {
                    start.await();
                    body.run();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        done.await();
    }

    @Test
    void casCounterLosesNoIncrements() throws Exception {
        CasCounter c = new CasCounter();
        runConcurrently(8, () -> { for (int i = 0; i < 50_000; i++) c.incrementAndGet(); });
        assertThat(c.get()).isEqualTo(400_000);
        System.out.println("CAS retries under contention: " + c.retries());
    }

    @Test
    void treiberStackNeitherLosesNorDuplicates() throws Exception {
        TreiberStack<Integer> stack = new TreiberStack<>();
        int threads = 8, per = 10_000;
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        runConcurrently(threads, () -> { for (int i = 0; i < per; i++) stack.push(next.getAndIncrement()); });

        Set<Integer> popped = ConcurrentHashMap.newKeySet();
        runConcurrently(threads, () -> {
            Integer v;
            while ((v = stack.pop()) != null) {
                assertThat(popped.add(v)).as("duplicate pop " + v).isTrue();
            }
        });
        assertThat(popped).hasSize(threads * per);
        assertThat(stack.isEmpty()).isTrue();
    }

    @Test
    void adderAggregatesUnderContention() throws Exception {
        RequestStats stats = new RequestStats();
        runConcurrently(8, () -> { for (int i = 1; i <= 1_000; i++) stats.record(i); });
        assertThat(stats.count()).isEqualTo(8_000);
        assertThat(stats.max()).isEqualTo(1_000);
        assertThat(stats.mean()).isEqualTo(500.5);
    }

    @Test
    void stampDetectsAba() {
        VersionedBox<String> box = new VersionedBox<>("A");
        VersionedBox.Snapshot<String> seen = box.read();

        // another thread changes A -> B -> A meanwhile
        box.compareAndSet(box.read(), "B");
        box.compareAndSet(box.read(), "A");

        assertThat(box.read().value()).isEqualTo(seen.value());      // looks unchanged...
        assertThat(box.compareAndSet(seen, "C")).isFalse();           // ...but the stamp knows
    }
}
