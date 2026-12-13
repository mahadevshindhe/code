package com.jdktools.threads;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * PROBLEM: an "order-poller" thread busy-spins on an empty non-blocking queue.
 * Nothing is wrong functionally, but one core sits at 100% CPU even when there is no traffic.
 * In a container with a 1 CPU limit this starves the request threads and causes throttling.
 *
 * DIAGNOSE: take 2-3 thread dumps a few seconds apart. {@code jcmd <pid> Thread.print}
 * prints {@code cpu=...ms} per thread: the thread whose cpu time grows by ~the wall time is
 * the culprit, and its stack shows the loop. On Linux, {@code top -H -p <pid>} gives the hot
 * TID; convert it to hex and match the {@code nid=0x...} in the dump.
 *
 * FIX: block instead of spinning: {@link BlockingQueue#take()} parks the thread at 0% CPU.
 *
 * Run: java -cp target/classes com.jdktools.threads.HotCpuDemo [fixed]
 */
public class HotCpuDemo {

    public static void main(String[] args) throws InterruptedException {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));

        Thread poller = fixed ? new Thread(HotCpuDemo::blockingPoller, "order-poller")
                              : new Thread(HotCpuDemo::spinningPoller, "order-poller");
        poller.setDaemon(true);
        poller.start();
        Thread.sleep(Long.MAX_VALUE);
    }

    static final ConcurrentLinkedQueue<String> spinQueue = new ConcurrentLinkedQueue<>();
    static final BlockingQueue<String> blockingQueue = new LinkedBlockingQueue<>();

    static void spinningPoller() {
        while (true) {
            String order = spinQueue.poll(); // returns null immediately -> loop again, forever
            if (order != null) {
                process(order);
            }
        }
    }

    static void blockingPoller() {
        try {
            while (true) {
                process(blockingQueue.take()); // parks until an element arrives
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void process(String order) {
        System.out.println("processed " + order);
    }
}
