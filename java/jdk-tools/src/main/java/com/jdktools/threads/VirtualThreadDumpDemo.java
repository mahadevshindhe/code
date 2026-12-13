package com.jdktools.threads;

import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;

/**
 * PROBLEM: 10,000 virtual threads are stuck behind one lock (a slow downstream call made
 * while holding it). Requests time out, but {@code jstack} shows only a handful of carrier
 * threads, because classic thread dumps list platform threads only.
 *
 * DIAGNOSE: dump ALL threads, virtual ones included, grouped by executor:
 * <pre>
 *   jcmd &lt;pid&gt; Thread.dump_to_file -format=json vthreads.json
 *   jcmd &lt;pid&gt; Thread.dump_to_file vthreads.txt
 * </pre>
 * Thousands of identical stacks parked in {@code ReentrantLock.lock} point to the lock.
 * JFR event {@code jdk.VirtualThreadPinned} ({@code jfr view pinned-threads}) shows pinning.
 *
 * FIX (not coded, it is a design change): do not hold a lock across I/O; bound concurrency
 * to the downstream with a {@code Semaphore} instead of serialising everyone on a lock.
 *
 * Run: java -cp target/classes com.jdktools.threads.VirtualThreadDumpDemo
 */
public class VirtualThreadDumpDemo {

    static final ReentrantLock downstreamLock = new ReentrantLock();

    public static void main(String[] args) {
        System.out.println("PID " + ProcessHandle.current().pid()
                + " -> run: jcmd " + ProcessHandle.current().pid() + " Thread.dump_to_file -format=json vthreads.json");
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 10_000; i++) {
                executor.submit(VirtualThreadDumpDemo::handleRequest);
            }
        } // close() waits for all tasks: ~10,000 x 1s, i.e. long enough to dump
    }

    static void handleRequest() {
        downstreamLock.lock();
        try {
            DeadlockDemo.sleep(1_000); // slow remote call made while holding the lock
        } finally {
            downstreamLock.unlock();
        }
    }
}
