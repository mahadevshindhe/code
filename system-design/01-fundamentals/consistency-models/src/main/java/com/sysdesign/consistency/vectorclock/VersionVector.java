package com.sysdesign.consistency.vectorclock;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A version vector: one counter per node that has written the value.
 * Comparing two vectors tells whether one write happened before the other
 * or whether they were concurrent (a conflict that must be merged, not overwritten).
 * Used by Dynamo, Riak, and causal-consistency protocols.
 */
public record VersionVector(Map<String, Long> counters) {

    public enum Order { BEFORE, AFTER, EQUAL, CONCURRENT }

    public VersionVector {
        counters = Map.copyOf(counters);
    }

    public static VersionVector empty() {
        return new VersionVector(Map.of());
    }

    /** A new write coordinated by {@code node}. */
    public VersionVector increment(String node) {
        var next = new HashMap<>(counters);
        next.merge(node, 1L, Long::sum);
        return new VersionVector(next);
    }

    /** Element-wise max: the version that has seen both histories. */
    public VersionVector merge(VersionVector other) {
        var next = new HashMap<>(counters);
        other.counters.forEach((node, c) -> next.merge(node, c, Math::max));
        return new VersionVector(next);
    }

    public Order compareTo(VersionVector other) {
        boolean less = false, greater = false;
        Set<String> nodes = new HashSet<>(counters.keySet());
        nodes.addAll(other.counters.keySet());
        for (String n : nodes) {
            long a = counters.getOrDefault(n, 0L), b = other.counters.getOrDefault(n, 0L);
            if (a < b) less = true;
            if (a > b) greater = true;
        }
        if (less && greater) return Order.CONCURRENT;
        if (less) return Order.BEFORE;
        if (greater) return Order.AFTER;
        return Order.EQUAL;
    }
}
