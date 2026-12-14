package com.examples.concurrency.lab06;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.ArrayList;

/** Lab 06: consume results in completion order (not submission order) with ExecutorCompletionService. */
public final class FirstResult {

    private FirstResult() {
    }

    public static <T> List<T> inCompletionOrder(ExecutorService pool, List<Callable<T>> tasks)
            throws InterruptedException, ExecutionException {
        ExecutorCompletionService<T> ecs = new ExecutorCompletionService<>(pool);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (Callable<T> task : tasks) {
                futures.add(ecs.submit(task));
            }
            List<T> results = new ArrayList<>();
            for (int i = 0; i < tasks.size(); i++) {
                results.add(ecs.take().get());
            }
            return results;
        } finally {
            futures.forEach(f -> f.cancel(true));    // on failure, don't leave the rest running
        }
    }
}
