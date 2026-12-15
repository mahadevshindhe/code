package com.sysdesign.sharding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Orders sharded by customer id, so one customer's orders live together and "my orders" is a
 * single-shard query. Looking an order up by its own id then needs either scatter-gather or a
 * global secondary index (orderId -> customerId), itself a sharded table updated on every write.
 */
public final class ShardedOrders {

    public record Order(long orderId, long customerId, long amountCents) {
    }

    private final Partitioner partitioner;
    private final List<Map<Long, List<Order>>> shards = new ArrayList<>();
    private final Map<Long, Long> globalOrderIndex = new HashMap<>();

    public long shardsContacted;

    public ShardedOrders(Partitioner partitioner) {
        this.partitioner = partitioner;
        for (int i = 0; i < partitioner.shardCount(); i++) {
            shards.add(new HashMap<>());
        }
    }

    /** In production the index write is a second shard: a distributed transaction, or async (eventually consistent). */
    public void insert(Order o) {
        shards.get(partitioner.shardFor(o.customerId())).computeIfAbsent(o.customerId(), k -> new ArrayList<>()).add(o);
        globalOrderIndex.put(o.orderId(), o.customerId());
    }

    /** The shard key is in the predicate: one shard. */
    public List<Order> byCustomer(long customerId) {
        shardsContacted++;
        return shards.get(partitioner.shardFor(customerId)).getOrDefault(customerId, List.of());
    }

    /** No shard key: ask every shard and merge (a local secondary index on each shard keeps each probe cheap). */
    public Optional<Order> byOrderIdScatterGather(long orderId) {
        Optional<Order> found = Optional.empty();
        for (Map<Long, List<Order>> shard : shards) {
            shardsContacted++;
            for (List<Order> orders : shard.values()) {
                for (Order o : orders) {
                    if (o.orderId() == orderId) {
                        found = Optional.of(o);
                    }
                }
            }
        }
        return found;
    }

    /** Global index: one lookup to find the customer, then one shard. */
    public Optional<Order> byOrderIdViaGlobalIndex(long orderId) {
        shardsContacted++; // the index partition
        Long customerId = globalOrderIndex.get(orderId);
        if (customerId == null) {
            return Optional.empty();
        }
        return byCustomer(customerId).stream().filter(o -> o.orderId() == orderId).findFirst();
    }

    /** Aggregates always fan out; each shard computes a partial sum, the router adds them. */
    public long totalRevenue() {
        long total = 0;
        for (Map<Long, List<Order>> shard : shards) {
            shardsContacted++;
            total += shard.values().stream().flatMap(List::stream).mapToLong(Order::amountCents).sum();
        }
        return total;
    }

    public int[] ordersPerShard() {
        int[] counts = new int[shards.size()];
        for (int i = 0; i < shards.size(); i++) {
            counts[i] = shards.get(i).values().stream().mapToInt(List::size).sum();
        }
        return counts;
    }
}
