package com.sysdesign.eviction;

import java.util.LinkedHashMap;
import java.util.Map;

/** First in, first out: evicts the oldest insertion, ignoring how often or recently it was used. */
public final class FifoCache<K, V> implements Cache<K, V> {

    private final Map<K, V> map;

    public FifoCache(int capacity) {
        map = new LinkedHashMap<>(16, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > capacity;
            }
        };
    }

    public V get(K key) {
        return map.get(key);
    }

    public void put(K key, V value) {
        map.put(key, value);
    }

    public int size() {
        return map.size();
    }
}
