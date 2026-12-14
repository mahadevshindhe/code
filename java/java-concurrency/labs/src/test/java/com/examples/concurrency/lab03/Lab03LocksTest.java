package com.examples.concurrency.lab03;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab03LocksTest {

    private final TransferService service = new TransferService();

    @Test
    void naiveOppositeTransfersDeadlockAndAreDetected() throws Exception {
        Account a = new Account(1, 100);
        Account b = new Account(2, 100);
        CountDownLatch bothHoldFirstLock = new CountDownLatch(2);

        // Force the bad interleaving deterministically: each thread takes its first lock, then waits.
        Thread t1 = Thread.ofPlatform().name("t1").start(() -> lockBothWithPause(a, b, bothHoldFirstLock));
        Thread t2 = Thread.ofPlatform().name("t2").start(() -> lockBothWithPause(b, a, bothHoldFirstLock));

        List<String> deadlocked = List.of();
        for (int i = 0; i < 200 && deadlocked.isEmpty(); i++) {
            Thread.sleep(10);
            deadlocked = DeadlockDetector.deadlockedThreadNames();
        }
        assertThat(deadlocked).contains("t1", "t2");
        // lockInterruptibly() is the escape hatch: a thread stuck in synchronized could not be rescued
        t1.interrupt();
        t1.join(2_000);
        t2.join(2_000);
        assertThat(t1.isAlive() || t2.isAlive()).isFalse();
    }

    private static void lockBothWithPause(Account first, Account second, CountDownLatch gate) {
        first.lock().lock();
        try {
            gate.countDown();
            gate.await();
            second.lock().lockInterruptibly();   // waits forever unless interrupted
            second.lock().unlock();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            first.lock().unlock();
        }
    }

    @Test
    void orderedTransfersNeverDeadlockAndConserveMoney() throws Exception {
        Account a = new Account(1, 10_000);
        Account b = new Account(2, 10_000);
        int threads = 8, rounds = 2_000;
        CyclicBarrier start = new CyclicBarrier(threads);
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            boolean aToB = i % 2 == 0;
            ts.add(Thread.ofPlatform().start(() -> {
                try {
                    start.await();
                    for (int r = 0; r < rounds; r++) {
                        if (aToB) service.transfer(a, b, 1); else service.transfer(b, a, 1);
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }
        for (Thread t : ts) t.join();
        assertThat(a.balance() + b.balance()).isEqualTo(20_000);
        assertThat(a.balance()).isEqualTo(10_000);
    }

    @Test
    void tryTransferGivesUpWhenLockIsHeld() throws Exception {
        Account a = new Account(1, 100);
        Account b = new Account(2, 100);
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofPlatform().start(() -> {
            b.lock().lock();
            try {
                held.countDown();
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                b.lock().unlock();
            }
        });
        held.await();
        assertThat(service.tryTransfer(a, b, 10, 100, TimeUnit.MILLISECONDS)).isFalse();
        release.countDown();
        holder.join();
        assertThat(service.tryTransfer(a, b, 10, 1, TimeUnit.SECONDS)).isTrue();
        assertThat(b.balance()).isEqualTo(110);
    }

    @Test
    void boundedBufferBlocksProducerWhenFull() throws Exception {
        BoundedBuffer<Integer> buf = new BoundedBuffer<>(2);
        buf.put(1);
        buf.put(2);
        Thread producer = Thread.ofPlatform().start(() -> {
            try {
                buf.put(3);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        com.examples.concurrency.lab01.ThreadStates.awaitState(producer, Thread.State.WAITING, 2_000);
        assertThat(buf.take()).isEqualTo(1);
        producer.join(2_000);
        assertThat(buf.size()).isEqualTo(2);
        assertThat(buf.take()).isEqualTo(2);
        assertThat(buf.take()).isEqualTo(3);
    }

    @Test
    void stampedLockReadsAreConsistent() throws Exception {
        Point p = new Point();
        Thread writer = Thread.ofPlatform().start(() -> {
            for (int i = 0; i < 100_000; i++) p.move(1, 1);
        });
        // every consistent (x, y) has x == y, so distance is a multiple of sqrt(2)
        while (writer.isAlive()) {
            double d = p.distanceFromOrigin() / Math.sqrt(2);
            assertThat(Math.abs(d - Math.rint(d))).isLessThan(1e-6);
        }
        assertThat(p.distanceFromOrigin()).isCloseTo(100_000 * Math.sqrt(2), org.assertj.core.data.Offset.offset(1e-6));
    }
}
