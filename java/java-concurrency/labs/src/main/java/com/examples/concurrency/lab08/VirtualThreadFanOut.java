package com.examples.concurrency.lab08;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

/**
 * Lab 08: one virtual thread per task, with a Semaphore protecting the scarce dependency.
 *
 * <p>Virtual threads make <em>waiting</em> cheap, so thousands of tasks are fine. They do not
 * make the database bigger: without the semaphore, 10,000 virtual threads would all hit a
 * 10-connection pool at once and time out there instead.
 */
public final class VirtualThreadFanOut {

    private final InventoryClient client;
    private final Semaphore dbPermits;

    public VirtualThreadFanOut(InventoryClient client, int maxConcurrentDbCalls) {
        this.client = client;
        this.dbPermits = new Semaphore(maxConcurrentDbCalls);
    }

    public int totalStock(List<String> skus) throws InterruptedException, ExecutionException {
        // try-with-resources: close() waits for every task, so no work outlives this method
        try (ExecutorService vts = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Integer>> futures = skus.stream()
                    .map(sku -> vts.submit(() -> limited(sku)))
                    .toList();
            int total = 0;
            for (Future<Integer> f : futures) {
                total += f.get();
            }
            return total;
        }
    }

    private int limited(String sku) throws InterruptedException {
        dbPermits.acquire();
        try {
            return client.stockFor(sku);
        } finally {
            dbPermits.release();
        }
    }
}
