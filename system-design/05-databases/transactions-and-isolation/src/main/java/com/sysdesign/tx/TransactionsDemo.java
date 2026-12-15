package com.sysdesign.tx;

import com.sysdesign.tx.MvccStore.Isolation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Runs every transaction scenario in order. */
public class TransactionsDemo {

    public interface Deposit {
        void run(Bank bank) throws Exception;
    }

    public static void main(String[] args) throws Exception {
        anomalies();
        interleavedJdbc();
        concurrentJdbc();
    }

    static void anomalies() {
        header("1. Anomalies by isolation level (MVCC store, fixed interleavings)");
        for (Isolation level : Isolation.values()) {
            String[] reads = Anomalies.nonRepeatableRead(level);
            System.out.printf("%-15s non-repeatable read: T1 saw %s then %s%n", level, reads[0], reads[1]);
            System.out.printf("%-15s lost update        : %s%n", "", Anomalies.lostUpdate(level));
            System.out.printf("%-15s write skew         : %s%n", "", Anomalies.writeSkew(level));
        }
    }

    static void interleavedJdbc() throws Exception {
        header("2. H2, READ COMMITTED: two deposits of 10 on a balance of 100, interleaved by hand");
        System.out.println("read-modify-write : balance " + new Bank("lost", 100).interleavedLostUpdate() + " (one deposit lost)");
        Bank opt = new Bank("cas", 100);
        System.out.println("version column    : balance " + opt.interleavedOptimistic() + " after " + opt.optimisticRetries + " retry");
    }

    /** {@code threads} workers each make {@code perThread} deposits of 1. Returns the final balance. */
    public static long concurrently(Bank bank, Deposit deposit, int threads, int perThread) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < perThread; i++) {
                        deposit.run(bank);
                    }
                    return null;
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        }
        return bank.balance();
    }

    static void concurrentJdbc() throws Exception {
        header("3. H2: 8 threads x 200 deposits of 1 (expected balance 1600)");
        System.out.println("naive read-modify-write : " + concurrently(new Bank("naive", 0), b -> b.naiveDeposit(1), 8, 200));
        System.out.println("atomic UPDATE           : " + concurrently(new Bank("atomic", 0), b -> b.atomicDeposit(1), 8, 200));
        Bank opt = new Bank("optimistic", 0);
        System.out.println("optimistic (version)    : " + concurrently(opt, b -> b.optimisticDeposit(1), 8, 200)
                + " with " + opt.optimisticRetries + " retries");
        System.out.println("SELECT ... FOR UPDATE   : " + concurrently(new Bank("pessimistic", 0), b -> b.pessimisticDeposit(1), 8, 200));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
