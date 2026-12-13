package com.jdktools.threads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class ThreadFixesTest {

    @Test
    void lockOrderingTransfersFinishAndConserveMoney() {
        var a = new DeadlockDemo.Account(1, 10_000);
        var b = new DeadlockDemo.Account(2, 10_000);
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            Thread t1 = Thread.ofPlatform().start(() -> DeadlockDemo.repeat(true, a, b));
            Thread t2 = Thread.ofPlatform().start(() -> DeadlockDemo.repeat(true, b, a));
            t1.join();
            t2.join();
        });
        assertEquals(20_000, a.balanceCents + b.balanceCents);
    }

    @Test
    void separatePricePoolAvoidsStarvation() {
        long total = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> PoolStarvationDemo.placeOrders(true, 4));
        assertEquals(4_006, total); // 1000+0 + 1000+1 + 1000+2 + 1000+3
    }

    @Test
    void adderCounterCountsEveryIncrement() throws InterruptedException {
        assertEquals(40_000, LockContentionDemo.run(new LockContentionDemo.AdderCounter(), 4, 10_000));
        assertEquals(40_000, LockContentionDemo.run(new LockContentionDemo.SynchronizedCounter(), 4, 10_000));
    }
}
