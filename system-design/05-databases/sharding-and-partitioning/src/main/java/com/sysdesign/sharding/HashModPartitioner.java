package com.sysdesign.sharding;

/**
 * hash(key) mod N. Even spread and no metadata, but changing N remaps almost every key: going from
 * N to N+1 shards moves about N/(N+1) of the data.
 */
public record HashModPartitioner(int shardCount) implements Partitioner {

    public int shardFor(long key) {
        return (int) Math.floorMod(Partitioner.mix(key), (long) shardCount);
    }
}
