package com.sysdesign.hashing;

import java.util.List;

/**
 * Rendezvous (highest random weight) hashing: score every node with hash(key, node) and take the best.
 * Minimal movement and even spread without virtual nodes; costs O(nodes) per lookup.
 */
public final class RendezvousHashing {

    private final List<String> nodes;

    public RendezvousHashing(List<String> nodes) {
        this.nodes = List.copyOf(nodes);
    }

    public String nodeFor(String key) {
        String best = null;
        long bestScore = Long.MIN_VALUE;
        for (String node : nodes) {
            long score = Hashing.hash64(key + "|" + node);
            if (best == null || score > bestScore) {
                best = node;
                bestScore = score;
            }
        }
        return best;
    }
}
