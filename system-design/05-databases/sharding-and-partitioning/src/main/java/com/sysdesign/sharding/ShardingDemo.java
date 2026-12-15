package com.sysdesign.sharding;

import java.util.Arrays;
import java.util.Random;
import java.util.function.LongUnaryOperator;

/** Runs every sharding scenario in order. */
public class ShardingDemo {

    public static final int KEYS = 100_000;

    public static void main(String[] args) {
        rebalancing();
        sequentialKeys();
        rangeQueries();
        hotKey();
        queryRouting();
    }

    /** Fraction of keys whose shard changes between two partitioners. */
    public static double movedFraction(Partitioner before, Partitioner after) {
        int moved = 0;
        for (long k = 0; k < KEYS; k++) {
            if (before.shardFor(k) != after.shardFor(k)) {
                moved++;
            }
        }
        return (double) moved / KEYS;
    }

    static void rebalancing() {
        header("1. Adding a fifth shard: how much data moves?");
        System.out.printf("hash mod N, 4 -> 5 shards : %4.1f%% of keys move%n",
                100 * movedFraction(new HashModPartitioner(4), new HashModPartitioner(5)));
        SlotPartitioner before = new SlotPartitioner(1024, 4);
        SlotPartitioner after = new SlotPartitioner(1024, 4);
        int slotsMoved = after.addNode();
        System.out.printf("1,024 slots, 4 -> 5 nodes : %4.1f%% of keys move (%d slots), %s%n",
                100 * movedFraction(before, after), slotsMoved, after);
    }

    /** Max shard load divided by the mean: 1.0 is perfectly even. */
    public static double skew(int[] load) {
        double mean = Arrays.stream(load).average().orElse(0);
        return Arrays.stream(load).max().orElse(0) / mean;
    }

    static void sequentialKeys() {
        header("2. The last 10,000 inserts with time-ordered ids (ids 0..99,999 so far), 4 shards");
        Partitioner range = new RangePartitioner(0, KEYS, 4);
        Partitioner hash = new HashModPartitioner(4);
        int[] rangeLoad = new int[4];
        int[] hashLoad = new int[4];
        for (long id = KEYS - 10_000; id < KEYS; id++) {
            rangeLoad[range.shardFor(id)]++;
            hashLoad[hash.shardFor(id)]++;
        }
        System.out.println("range : " + Arrays.toString(rangeLoad) + "  every new id is in the last range");
        System.out.println("hash  : " + Arrays.toString(hashLoad));
    }

    static void rangeQueries() {
        header("3. Range query: ids 40,000..40,999 over 4 shards");
        RangePartitioner range = new RangePartitioner(0, KEYS, 4);
        HashModPartitioner hash = new HashModPartitioner(4);
        long hashShards = java.util.stream.LongStream.range(40_000, 41_000).mapToInt(hash::shardFor).distinct().count();
        System.out.println("range partitioning: shards " + range.shardsFor(40_000, 41_000));
        System.out.println("hash partitioning : " + hashShards + " shards (scatter-gather)");
    }

    /** Request load per shard when {@code hotShare} of 100,000 writes hit one key; {@code salt} spreads that key over N sub-keys. */
    public static int[] hotKeyLoad(int shards, double hotShare, int salt) {
        HashModPartitioner p = new HashModPartitioner(shards);
        Random rnd = new Random(9);
        int[] load = new int[shards];
        LongUnaryOperator saltedKey = hot -> salt <= 1 ? hot : hot * 1_000 + rnd.nextInt(salt);
        for (int i = 0; i < 100_000; i++) {
            long key = rnd.nextDouble() < hotShare ? saltedKey.applyAsLong(42) : 1_000_000 + rnd.nextInt(1_000_000);
            load[p.shardFor(key)]++;
        }
        return load;
    }

    static void hotKey() {
        header("4. A celebrity key gets 30% of writes, 8 shards");
        int[] plain = hotKeyLoad(8, 0.30, 1);
        int[] salted = hotKeyLoad(8, 0.30, 8);
        System.out.printf("unsalted      : %s  max/mean %.2f%n", Arrays.toString(plain), skew(plain));
        System.out.printf("salted (x8)   : %s  max/mean %.2f  (reads of key 42 now fan out to 8 sub-keys)%n",
                Arrays.toString(salted), skew(salted));
    }

    static void queryRouting() {
        header("5. Orders sharded by customer id, 8 shards, 50,000 orders");
        ShardedOrders orders = load(new HashModPartitioner(8));
        orders.shardsContacted = 0;
        orders.byCustomer(77);
        System.out.println("orders of customer 77         : " + orders.shardsContacted + " shard");
        orders.shardsContacted = 0;
        orders.byOrderIdScatterGather(12_345);
        System.out.println("order 12345, scatter-gather   : " + orders.shardsContacted + " shards");
        orders.shardsContacted = 0;
        orders.byOrderIdViaGlobalIndex(12_345);
        System.out.println("order 12345, global index     : " + orders.shardsContacted + " (index partition + 1 shard)");
        orders.shardsContacted = 0;
        orders.totalRevenue();
        System.out.println("total revenue                 : " + orders.shardsContacted + " shards (every aggregate fans out)");
    }

    public static ShardedOrders load(Partitioner p) {
        ShardedOrders orders = new ShardedOrders(p);
        Random rnd = new Random(11);
        for (long id = 1; id <= 50_000; id++) {
            orders.insert(new ShardedOrders.Order(id, 1 + rnd.nextInt(5_000), 100 + rnd.nextInt(10_000)));
        }
        return orders;
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
