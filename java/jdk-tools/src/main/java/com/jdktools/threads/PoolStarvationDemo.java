package com.jdktools.threads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * PROBLEM: thread-pool starvation (a "self-deadlock" with no lock cycle).
 * An order task runs on a pool of 2 threads, submits a price lookup to the SAME pool and
 * blocks on {@code get()}. With 2 orders in flight both pool threads wait for lookups that
 * sit in the queue with no free thread to run them. The service stops responding.
 * jstack does NOT report a deadlock here, because nobody holds a monitor.
 *
 * DIAGNOSE: {@code jcmd <pid> Thread.print}: every "orders-*" thread is WAITING (parking)
 * in {@code FutureTask.get} called from {@code placeOrder}. All workers waiting on the
 * same pool is the signature of starvation.
 *
 * FIX: never block a pool thread on work queued to the same pool. Give dependent work its
 * own pool (bulkhead), or compose asynchronously ({@code CompletableFuture.thenCompose}).
 *
 * Run: java -cp target/classes com.jdktools.threads.PoolStarvationDemo [fixed]
 */
public class PoolStarvationDemo {

    public static void main(String[] args) throws Exception {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));
        System.out.println("Total: " + placeOrders(fixed, 2));
    }

    static long placeOrders(boolean fixed, int orders) throws InterruptedException, ExecutionException {
        ExecutorService orderPool = Executors.newFixedThreadPool(2, named("orders"));
        ExecutorService pricePool = fixed ? Executors.newFixedThreadPool(2, named("prices")) : orderPool;
        try {
            List<Future<Long>> results = new ArrayList<>();
            for (int i = 0; i < orders; i++) {
                int sku = i;
                results.add(orderPool.submit(() -> placeOrder(pricePool, sku)));
            }
            long total = 0;
            for (Future<Long> f : results) {
                total += f.get();
            }
            return total;
        } finally {
            orderPool.shutdownNow();
            pricePool.shutdownNow();
        }
    }

    static long placeOrder(ExecutorService pricePool, int sku) throws Exception {
        DeadlockDemo.sleep(100); // both orders start before either lookup can run
        Future<Long> price = pricePool.submit(() -> 1_000L + sku);
        return price.get(); // blocks a pool thread on a task queued behind it
    }

    static java.util.concurrent.ThreadFactory named(String prefix) {
        return Thread.ofPlatform().name(prefix + "-", 1).factory();
    }
}
