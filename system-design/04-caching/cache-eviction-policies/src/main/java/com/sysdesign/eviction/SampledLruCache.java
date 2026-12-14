package com.sysdesign.eviction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Redis-style approximated LRU (maxmemory-policy allkeys-lru, maxmemory-samples 5): no linked list,
 * just a last-access timestamp per key; to evict, sample N random keys and drop the oldest of them.
 * Saves memory per key; with N=1 it is random eviction.
 */
public final class SampledLruCache<K, V> implements Cache<K, V> {

    private record Slot<V>(V value, long lastAccess) {
    }

    private final int capacity;
    private final int samples;
    private final Random random;
    private final Map<K, Slot<V>> map = new HashMap<>();
    private final List<K> keys = new ArrayList<>();          // for O(1) random sampling
    private final Map<K, Integer> positions = new HashMap<>();
    private long tick;

    public SampledLruCache(int capacity, int samples, Random random) {
        this.capacity = capacity;
        this.samples = samples;
        this.random = random;
    }

    public V get(K key) {
        Slot<V> slot = map.get(key);
        if (slot == null) {
            return null;
        }
        map.put(key, new Slot<>(slot.value(), ++tick));
        return slot.value();
    }

    public void put(K key, V value) {
        if (!map.containsKey(key)) {
            if (map.size() >= capacity) {
                evict();
            }
            positions.put(key, keys.size());
            keys.add(key);
        }
        map.put(key, new Slot<>(value, ++tick));
    }

    private void evict() {
        K victim = null;
        long oldest = Long.MAX_VALUE;
        for (int i = 0; i < samples; i++) {
            K candidate = keys.get(random.nextInt(keys.size()));
            long t = map.get(candidate).lastAccess();
            if (t < oldest) {
                oldest = t;
                victim = candidate;
            }
        }
        map.remove(victim);
        int pos = positions.remove(victim);
        K last = keys.removeLast();
        if (pos < keys.size()) {
            keys.set(pos, last);
            positions.put(last, pos);
        }
    }

    public int size() {
        return map.size();
    }
}
