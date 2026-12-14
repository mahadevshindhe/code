package com.sysdesign.eviction;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Segmented LRU: new keys enter a small probation segment; only a second hit promotes them to the
 * protected segment. A one-off scan churns probation but cannot flush the proven-hot keys.
 * Caffeine's W-TinyLFU uses an SLRU main region.
 */
public final class SlruCache<K, V> implements Cache<K, V> {

    private final int protectedCapacity;
    private final int probationCapacity;
    private final LinkedHashMap<K, V> probation = new LinkedHashMap<>(16, 0.75f, true);
    private final LinkedHashMap<K, V> protectedSeg = new LinkedHashMap<>(16, 0.75f, true);

    public SlruCache(int capacity) {
        this.protectedCapacity = (int) (capacity * 0.8);
        this.probationCapacity = capacity - protectedCapacity;
    }

    public V get(K key) {
        V v = protectedSeg.get(key);
        if (v != null) {
            return v;
        }
        v = probation.remove(key);
        if (v != null) {
            promote(key, v);
        }
        return v;
    }

    public void put(K key, V value) {
        if (protectedSeg.containsKey(key)) {
            protectedSeg.put(key, value);
        } else if (probation.remove(key) != null) {
            promote(key, value);
        } else {
            probation.put(key, value);
            trim(probation, probationCapacity);
        }
    }

    private void promote(K key, V value) {
        protectedSeg.put(key, value);
        if (protectedSeg.size() > protectedCapacity) {
            Map.Entry<K, V> demoted = protectedSeg.entrySet().iterator().next();
            protectedSeg.remove(demoted.getKey());
            probation.put(demoted.getKey(), demoted.getValue()); // demoted keys get one more chance
            trim(probation, probationCapacity);
        }
    }

    private static <K, V> void trim(LinkedHashMap<K, V> segment, int capacity) {
        while (segment.size() > capacity) {
            segment.remove(segment.keySet().iterator().next());
        }
    }

    public int size() {
        return probation.size() + protectedSeg.size();
    }
}
