package com.examples.concurrency.lab05;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Lab 05: compound operations on ConcurrentHashMap.
 *
 * <p>{@link #addRacy} does get-then-put: two methods that are each thread-safe, combined into a
 * check-then-act race that loses counts. {@link #add} uses merge, which is atomic per key.
 */
public final class WordCounter {

    private final ConcurrentHashMap<String, Long> counts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> hotCounts = new ConcurrentHashMap<>();

    /** BROKEN on purpose: lost updates under contention. */
    public void addRacy(String word) {
        Long old = counts.get(word);
        counts.put(word, old == null ? 1L : old + 1);
    }

    public void add(String word) {
        counts.merge(word, 1L, Long::sum);
    }

    /** For very hot keys: computeIfAbsent once, then increment without locking the bin. */
    public void addHot(String word) {
        hotCounts.computeIfAbsent(word, k -> new LongAdder()).increment();
    }

    public long count(String word) {
        return counts.getOrDefault(word, 0L);
    }

    public long hotCount(String word) {
        LongAdder a = hotCounts.get(word);
        return a == null ? 0 : a.sum();
    }

    public Map<String, Long> snapshot() {
        return Map.copyOf(counts);
    }
}
