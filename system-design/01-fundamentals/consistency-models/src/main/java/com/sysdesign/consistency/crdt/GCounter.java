package com.sysdesign.consistency.crdt;

import java.util.HashMap;
import java.util.Map;

/**
 * Grow-only counter CRDT. Each replica increments only its own slot; the value is the sum.
 * Merge takes the max of each slot, so replicas can merge in any order, any number of times,
 * and always converge to the same value without losing increments.
 * Used for likes, views, page hits in AP stores (Redis Enterprise CRDB, Riak, Akka Distributed Data).
 */
public class GCounter {

    private final String replicaId;
    private final Map<String, Long> slots = new HashMap<>();

    public GCounter(String replicaId) {
        this.replicaId = replicaId;
    }

    public void increment(long by) {
        if (by < 0) throw new IllegalArgumentException("G-Counter can only grow");
        slots.merge(replicaId, by, Long::sum);
    }

    public long value() {
        return slots.values().stream().mapToLong(Long::longValue).sum();
    }

    public void merge(GCounter other) {
        other.slots.forEach((id, c) -> slots.merge(id, c, Math::max));
    }
}
