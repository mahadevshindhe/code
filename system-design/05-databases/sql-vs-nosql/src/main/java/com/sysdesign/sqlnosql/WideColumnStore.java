package com.sysdesign.sqlnosql;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Wide-column model (Cassandra style), one table per query:
 * {@code orders_by_customer (customer_id, order_date, order_id, summary) PRIMARY KEY ((customer_id), order_date, order_id)
 * WITH CLUSTERING ORDER BY (order_date DESC)}. Reads by partition key are one seek; any other
 * predicate scans every partition, which is what {@code ALLOW FILTERING} means.
 */
public final class WideColumnStore {

    /** Clustering key: newest first, then order id. */
    public record Clustering(LocalDate date, long orderId) {
        static final Comparator<Clustering> NEWEST_FIRST =
                Comparator.comparing(Clustering::date).reversed().thenComparingLong(Clustering::orderId);
    }

    private final Map<Long, NavigableMap<Clustering, String>> partitions = new HashMap<>();

    public long partitionsRead;
    public long cellsRead;

    /** Writes are blind upserts: no read-before-write, which is why they are cheap. */
    public void put(long customerId, LocalDate date, long orderId, String summary) {
        partitions.computeIfAbsent(customerId, k -> new TreeMap<>(Clustering.NEWEST_FIRST))
                .merge(new Clustering(date, orderId), summary, (a, b) -> a + "; " + b);
    }

    /** SELECT summary FROM orders_by_customer WHERE customer_id = ? LIMIT ?: one partition, already sorted. */
    public List<String> latestOrders(long customerId, int limit) {
        partitionsRead++;
        List<String> out = new ArrayList<>();
        for (String s : partitions.getOrDefault(customerId, new TreeMap<>()).values()) {
            if (out.size() == limit) {
                break;
            }
            cellsRead++;
            out.add(s);
        }
        return out;
    }

    /** A query the table was not designed for: every partition on every node is read. */
    public List<String> ordersMentioning(String productName) {
        List<String> out = new ArrayList<>();
        for (NavigableMap<Clustering, String> p : partitions.values()) {
            partitionsRead++;
            for (String s : p.values()) {
                cellsRead++;
                if ((s + ",").contains(" x " + productName + ",")) { // exact name, not product-50
                    out.add(s);
                }
            }
        }
        return out;
    }

    public int partitionCount() {
        return partitions.size();
    }
}
