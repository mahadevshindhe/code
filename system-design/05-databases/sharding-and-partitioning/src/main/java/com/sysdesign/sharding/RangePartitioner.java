package com.sysdesign.sharding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Range partitioning (HBase regions, Bigtable tablets, CockroachDB/TiDB ranges, MongoDB ranged
 * sharding, PostgreSQL declarative partitions by range): each shard owns a contiguous key range.
 * Range scans touch few shards; monotonically increasing keys all land on the last one.
 */
public final class RangePartitioner implements Partitioner {

    private final TreeMap<Long, Integer> lowerBoundToShard = new TreeMap<>();

    /** Splits [min, maxExclusive) into {@code shards} equal ranges. */
    public RangePartitioner(long min, long maxExclusive, int shards) {
        long width = Math.max(1, (maxExclusive - min) / shards);
        for (int i = 0; i < shards; i++) {
            lowerBoundToShard.put(i == 0 ? Long.MIN_VALUE : min + i * width, i);
        }
    }

    public int shardFor(long key) {
        return lowerBoundToShard.floorEntry(key).getValue();
    }

    public int shardCount() {
        return lowerBoundToShard.size();
    }

    /** Shards a range query on [from, toExclusive) must contact. */
    public List<Integer> shardsFor(long from, long toExclusive) {
        List<Integer> out = new ArrayList<>();
        out.add(shardFor(from));
        for (Map.Entry<Long, Integer> e : lowerBoundToShard.subMap(from, false, toExclusive, false).entrySet()) {
            out.add(e.getValue());
        }
        return out;
    }
}
