package com.examples.concurrency.lab06;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;

/**
 * Lab 06: divide-and-conquer on the Fork/Join pool. fork() the left half, compute() the right
 * half in this thread, then join(): the classic shape that keeps every worker busy.
 */
public final class ParallelSum extends RecursiveTask<Long> {

    static final int THRESHOLD = 10_000;   // below this, splitting costs more than it saves

    private final long[] data;
    private final int from;
    private final int to;

    private ParallelSum(long[] data, int from, int to) {
        this.data = data;
        this.from = from;
        this.to = to;
    }

    public static long sum(long[] data, ForkJoinPool pool) {
        return pool.invoke(new ParallelSum(data, 0, data.length));
    }

    @Override
    protected Long compute() {
        if (to - from <= THRESHOLD) {
            long s = 0;
            for (int i = from; i < to; i++) {
                s += data[i];
            }
            return s;
        }
        int mid = (from + to) >>> 1;
        ParallelSum left = new ParallelSum(data, from, mid);
        left.fork();
        long right = new ParallelSum(data, mid, to).compute();
        return left.join() + right;
    }
}
