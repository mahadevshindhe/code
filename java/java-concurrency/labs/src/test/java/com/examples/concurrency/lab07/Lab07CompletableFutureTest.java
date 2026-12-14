package com.examples.concurrency.lab07;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab07CompletableFutureTest {

    private final ExecutorService io = Executors.newFixedThreadPool(8);
    private final CountDownLatch never = new CountDownLatch(1);

    @AfterEach
    void tearDown() throws InterruptedException {
        never.countDown();       // release the "hung" vendor so no work outlives the test
        io.shutdown();
        assertThat(io.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void slowAndFailingVendorsDegradeInsteadOfFailing() throws Exception {
        Map<String, QuoteService> vendors = Map.of(
                "acme", sku -> new BigDecimal("12.50"),
                "globex", sku -> new BigDecimal("9.99"),
                "hung", sku -> { never.await(); return BigDecimal.ONE; },     // cheapest but never answers in time
                "broken", sku -> { throw new IllegalStateException("500"); });
        var agg = new BestPriceAggregator(vendors, io, Duration.ofMillis(200));

        long t0 = System.nanoTime();
        Optional<BestPriceAggregator.Best> best = agg.bestPrice("sku-1").get(2, TimeUnit.SECONDS);
        long tookMs = (System.nanoTime() - t0) / 1_000_000;

        assertThat(best).hasValueSatisfying(b -> {
            assertThat(b.vendor()).isEqualTo("globex");
            assertThat(b.price()).isEqualByComparingTo("9.99");
            assertThat(b.quotesReceived()).isEqualTo(2);
        });
        assertThat(tookMs).isLessThan(1_500);
    }

    @Test
    void allVendorsDownGivesEmpty() throws Exception {
        var agg = new BestPriceAggregator(Map.of("x", sku -> { throw new RuntimeException(); }), io, Duration.ofMillis(100));
        assertThat(agg.bestPrice("s").get(2, TimeUnit.SECONDS)).isEmpty();
    }

    @Test
    void composeCombineAndHandle() throws Exception {
        assertThat(Pipelines.summary(7, io).get(2, TimeUnit.SECONDS)).isEqualTo("user 7: 3 items, 70 points");
        assertThat(Pipelines.summary(-1, io).get(2, TimeUnit.SECONDS)).isEqualTo("unavailable: bad id -1");
    }

    @Test
    void cancelDoesNotInterruptTheRunningTask() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        CompletableFuture<String> cf = CompletableFuture.supplyAsync(() -> {
            started.countDown();
            try {
                finish.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            finished.countDown();
            return "done";
        }, io);
        started.await();
        assertThat(cf.cancel(true)).isTrue();           // the future is cancelled...
        assertThat(cf.isCancelled()).isTrue();
        finish.countDown();
        assertThat(finished.await(2, TimeUnit.SECONDS)).as("...but the work ran to the end").isTrue();
    }
}
