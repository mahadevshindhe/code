package com.examples.concurrency.lab03;

import java.util.concurrent.TimeUnit;

/**
 * Lab 03: deadlock-free transfers.
 *
 * <p>{@link #transferNaive} locks "from" then "to"; A->B racing B->A deadlocks.
 * {@link #transfer} always locks the lower id first, which breaks the circular-wait condition.
 * {@link #tryTransfer} shows the alternative: give up after a timeout instead of waiting forever.
 */
public final class TransferService {

    /** DEADLOCK-PRONE: kept for the demo/test. Do not copy. */
    public void transferNaive(Account from, Account to, long amount) {
        from.lock().lock();
        try {
            to.lock().lock();
            try {
                from.debit(amount);
                to.credit(amount);
            } finally {
                to.lock().unlock();
            }
        } finally {
            from.lock().unlock();
        }
    }

    public void transfer(Account from, Account to, long amount) {
        if (from == to) {
            throw new IllegalArgumentException("same account");
        }
        Account first = from.id() < to.id() ? from : to;
        Account second = first == from ? to : from;
        first.lock().lock();
        try {
            second.lock().lock();
            try {
                from.debit(amount);
                to.credit(amount);
            } finally {
                second.lock().unlock();
            }
        } finally {
            first.lock().unlock();
        }
    }

    /** Returns false if both locks could not be acquired within the timeout. */
    public boolean tryTransfer(Account from, Account to, long amount, long timeout, TimeUnit unit)
            throws InterruptedException {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (System.nanoTime() < deadline) {
            if (from.lock().tryLock()) {
                try {
                    if (to.lock().tryLock()) {
                        try {
                            from.debit(amount);
                            to.credit(amount);
                            return true;
                        } finally {
                            to.lock().unlock();
                        }
                    }
                } finally {
                    from.lock().unlock();
                }
            }
            // random back-off avoids livelock where both threads retry in lock-step
            TimeUnit.MICROSECONDS.sleep(java.util.concurrent.ThreadLocalRandom.current().nextLong(50, 500));
        }
        return false;
    }
}
