package com.examples.concurrency.lab03;

import java.util.concurrent.locks.StampedLock;

/** Lab 03: StampedLock optimistic read, falling back to a real read lock when a write slipped in. */
public final class Point {

    private final StampedLock sl = new StampedLock();
    private double x;
    private double y;

    public void move(double dx, double dy) {
        long stamp = sl.writeLock();
        try {
            x += dx;
            y += dy;
        } finally {
            sl.unlockWrite(stamp);
        }
    }

    public double distanceFromOrigin() {
        long stamp = sl.tryOptimisticRead();
        double cx = x;
        double cy = y;
        if (!sl.validate(stamp)) {          // a writer ran: the copies may be torn
            stamp = sl.readLock();
            try {
                cx = x;
                cy = y;
            } finally {
                sl.unlockRead(stamp);
            }
        }
        return Math.hypot(cx, cy);
    }
}
