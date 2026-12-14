package com.examples.concurrency.lab01;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(10)
class Lab01ThreadsTest {

    @Test
    void workerProcessesItemsAndStopsOnInterrupt() throws Exception {
        var inbox = new LinkedBlockingQueue<String>();
        var worker = new QueueWorker(inbox);
        AtomicReference<Throwable> crash = new AtomicReference<>();
        Thread t = QueueWorker.start(worker, (th, e) -> crash.set(e));

        inbox.put("a");
        inbox.put("b");
        while (worker.processed().size() < 2) {
            Thread.onSpinWait();
        }
        t.interrupt();
        t.join(2_000);

        assertThat(t.isAlive()).isFalse();
        assertThat(t.getState()).isEqualTo(Thread.State.TERMINATED);
        assertThat(worker.processed()).containsExactly("A", "B");
        assertThat(crash.get()).isNull();
    }

    @Test
    void uncaughtExceptionReachesHandler() throws Exception {
        AtomicReference<Throwable> crash = new AtomicReference<>();
        Thread boom = Thread.ofPlatform().uncaughtExceptionHandler((th, e) -> crash.set(e))
                .start(() -> { throw new IllegalStateException("boom"); });
        boom.join();
        assertThat(crash.get()).hasMessage("boom");
    }

    @Test
    void observesNewWaitingBlockedTerminated() throws Exception {
        Thread fresh = Thread.ofPlatform().unstarted(() -> { });
        assertThat(fresh.getState()).isEqualTo(Thread.State.NEW);

        CountDownLatch release = new CountDownLatch(1);
        Thread waiter = ThreadStates.waitingOn(release);
        ThreadStates.awaitState(waiter, Thread.State.WAITING, 2_000);

        Object monitor = new Object();
        Thread blocked;
        synchronized (monitor) {
            blocked = ThreadStates.blockedOn(monitor);
            ThreadStates.awaitState(blocked, Thread.State.BLOCKED, 2_000);
        }
        release.countDown();
        waiter.join();
        blocked.join();
        assertThat(waiter.getState()).isEqualTo(Thread.State.TERMINATED);
    }

    @Test
    void sleepingThreadWakesWithInterruptedExceptionAndFlagCleared() throws Exception {
        AtomicReference<Boolean> flagAfterCatch = new AtomicReference<>();
        Thread sleeper = Thread.ofPlatform().start(() -> {
            try {
                Thread.sleep(60_000);
            } catch (InterruptedException e) {
                flagAfterCatch.set(Thread.currentThread().isInterrupted());
            }
        });
        ThreadStates.awaitState(sleeper, Thread.State.TIMED_WAITING, 2_000);
        sleeper.interrupt();
        sleeper.join();
        // throwing InterruptedException clears the flag: that is why handlers must restore it
        assertThat(flagAfterCatch.get()).isFalse();
    }
}
