package com.example.shop;

import org.junit.jupiter.api.Test;
import org.springframework.dao.PessimisticLockingFailureException;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** Topic 47: opposite lock order -> deadlock (1213); the application must retry the whole transaction. */
class DeadlockRetryTest extends AbstractMySqlIT {

    /** Moves 1 unit of stock from one product row to another, pausing between the two row locks. */
    String transfer(long from, long to, CyclicBarrier bothHoldTheirFirstLock) {
        return tx.execute(s -> {
            jdbc.update("UPDATE product SET stock = stock - 1 WHERE id = ?", from);
            if (bothHoldTheirFirstLock != null) await(bothHoldTheirFirstLock);
            jdbc.update("UPDATE product SET stock = stock + 1 WHERE id = ?", to);
            return "ok";
        });
    }

    @Test
    void oppositeLockOrderDeadlocksAndOneTransactionIsRolledBack() throws Exception {
        long a = newProduct("DL-A", "1.00", 100).getId();
        long b = newProduct("DL-B", "1.00", 100).getId();
        CyclicBarrier barrier = new CyclicBarrier(2);

        List<Object> outcomes = runConcurrently(() -> transfer(a, b, barrier), () -> transfer(b, a, barrier));

        assertThat(outcomes).containsOnlyOnce("ok");
        Object failure = outcomes.stream().filter(o -> o instanceof Throwable).findFirst().orElseThrow();
        assertThat(failure).isInstanceOf(PessimisticLockingFailureException.class);
        assertThat(((SQLException) ((Throwable) failure).getCause()).getErrorCode()).isEqualTo(1213);
        assertThat(stockOf(a) + stockOf(b)).isEqualTo(200);   // the victim's first update was rolled back too
    }

    @Test
    void retryingTheVictimMakesBothTransfersSucceed() throws Exception {
        long a = newProduct("DL-C", "1.00", 100).getId();
        long b = newProduct("DL-D", "1.00", 100).getId();
        CyclicBarrier barrier = new CyclicBarrier(2);

        List<Object> outcomes = runConcurrently(
                () -> withDeadlockRetry(() -> transfer(a, b, barrier)),
                () -> withDeadlockRetry(() -> transfer(b, a, barrier)));

        assertThat(outcomes).containsExactly("ok", "ok");
        assertThat(stockOf(a)).isEqualTo(100);   // -1 +1
        assertThat(stockOf(b)).isEqualTo(100);
    }

    /** Retry the whole transaction on deadlock / lock-wait timeout, with backoff (in production: Spring Retry or Resilience4j). */
    static <T> T withDeadlockRetry(Supplier<T> transaction) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.get();
            } catch (PessimisticLockingFailureException e) {
                if (attempt == 3) throw e;
                try { Thread.sleep(20L * attempt); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            }
        }
    }

    static List<Object> runConcurrently(Callable<Object> first, Callable<Object> second) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Object> f1 = pool.submit(() -> call(first));
            Future<Object> f2 = pool.submit(() -> call(second));
            return List.of(f1.get(20, TimeUnit.SECONDS), f2.get(20, TimeUnit.SECONDS));
        }
    }

    private static Object call(Callable<Object> c) {
        try { return c.call(); } catch (Exception e) { return e; }
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(5, TimeUnit.SECONDS);
        } catch (BrokenBarrierException | TimeoutException e) {
            // a retry runs without a partner: nothing to wait for
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
