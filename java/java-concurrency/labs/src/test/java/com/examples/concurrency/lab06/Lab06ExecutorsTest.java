package com.examples.concurrency.lab06;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab06ExecutorsTest {

    @Test
    void admissionOrderIsCoreThenQueueThenMaxThenReject() throws Exception {
        ThreadPoolExecutor pool = BoundedExecutors.newBoundedPool("orders", 1, 2, 1, new ThreadPoolExecutor.AbortPolicy());
        CountDownLatch release = new CountDownLatch(1);
        Runnable blocker = () -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            pool.execute(blocker);                 // 1st: starts core thread
            pool.execute(blocker);                 // 2nd: queued (core busy)
            assertThat(pool.getPoolSize()).isEqualTo(1);
            assertThat(pool.getQueue()).hasSize(1);
            pool.execute(blocker);                 // 3rd: queue full -> grows to max
            assertThat(pool.getPoolSize()).isEqualTo(2);
            assertThatThrownBy(() -> pool.execute(blocker))   // 4th: saturated -> rejected
                    .isInstanceOf(RejectedExecutionException.class);
        } finally {
            release.countDown();
            assertThat(BoundedExecutors.shutdownGracefully(pool, 5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void callerRunsPolicyPushesBackOnTheSubmitter() throws Exception {
        ThreadPoolExecutor pool = BoundedExecutors.newBoundedPool("cr", 1, 1, 1, new ThreadPoolExecutor.CallerRunsPolicy());
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> ranOn = new AtomicReference<>();
        try {
            pool.execute(() -> { try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
            pool.execute(() -> { });
            pool.execute(() -> ranOn.set(Thread.currentThread().getName()));   // saturated: runs here
            assertThat(ranOn.get()).isEqualTo(Thread.currentThread().getName());
        } finally {
            release.countDown();
            BoundedExecutors.shutdownGracefully(pool, 5, TimeUnit.SECONDS);
        }
    }

    @Test
    void threadsAreNamedForDiagnostics() throws Exception {
        ThreadPoolExecutor pool = BoundedExecutors.newBoundedPool("billing", 1, 1, 10, new ThreadPoolExecutor.AbortPolicy());
        try {
            assertThat(pool.submit(() -> Thread.currentThread().getName()).get()).isEqualTo("billing-1");
        } finally {
            BoundedExecutors.shutdownGracefully(pool, 5, TimeUnit.SECONDS);
        }
    }

    @Test
    void submitSwallowsExceptionsUntilGetIsCalled() throws Exception {
        ThreadPoolExecutor pool = BoundedExecutors.newBoundedPool("err", 1, 1, 10, new ThreadPoolExecutor.AbortPolicy());
        try {
            Future<?> f = pool.submit(() -> { throw new IllegalStateException("lost unless you call get()"); });
            assertThatThrownBy(f::get).isInstanceOf(ExecutionException.class).hasCauseInstanceOf(IllegalStateException.class);
        } finally {
            BoundedExecutors.shutdownGracefully(pool, 5, TimeUnit.SECONDS);
        }
    }

    @Test
    void shutdownNowInterruptsStuckWork() {
        ThreadPoolExecutor pool = BoundedExecutors.newBoundedPool("stuck", 1, 1, 10, new ThreadPoolExecutor.AbortPolicy());
        pool.execute(() -> { try { Thread.sleep(60_000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
        // first phase times out, second phase interrupts the sleeper, which then exits
        assertThat(BoundedExecutors.shutdownGracefully(pool, 200, TimeUnit.MILLISECONDS)).isTrue();
    }

    @Test
    void forkJoinSumMatchesSequential() {
        long[] data = LongStream.rangeClosed(1, 2_000_000).toArray();
        try (ForkJoinPool pool = new ForkJoinPool(4)) {
            assertThat(ParallelSum.sum(data, pool)).isEqualTo(2_000_000L * 2_000_001L / 2);
        }
    }

    @Test
    void completionServiceReturnsFastestFirst() throws Exception {
        ThreadPoolExecutor pool = BoundedExecutors.newBoundedPool("ecs", 3, 3, 10, new ThreadPoolExecutor.AbortPolicy());
        try {
            List<Callable<String>> tasks = List.of(
                    () -> { Thread.sleep(300); return "slow"; },
                    () -> { Thread.sleep(150); return "medium"; },
                    () -> "fast");
            assertThat(FirstResult.inCompletionOrder(pool, tasks)).containsExactly("fast", "medium", "slow");
        } finally {
            BoundedExecutors.shutdownGracefully(pool, 5, TimeUnit.SECONDS);
        }
    }
}
