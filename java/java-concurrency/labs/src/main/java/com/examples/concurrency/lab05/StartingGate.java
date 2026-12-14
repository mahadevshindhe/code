package com.examples.concurrency.lab05;

import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Phaser;

/** Lab 05: the three "wait for each other" synchronizers side by side. */
public final class StartingGate {

    private StartingGate() {
    }

    /** CountDownLatch: one-shot. All workers start together; caller waits for all to finish. */
    public static List<String> latchRace(int workers) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(workers);
        List<String> log = new CopyOnWriteArrayList<>();
        for (int i = 0; i < workers; i++) {
            int id = i;
            Thread.ofPlatform().start(() -> {
                try {
                    start.await();
                    log.add("worker-" + id);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    finished.countDown();
                }
            });
        }
        start.countDown();
        finished.await();
        return log;
    }

    /** CyclicBarrier: reusable. Each of {@code rounds} rounds ends with a barrier action. */
    public static List<String> barrierRounds(int parties, int rounds) throws InterruptedException {
        List<String> log = new CopyOnWriteArrayList<>();
        int[] round = {0};  // touched only by the barrier action, which runs once per trip
        CyclicBarrier barrier = new CyclicBarrier(parties, () -> log.add("round-" + round[0]++));
        Thread[] threads = new Thread[parties];
        for (int p = 0; p < parties; p++) {
            threads[p] = Thread.ofPlatform().start(() -> {
                try {
                    for (int r = 0; r < rounds; r++) {
                        barrier.await();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (BrokenBarrierException e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        for (Thread t : threads) {
            t.join();
        }
        return log;
    }

    /** Phaser: parties can register and deregister between phases. Returns the final phase number. */
    public static int phaserWithLeavers(int parties, int phases) throws InterruptedException {
        Phaser phaser = new Phaser(1);   // register the coordinator
        for (int p = 0; p < parties; p++) {
            phaser.register();
            int leaveAfter = p + 1;        // worker p leaves after p+1 phases
            Thread.ofPlatform().start(() -> {
                for (int i = 0; i < Math.min(leaveAfter, phases); i++) {
                    phaser.arriveAndAwaitAdvance();
                }
                phaser.arriveAndDeregister();
            });
        }
        for (int i = 0; i < phases; i++) {
            phaser.arriveAndAwaitAdvance();
        }
        return phaser.arriveAndDeregister();
    }
}
