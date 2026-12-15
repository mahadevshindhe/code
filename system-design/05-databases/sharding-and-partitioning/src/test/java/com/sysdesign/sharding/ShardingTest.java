package com.sysdesign.sharding;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShardingTest {

    @Test
    void hashModMovesMostKeysWhenAShardIsAdded() {
        double moved = ShardingDemo.movedFraction(new HashModPartitioner(4), new HashModPartitioner(5));
        assertEquals(0.8, moved, 0.02, "N/(N+1) of the keys");
    }

    @Test
    void slotsMoveOnlyTheNewNodesShare() {
        SlotPartitioner before = new SlotPartitioner(1024, 4);
        SlotPartitioner after = new SlotPartitioner(1024, 4);
        int slotsMoved = after.addNode();
        assertEquals(204, slotsMoved, "1024 / 5");
        assertEquals(0.2, ShardingDemo.movedFraction(before, after), 0.02);
        int[] owned = after.slotsPerNode();
        assertEquals(1024, Arrays.stream(owned).sum());
        assertTrue(Arrays.stream(owned).max().getAsInt() - Arrays.stream(owned).min().getAsInt() <= 1, Arrays.toString(owned));
    }

    @Test
    void slotForAKeyNeverChanges() {
        SlotPartitioner p = new SlotPartitioner(1024, 4);
        int slot = p.slotFor(123);
        p.addNode();
        assertEquals(slot, p.slotFor(123));
    }

    @Test
    void sequentialIdsHitOneRangeShardButSpreadUnderHashing() {
        RangePartitioner range = new RangePartitioner(0, 100_000, 4);
        assertEquals(3, range.shardFor(99_999));
        assertEquals(3, range.shardFor(250_000), "ids beyond the last bound still go to the last shard");
        assertEquals(0, range.shardFor(-5));
        int[] hash = new int[4];
        for (long id = 90_000; id < 100_000; id++) {
            hash[new HashModPartitioner(4).shardFor(id)]++;
        }
        assertTrue(ShardingDemo.skew(hash) < 1.1);
    }

    @Test
    void rangeQueriesTouchOnlyOverlappingShards() {
        RangePartitioner range = new RangePartitioner(0, 100_000, 4); // bounds 0, 25k, 50k, 75k
        assertEquals(List.of(1), range.shardsFor(40_000, 41_000));
        assertEquals(List.of(1, 2), range.shardsFor(40_000, 60_000));
        assertEquals(List.of(1), range.shardsFor(40_000, 50_000), "upper bound is exclusive");
    }

    @Test
    void saltingSpreadsAHotKey() {
        double plain = ShardingDemo.skew(ShardingDemo.hotKeyLoad(8, 0.30, 1));
        double salted = ShardingDemo.skew(ShardingDemo.hotKeyLoad(8, 0.30, 8));
        assertTrue(plain > 2.5, "one shard takes the 30% plus its share of the rest: " + plain);
        assertTrue(salted < plain, plain + " -> " + salted);
    }

    @Test
    void routingCostsDependOnTheShardKey() {
        ShardedOrders orders = ShardingDemo.load(new HashModPartitioner(8));
        orders.shardsContacted = 0;
        assertFalse(orders.byCustomer(77).isEmpty());
        assertEquals(1, orders.shardsContacted);

        orders.shardsContacted = 0;
        var scatter = orders.byOrderIdScatterGather(12_345);
        assertEquals(8, orders.shardsContacted);

        orders.shardsContacted = 0;
        assertEquals(scatter, orders.byOrderIdViaGlobalIndex(12_345));
        assertEquals(2, orders.shardsContacted);

        assertEquals(50_000, Arrays.stream(orders.ordersPerShard()).sum());
    }
}
