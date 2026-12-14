package com.examples.concurrency.lab09;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Lab 09 (capstone): a cache that stops the thundering herd. Concurrent misses for the same key
 * share one in-flight load ("single flight"). A failed load is evicted so the next caller retries
 * instead of being served the failure forever.
 *
 * <p>The map stores futures, not values: computeIfAbsent only has to create a future (fast,
 * never blocks under the bin lock); the slow load runs outside the map.
 */
public final class SingleFlightCache<K, V> {

    private final ConcurrentHashMap<K, CompletableFuture<V>> entries = new ConcurrentHashMap<>();
    private final Function<K, V> loader;
    private final Executor executor;

    public SingleFlightCache(Function<K, V> loader, Executor executor) {
        this.loader = loader;
        this.executor = executor;
    }

    public CompletableFuture<V> get(K key) {
        CompletableFuture<V> created = new CompletableFuture<>();
        CompletableFuture<V> existing = entries.putIfAbsent(key, created);
        if (existing != null) {
            return existing;
        }
        // we won the race: start the single load
        CompletableFuture.supplyAsync(() -> loader.apply(key), executor).whenComplete((v, ex) -> {
            if (ex != null) {
                entries.remove(key, created);    // only remove our own entry
                created.completeExceptionally(ex);
            } else {
                created.complete(v);
            }
        });
        return created;
    }

    public void invalidate(K key) {
        entries.remove(key);
    }

    public int size() {
        return entries.size();
    }
}
