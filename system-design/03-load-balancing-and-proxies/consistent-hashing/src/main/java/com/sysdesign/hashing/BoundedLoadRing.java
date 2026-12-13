package com.sysdesign.hashing;

import java.util.HashMap;
import java.util.Map;

/**
 * Consistent hashing with bounded loads (Mirrokni, Thorup, Zadimoghaddam 2016; used by Google Cloud
 * Pub/Sub, Vimeo, HAProxy's hash-balance-factor). No node may hold more than {@code c} times the
 * average; a key whose node is full walks clockwise to the next node with room.
 */
public final class BoundedLoadRing {

    private final ConsistentHashRing ring;
    private final double c;
    private final Map<String, Integer> load = new HashMap<>();
    private int total;

    public BoundedLoadRing(ConsistentHashRing ring, double c) {
        if (c < 1) {
            throw new IllegalArgumentException("c must be >= 1");
        }
        this.ring = ring;
        this.c = c;
    }

    /** Places one unit of load (a request, a session, a connection) and returns its node. */
    public String assign(String key) {
        int capacity = (int) Math.ceil(c * (total + 1) / ring.distinctNodes());
        for (String node : ring.clockwiseFrom(Hashing.hash64(key))) {
            if (load.getOrDefault(node, 0) < capacity) {
                load.merge(node, 1, Integer::sum);
                total++;
                return node;
            }
        }
        throw new IllegalStateException("no node below capacity");
    }

    public Map<String, Integer> loads() {
        return load;
    }
}
