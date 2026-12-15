package com.sysdesign.sharding;

import java.util.Arrays;

/**
 * A fixed number of logical partitions (slots) assigned to nodes: hash(key) mod SLOTS picks the slot,
 * a small table maps slot to node. Redis Cluster (16,384 slots), Elasticsearch shards, Couchbase
 * vBuckets and Vitess/Citus shards work this way. Adding a node moves whole slots, about 1/(N+1) of
 * the data, and the key-to-slot mapping never changes.
 */
public final class SlotPartitioner implements Partitioner {

    private final int[] slotToNode;
    private int nodes;

    public SlotPartitioner(int slots, int nodes) {
        slotToNode = new int[slots];
        this.nodes = nodes;
        for (int s = 0; s < slots; s++) {
            slotToNode[s] = s % nodes;
        }
    }

    public int slotFor(long key) {
        return (int) Math.floorMod(Partitioner.mix(key), (long) slotToNode.length);
    }

    public int shardFor(long key) {
        return slotToNode[slotFor(key)];
    }

    public int shardCount() {
        return nodes;
    }

    /** Adds a node and hands it slots from the most loaded nodes. Returns the number of slots moved. */
    public int addNode() {
        int newNode = nodes++;
        int target = slotToNode.length / nodes;
        int[] owned = slotsPerNode();
        int moved = 0;
        for (int s = 0; s < slotToNode.length && owned[newNode] < target; s++) {
            int from = slotToNode[s];
            if (from != newNode && owned[from] > target) {
                slotToNode[s] = newNode;
                owned[from]--;
                owned[newNode]++;
                moved++;
            }
        }
        return moved;
    }

    public int[] slotsPerNode() {
        int[] owned = new int[nodes];
        for (int n : slotToNode) {
            owned[n]++;
        }
        return owned;
    }

    @Override
    public String toString() {
        return "slots per node " + Arrays.toString(slotsPerNode());
    }
}
