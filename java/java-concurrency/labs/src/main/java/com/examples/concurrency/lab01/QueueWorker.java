package com.examples.concurrency.lab01;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lab 01: a worker thread that drains a queue and stops cleanly when interrupted.
 *
 * <p>Rules shown: cancellation is cooperative, a blocking call answers interruption by throwing
 * InterruptedException, and code that cannot rethrow it must restore the interrupt flag.
 */
public final class QueueWorker implements Runnable {

    private final BlockingQueue<String> inbox;
    private final List<String> processed = new CopyOnWriteArrayList<>();

    public QueueWorker(BlockingQueue<String> inbox) {
        this.inbox = inbox;
    }

    @Override
    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                String item = inbox.take();            // blocks; throws if interrupted
                processed.add(item.toUpperCase());
            }
        } catch (InterruptedException e) {
            // We own this thread, so exiting is the right response. Restore the flag anyway so
            // anything above us (a pool, a framework) can still see that a stop was requested.
            Thread.currentThread().interrupt();
        }
    }

    public List<String> processed() {
        return processed;
    }

    /** Starts the worker on a named platform thread with an uncaught-exception handler. */
    public static Thread start(QueueWorker worker, Thread.UncaughtExceptionHandler onCrash) {
        return Thread.ofPlatform()
                .name("queue-worker")
                .uncaughtExceptionHandler(onCrash)
                .start(worker);
    }
}
