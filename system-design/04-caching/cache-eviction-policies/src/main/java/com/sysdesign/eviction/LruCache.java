package com.sysdesign.eviction;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Least recently used: LinkedHashMap in access order is a hash map plus a doubly linked list, so get,
 * put and eviction are all O(1). This is the whole classic "implement an LRU cache" answer in Java.
 */
public final class LruCache<K, V> implements Cache<K, V> {

    private final Map<K, V> map;

    public LruCache(int capacity) {
        map = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > capacity;
            }
        };
    }

    public V get(K key) {
        return map.get(key); // moves the entry to the most recent end
    }

    public void put(K key, V value) {
        map.put(key, value);
    }

    public int size() {
        return map.size();
    }
}
