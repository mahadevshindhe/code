package com.examples.concurrency.lab03;

import java.util.concurrent.locks.ReentrantLock;

/** Lab 03: an account guarded by its own lock. */
public final class Account {

    private final long id;
    private final ReentrantLock lock = new ReentrantLock();
    private long balance;   // guarded by lock

    public Account(long id, long balance) {
        this.id = id;
        this.balance = balance;
    }

    public long id() {
        return id;
    }

    ReentrantLock lock() {
        return lock;
    }

    public long balance() {
        lock.lock();
        try {
            return balance;
        } finally {
            lock.unlock();
        }
    }

    void debit(long amount) {      // caller holds lock
        if (balance < amount) {
            throw new IllegalStateException("insufficient funds in " + id);
        }
        balance -= amount;
    }

    void credit(long amount) {     // caller holds lock
        balance += amount;
    }
}
