package com.sysdesign.queues;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs every message-queue scenario in order. */
public class QueuesDemo {

    public static void main(String[] args) throws Exception {
        competingConsumers();
        visibilityTimeout();
        deadLetterQueue();
        pubSubFanOut();
        backpressure();
    }

    static void competingConsumers() {
        header("1. Point-to-point: two consumers share one queue, each message is processed once");
        WorkQueue q = new WorkQueue("emails", 30_000, 5, null);
        for (int i = 1; i <= 6; i++) {
            q.send("m" + i, "email #" + i);
        }
        String[] workers = {"worker-A", "worker-B"};
        for (int i = 0; q.depth() > 0; i++) {
            var d = q.receive(workers[i % 2], 0).orElseThrow();
            System.out.println(d.consumer() + " got " + d.message().id());
            q.ack(d.receipt());
        }
    }

    static void visibilityTimeout() {
        header("2. Visibility timeout: a consumer crashes mid-processing, the message comes back");
        WorkQueue q = new WorkQueue("orders", 30_000, 5, null);
        q.send("order-1", "charge card");
        var first = q.receive("worker-A", 0).orElseThrow();
        System.out.println("t=0s   worker-A received order-1, then crashed (no ack)");
        System.out.println("t=10s  worker-B polls -> " + q.receive("worker-B", 10_000).map(d -> d.message().id()).orElse("nothing (still hidden)"));
        var second = q.receive("worker-B", 31_000).orElseThrow();
        System.out.println("t=31s  worker-B polls -> " + second.message().id() + " (receiveCount=" + second.message().receiveCount() + ")");
        System.out.println("late ack from worker-A accepted? " + q.ack(first.receipt()) + "  -> the work may run twice: consumers must be idempotent");
        q.ack(second.receipt());
    }

    static void deadLetterQueue() {
        header("3. Poison message: fails every time, moved to the DLQ after 3 receives");
        WorkQueue dlq = new WorkQueue("orders-dlq");
        WorkQueue q = new WorkQueue("orders", 30_000, 3, dlq);
        q.send("bad", "{not json");
        for (int attempt = 1; attempt <= 4; attempt++) {
            var d = q.receive("worker", 0);
            if (d.isEmpty()) {
                System.out.println("attempt " + attempt + ": queue empty");
                break;
            }
            System.out.println("attempt " + attempt + ": parse failed, nack");
            q.nack(d.get().receipt());
        }
        System.out.println("main queue depth=" + q.depth() + ", DLQ depth=" + dlq.depth() + " -> alert on DLQ depth > 0");
    }

    static void pubSubFanOut() {
        header("4. Pub/sub: one OrderPlaced event, a copy per subscribing service");
        PubSubTopic topic = new PubSubTopic();
        WorkQueue billing = topic.subscribe("billing");
        WorkQueue shipping = topic.subscribe("shipping");
        topic.publish("evt-1", "OrderPlaced{id=1}");
        WorkQueue analytics = topic.subscribe("analytics");
        topic.publish("evt-2", "OrderPlaced{id=2}");
        System.out.printf("billing=%d shipping=%d analytics=%d (subscribed late: missed evt-1; a log like Kafka can replay)%n",
                billing.depth(), shipping.depth(), analytics.depth());
    }

    static void backpressure() throws InterruptedException {
        header("5. Load levelling with a bounded in-process queue and virtual-thread workers");
        BlockingQueue<Integer> jobs = new ArrayBlockingQueue<>(10);
        Map<String, AtomicInteger> perWorker = new ConcurrentHashMap<>();
        AtomicInteger rejected = new AtomicInteger();
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int w = 0; w < 3; w++) {
                String name = "worker-" + w;
                workers.submit(() -> {
                    Integer job;
                    while ((job = jobs.poll(200, TimeUnit.MILLISECONDS)) != null) {
                        Thread.sleep(5); // slow downstream
                        perWorker.computeIfAbsent(name, k -> new AtomicInteger()).incrementAndGet();
                    }
                    return null;
                });
            }
            for (int i = 0; i < 100; i++) {
                if (!jobs.offer(i, 1, TimeUnit.MILLISECONDS)) {
                    rejected.incrementAndGet(); // full queue pushes back on the producer instead of growing without bound
                }
            }
        }
        System.out.println("processed per worker: " + perWorker + ", rejected by backpressure: " + rejected);
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
