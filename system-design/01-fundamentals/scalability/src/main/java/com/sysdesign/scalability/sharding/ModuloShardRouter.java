package com.sysdesign.scalability.sharding;

import java.util.Collection;

/**
 * Scales writes and storage by splitting data across shards: {@code shard = hash(key) % shardCount}.
 * <p>
 * Simple and even, but changing the shard count moves most keys
 * ({@link #keysMoved}). Consistent hashing (Module 03) fixes that.
 */
public record ModuloShardRouter(int shardCount) {

    public ModuloShardRouter {
        if (shardCount < 1) throw new IllegalArgumentException("shardCount must be >= 1");
    }

    public int shardFor(String key) {
        return Math.floorMod(key.hashCode(), shardCount);
    }

    /** How many keys land on a different shard after resharding from {@code before} to {@code after}. */
    public static long keysMoved(Collection<String> keys, ModuloShardRouter before, ModuloShardRouter after) {
        return keys.stream().filter(k -> before.shardFor(k) != after.shardFor(k)).count();
    }
}
