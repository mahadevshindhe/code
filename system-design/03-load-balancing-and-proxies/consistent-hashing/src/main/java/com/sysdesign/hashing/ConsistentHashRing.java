package com.sysdesign.hashing;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

/**
 * Consistent hashing ring (Karger et al. 1997; Dynamo, Cassandra, Memcached clients, Envoy ring_hash).
 * Every node is placed at many points ("virtual nodes"); a key belongs to the first node clockwise
 * from its hash. Adding or removing a node only moves the keys in the arcs it gains or loses.
 */
public final class ConsistentHashRing {

    private final NavigableMap<Long, String> ring = new TreeMap<>();
    private final int virtualNodesPerWeight;

    public ConsistentHashRing(int virtualNodesPerWeight) {
        this.virtualNodesPerWeight = virtualNodesPerWeight;
    }

    public ConsistentHashRing add(String node) {
        return add(node, 1);
    }

    /** A node with weight 2 gets twice the virtual nodes, so roughly twice the keys (bigger machine). */
    public ConsistentHashRing add(String node, int weight) {
        for (int i = 0; i < virtualNodesPerWeight * weight; i++) {
            ring.put(Hashing.hash64(node + "#" + i), node);
        }
        return this;
    }

    public ConsistentHashRing remove(String node) {
        ring.values().removeIf(node::equals);
        return this;
    }

    public String nodeFor(String key) {
        if (ring.isEmpty()) {
            throw new IllegalStateException("ring is empty");
        }
        Map.Entry<Long, String> e = ring.ceilingEntry(Hashing.hash64(key));
        return (e != null ? e : ring.firstEntry()).getValue(); // wrap around past the largest hash
    }

    /**
     * The first {@code n} distinct physical nodes clockwise: where replicas live (Dynamo's preference
     * list). If the first is down, the next one is the natural fallback.
     */
    public List<String> preferenceList(String key, int n) {
        Set<String> nodes = new LinkedHashSet<>();
        long h = Hashing.hash64(key);
        for (String node : ring.tailMap(h, true).values()) {
            if (nodes.size() == n) break;
            nodes.add(node);
        }
        for (String node : ring.values()) {
            if (nodes.size() == n) break;
            nodes.add(node);
        }
        return new ArrayList<>(nodes);
    }

    /** Ring positions in hash order, for walkers such as the bounded-load assigner. */
    // shortcut: copies the whole ring per call (O(virtual nodes)); iterate tailMap then headMap lazily for big rings.
    Iterable<String> clockwiseFrom(long hash) {
        List<String> order = new ArrayList<>(ring.tailMap(hash, true).values());
        order.addAll(ring.headMap(hash, false).values());
        return order;
    }

    public int distinctNodes() {
        return new java.util.HashSet<>(ring.values()).size();
    }
}
