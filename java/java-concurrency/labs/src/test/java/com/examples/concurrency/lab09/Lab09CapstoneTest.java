package com.examples.concurrency.lab09;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab09CapstoneTest {

    @Test
    void hundredConcurrentMissesTriggerOneLoad() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch allAsked = new CountDownLatch(100);
        try (ExecutorService io = Executors.newFixedThreadPool(4);
             ExecutorService callers = Executors.newVirtualThreadPerTaskExecutor()) {
            SingleFlightCache<String, String> cache = new SingleFlightCache<>(k -> {
                loads.incrementAndGet();
                try {
                    allAsked.await();          // hold the load open until every caller has asked
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return k.toUpperCase();
            }, io);

            List<CompletableFuture<String>> results = IntStream.range(0, 100)
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                        CompletableFuture<String> f = cache.get("user:1");
                        allAsked.countDown();
                        return f.join();
                    }, callers))
                    .toList();
            for (var r : results) {
                assertThat(r.get(5, TimeUnit.SECONDS)).isEqualTo("USER:1");
            }
        }
        assertThat(loads.get()).isEqualTo(1);
    }

    @Test
    void failedLoadIsEvictedAndRetried() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        try (ExecutorService io = Executors.newFixedThreadPool(2)) {
            SingleFlightCache<String, Integer> cache = new SingleFlightCache<>(k -> {
                if (attempts.incrementAndGet() == 1) {
                    throw new IllegalStateException("db down");
                }
                return 42;
            }, io);
            assertThatThrownBy(() -> cache.get("k").get(2, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
            assertThat(cache.size()).isZero();
            assertThat(cache.get("k").get(2, TimeUnit.SECONDS)).isEqualTo(42);
        }
    }

    @Test
    void tokenBucketAllowsBurstThenRefills() {
        AtomicLong now = new AtomicLong();
        TokenBucket bucket = new TokenBucket(5, 10, now::get);   // burst 5, 10 tokens/s
        for (int i = 0; i < 5; i++) assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isFalse();
        now.addAndGet(TimeUnit.MILLISECONDS.toNanos(100));         // +1 token
        assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isFalse();
        now.addAndGet(TimeUnit.SECONDS.toNanos(10));               // capped at capacity
        int granted = 0;
        while (bucket.tryAcquire()) granted++;
        assertThat(granted).isEqualTo(5);
    }

    @Test
    void tokenBucketNeverOverGrantsUnderContention() throws Exception {
        AtomicLong now = new AtomicLong();
        TokenBucket bucket = new TokenBucket(1_000, 1, now::get);  // frozen clock: exactly 1,000 tokens
        AtomicInteger granted = new AtomicInteger();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int t = 0; t < 8; t++) {
                pool.submit(() -> { for (int i = 0; i < 500; i++) if (bucket.tryAcquire()) granted.incrementAndGet(); });
            }
        }
        assertThat(granted.get()).isEqualTo(1_000);
    }
}
