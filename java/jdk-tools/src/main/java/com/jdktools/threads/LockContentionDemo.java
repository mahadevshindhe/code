package com.jdktools.threads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;

/**
 * PROBLEM: lock contention. 8 worker threads record a metric through one
 * {@code synchronized} method. Throughput does not scale with cores; CPU looks low and
 * latency high because threads queue on a single monitor.
 *
 * DIAGNOSE:
 * <ul>
 *   <li>Thread dump: many threads {@code BLOCKED (on object monitor)} "waiting to lock
 *       &lt;0x...&gt;" with the same address, one thread "locked &lt;0x...&gt;".</li>
 *   <li>JFR: {@code jfr view contention-by-site rec.jfr} ranks the hottest monitors
 *       (event {@code jdk.JavaMonitorEnter}).</li>
 * </ul>
 *
 * FIX: remove the shared lock. {@link LongAdder} stripes the counter per CPU.
 *
 * Run: java -cp target/classes com.jdktools.threads.LockContentionDemo [fixed]
 */
public class LockContentionDemo {

    interface Counter {
        void increment();
        long sum();
    }

    static final class SynchronizedCounter implements Counter {
        private long value;

        @Override
        public synchronized void increment() {
            value++;
            Thread.onSpinWait(); // stands in for real work done while holding the lock
        }

        @Override
        public synchronized long sum() {
            return value;
        }
    }

    static final class AdderCounter implements Counter {
        private final LongAdder adder = new LongAdder();

        @Override
        public void increment() {
            adder.increment();
            Thread.onSpinWait();
        }

        @Override
        public long sum() {
            return adder.sum();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));
        long perThread = args.length > 1 ? Long.parseLong(args[1]) : 20_000_000L;
        long start = System.nanoTime();
        long total = run(fixed ? new AdderCounter() : new SynchronizedCounter(), 8, perThread);
        System.out.printf("count=%d in %d ms%n", total, (System.nanoTime() - start) / 1_000_000);
    }

    static long run(Counter counter, int threads, long perThread) throws InterruptedException {
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            workers.add(Thread.ofPlatform().name("metrics-worker-" + i).start(() -> {
                for (long n = 0; n < perThread; n++) {
                    counter.increment();
                }
            }));
        }
        for (Thread t : workers) {
            t.join();
        }
        return counter.sum();
    }
}
