package com.examples.concurrency.lab05;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.function.Function;

/**
 * Lab 05: producer -> N consumers through a bounded queue, stopped with one poison pill per
 * consumer. The bounded queue is the back-pressure: a fast producer blocks on put().
 */
public final class Pipeline<I, O> {

    private final Object poison = new Object();
    private final int consumers;
    private final int queueCapacity;
    private final Function<I, O> stage;

    public Pipeline(int consumers, int queueCapacity, Function<I, O> stage) {
        this.consumers = consumers;
        this.queueCapacity = queueCapacity;
        this.stage = stage;
    }

    @SuppressWarnings("unchecked")
    public List<O> run(List<I> inputs) throws InterruptedException {
        BlockingQueue<Object> queue = new ArrayBlockingQueue<>(queueCapacity);
        ConcurrentLinkedQueue<O> results = new ConcurrentLinkedQueue<>();
        CountDownLatch done = new CountDownLatch(consumers);
        List<Thread> workers = new ArrayList<>();

        for (int i = 0; i < consumers; i++) {
            workers.add(Thread.ofPlatform().name("consumer-" + i).start(() -> {
                try {
                    while (true) {
                        Object item = queue.take();
                        if (item == poison) {
                            return;
                        }
                        results.add(stage.apply((I) item));
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }));
        }
        try {
            for (I input : inputs) {
                queue.put(input);
            }
            for (int i = 0; i < consumers; i++) {
                queue.put(poison);
            }
            done.await();
        } finally {
            workers.forEach(Thread::interrupt);   // no-op on finished workers; stops them if we were interrupted
        }
        return new ArrayList<>(results);
    }
}
