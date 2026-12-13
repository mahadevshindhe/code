package com.jdktools.threads;

/**
 * PROBLEM: two threads transfer money between the same two accounts in opposite
 * directions. Each locks "from" then "to", so thread 1 holds A and waits for B while
 * thread 2 holds B and waits for A. The app hangs, CPU is 0%, no exception, no log.
 *
 * DIAGNOSE: {@code jstack <pid>} or {@code jcmd <pid> Thread.print}. The JVM detects
 * monitor deadlocks itself and prints "Found one Java-level deadlock" at the end of the dump.
 *
 * FIX: a global lock order. Always lock the account with the lower id first, so a cycle
 * can never form.
 *
 * Run: java -cp target/classes com.jdktools.threads.DeadlockDemo [fixed]
 */
public class DeadlockDemo {

    static final class Account {
        final int id;
        long balanceCents;

        Account(int id, long balanceCents) {
            this.id = id;
            this.balanceCents = balanceCents;
        }
    }

    static void transfer(boolean fixed, Account from, Account to, long cents) {
        Account first = from;
        Account second = to;
        if (fixed && to.id < from.id) {
            first = to;
            second = from;
        }
        synchronized (first) {
            sleep(20); // widens the race window so the deadlock shows up on every run
            synchronized (second) {
                from.balanceCents -= cents;
                to.balanceCents += cents;
            }
        }
    }

    public static void main(String[] args) throws InterruptedException {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)")
                + " -> run: jcmd " + ProcessHandle.current().pid() + " Thread.print");

        Account a = new Account(1, 100_000);
        Account b = new Account(2, 100_000);
        Thread t1 = new Thread(() -> repeat(fixed, a, b), "transfer-A-to-B");
        Thread t2 = new Thread(() -> repeat(fixed, b, a), "transfer-B-to-A");
        t1.start();
        t2.start();
        t1.join();
        t2.join();
        System.out.println("Done. A=" + a.balanceCents + " B=" + b.balanceCents);
    }

    static void repeat(boolean fixed, Account from, Account to) {
        for (int i = 0; i < 50; i++) {
            transfer(fixed, from, to, 100);
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
