package com.sysdesign.sharding;

/** Maps a key to the shard that owns it. */
public interface Partitioner {

    int shardFor(long key);

    int shardCount();

    /** SplitMix64 finalizer: sequential ids must not land on sequential shards. */
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
