package com.example.shop;

import com.example.shop.domain.OutOfStockException;
import com.example.shop.domain.Product;
import com.example.shop.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.List;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;

/** Topics 45, 100, 101: optimistic (@Version), pessimistic (FOR UPDATE) and atomic updates under contention. */
class LockingStrategiesTest extends AbstractMySqlIT {

    @Autowired InventoryService inventory;

    @Test
    void optimisticLockingDetectsTheLostUpdate() throws Exception {
        long id = newProduct("OPT", "1.00", 10).getId();
        CountDownLatch loaded = new CountDownLatch(1);
        CountDownLatch otherCommitted = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<?> slowWriter = pool.submit(() -> tx.executeWithoutResult(s -> {
                Product p = products.findById(id).orElseThrow();   // reads version 0
                loaded.countDown();
                IsolationLevelTest.await(otherCommitted);
                p.removeStock(1);                                  // UPDATE ... WHERE id = ? AND version = 0 -> 0 rows
            }));
            loaded.await();
            inventory.reserveOptimistic(id, 2);                    // commits version 1
            otherCommitted.countDown();
            assertThatThrownBy(() -> slowWriter.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ObjectOptimisticLockingFailureException.class);
        }
        assertThat(stockOf(id)).isEqualTo(8);                      // the stale write did not overwrite
    }

    @Test
    void optimisticRetryEventuallyAppliesEveryReservation() throws Exception {
        long id = newProduct("OPT-RETRY", "1.00", 100).getId();
        List<Integer> attempts = runInParallel(20, () -> inventory.reserveOptimisticWithRetry(id, 1, 30));
        System.out.println("attempts per caller: " + attempts);
        assertThat(stockOf(id)).isEqualTo(80);
        assertThat(attempts).anyMatch(a -> a > 1);                 // contention forced retries
    }

    @Test
    void pessimisticLockingNeverOversells() throws Exception {
        long id = newProduct("PESS", "1.00", 10).getId();
        List<Boolean> results = runInParallel(30, () -> {
            try {
                inventory.reservePessimistic(id, 1);
                return true;
            } catch (OutOfStockException e) {
                return false;
            }
        });
        assertThat(results).filteredOn(ok -> ok).hasSize(10);
        assertThat(stockOf(id)).isZero();
    }

    @Test
    void atomicConditionalUpdateNeedsNoLockAtAll() throws Exception {
        long id = newProduct("ATOMIC", "1.00", 10).getId();
        List<Boolean> results = runInParallel(30, () -> inventory.reserveAtomic(id, 1));
        assertThat(results).filteredOn(ok -> ok).hasSize(10);
        assertThat(stockOf(id)).isZero();
    }

    @Test
    void lockWaitTimesOutWhenAnotherTransactionHoldsTheRow() throws Exception {
        long id = newProduct("TIMEOUT", "1.00", 10).getId();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            pool.submit(() -> tx.executeWithoutResult(s -> {
                jdbc.queryForObject("SELECT stock FROM product WHERE id = ? FOR UPDATE", Integer.class, id);
                locked.countDown();
                IsolationLevelTest.await(release);
            }));
            locked.await();
            long t0 = System.nanoTime();
            assertThatThrownBy(() -> inventory.reservePessimistic(id, 1))
                    .isInstanceOf(PessimisticLockingFailureException.class);
            long waitedMs = (System.nanoTime() - t0) / 1_000_000;
            System.out.println("waited for the lock: " + waitedMs + " ms");
            // ~5000 ms = the container's innodb_lock_wait_timeout, not the 3000 ms query hint (ignored on MySQL)
            assertThat(waitedMs).isBetween(4_500L, 6_500L);
            release.countDown();
        }
    }

    static <T> List<T> runInParallel(int callers, Callable<T> task) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(callers)) {
            List<Future<T>> futures = IntStream.range(0, callers).mapToObj(i -> pool.submit(task)).toList();
            return futures.stream().map(f -> {
                try { return f.get(60, TimeUnit.SECONDS); } catch (Exception e) { throw new IllegalStateException(e); }
            }).toList();
        }
    }
}
