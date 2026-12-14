package com.example.shop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Topics 38-44, 98: what a transaction sees when another session commits in the middle of it.
 * Reader: read, wait, read again. Writer: commits stock + 5 in between.
 */
class IsolationLevelTest extends AbstractMySqlIT {

    @Autowired PlatformTransactionManager txManager;

    record Reads(int first, int second, int locking) {}

    Reads readTwiceAroundAConcurrentCommit(Isolation isolation) throws Exception {
        long id = newProduct("ISO-" + isolation, "1.00", 10).getId();
        CountDownLatch firstReadDone = new CountDownLatch(1);
        CountDownLatch writerCommitted = new CountDownLatch(1);
        TransactionTemplate readerTx = new TransactionTemplate(txManager);
        readerTx.setIsolationLevel(isolation.value());          // Spring sets it on the JDBC connection

        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<Reads> reader = pool.submit(() -> readerTx.execute(s -> {
                int first = stock(id);
                firstReadDone.countDown();
                await(writerCommitted);
                int second = stock(id);
                int locking = jdbc.queryForObject("SELECT stock FROM product WHERE id = ? FOR SHARE", Integer.class, id);
                return new Reads(first, second, locking);
            }));
            firstReadDone.await();
            jdbc.update("UPDATE product SET stock = stock + 5 WHERE id = ?", id);   // autocommit, another connection
            writerCommitted.countDown();
            return reader.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void repeatableReadKeepsTheFirstSnapshotButLockingReadsSeeTheLatest() throws Exception {
        Reads r = readTwiceAroundAConcurrentCommit(Isolation.REPEATABLE_READ);
        assertThat(r.first()).isEqualTo(10);
        assertThat(r.second()).isEqualTo(10);   // MVCC snapshot: repeatable
        assertThat(r.locking()).isEqualTo(15);  // current read: latest committed version
    }

    @Test
    void readCommittedSeesEachNewCommit() throws Exception {
        Reads r = readTwiceAroundAConcurrentCommit(Isolation.READ_COMMITTED);
        assertThat(r.first()).isEqualTo(10);
        assertThat(r.second()).isEqualTo(15);   // non-repeatable read
    }

    private int stock(long id) {
        return jdbc.queryForObject("SELECT stock FROM product WHERE id = ?", Integer.class, id);
    }

    static void await(CountDownLatch latch) {
        try { latch.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { throw new IllegalStateException(e); }
    }
}
