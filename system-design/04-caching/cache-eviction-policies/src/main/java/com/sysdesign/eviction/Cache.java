package com.sysdesign.eviction;

/** A bounded cache: every policy below answers only one question, which entry to drop when full. */
public interface Cache<K, V> {

    /** Returns null on a miss. A hit counts as an access for the policy. */
    V get(K key);

    void put(K key, V value);

    int size();
}
