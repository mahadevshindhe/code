package com.sysdesign.kafka;

import java.util.List;
import java.util.stream.Collectors;

/** Runs every Kafka scenario in order. */
public class KafkaDemo {

    public static void main(String[] args) {
        keyOrdering();
        consumerGroupScaling();
        rebalanceRedelivery();
        replayAndLag();
        retentionAndCompaction();
        repartitioning();
    }

    static void keyOrdering() {
        header("1. Ordering is per partition: all events of one order key land in one partition");
        Topic orders = new Topic("orders", 3);
        for (String order : List.of("order-1", "order-2", "order-3")) {
            for (String step : List.of("created", "paid", "shipped")) {
                var md = orders.send(order, order + ":" + step, 0);
                System.out.printf("%-8s %-8s -> partition %d offset %d%n", order, step, md.partition(), md.offset());
            }
        }
    }

    static void consumerGroupScaling() {
        header("2. A group scales out only up to the partition count (6 partitions)");
        Topic t = new Topic("clicks", 6);
        ConsumerGroup g = new ConsumerGroup(t);
        for (int i = 1; i <= 8; i++) {
            g.join("c" + i);
            if (i == 1 || i == 2 || i == 3 || i == 6 || i == 8) {
                System.out.println(i + " consumer(s): " + g.assignment());
            }
        }
        System.out.println("c7 and c8 own nothing: idle until someone leaves");
    }

    static void rebalanceRedelivery() {
        header("3. A consumer dies after processing but before committing: the records come back");
        Topic t = new Topic("payments", 2);
        for (int i = 0; i < 4; i++) {
            t.send("acct-" + i, "pay#" + i, 0);
        }
        ConsumerGroup g = new ConsumerGroup(t);
        g.join("c1");
        g.join("c2");
        System.out.println("c1 processed " + values(g.poll("c1", 10)) + " and crashed before commit");
        g.leave("c1");
        System.out.println("rebalance (generation " + g.generation() + "), c2 now owns " + g.assignment().get("c2"));
        System.out.println("c2 polls " + values(g.poll("c2", 10)) + "  -> at-least-once: duplicates for c1's records");
        g.commit("c2");
    }

    static void replayAndLag() {
        header("4. Lag and replay: the log is kept after consumption, so a group can rewind");
        Topic t = new Topic("events", 2);
        for (int i = 0; i < 10; i++) {
            t.send("k" + i, "e" + i, 0);
        }
        ConsumerGroup g = new ConsumerGroup(t);
        g.join("c1");
        System.out.println("lag before consuming: " + g.lag());
        g.poll("c1", 100);
        g.commit("c1");
        System.out.println("lag after commit: " + g.lag());
        g.resetToEarliest();
        System.out.println("after reset-offsets --to-earliest, lag: " + g.lag() + " (replay a bug-fixed consumer, rebuild a read model)");
    }

    static void retentionAndCompaction() {
        header("5. Retention (delete old data) vs compaction (keep latest value per key)");
        PartitionLog log = new PartitionLog();
        for (int day = 0; day < 10; day++) {
            log.append("k" + day, "v" + day, day * 86_400_000L);
        }
        int deleted = log.enforceRetention(10 * 86_400_000L, 7 * 86_400_000L);
        System.out.println("retention.ms=7d deleted " + deleted + ", log now starts at offset " + log.startOffset());

        PartitionLog profiles = new PartitionLog();
        profiles.append("user-1", "name=Ann", 0);
        profiles.append("user-2", "name=Bob", 0);
        profiles.append("user-1", "name=Anna", 0);
        profiles.append("user-2", null, 0); // tombstone: user-2 deleted (GDPR erasure)
        profiles.compact();
        System.out.println("compacted: " + profiles.read(0, 10) + " -> a changelog table you can rebuild state from");
    }

    static void repartitioning() {
        header("6. Adding partitions moves keys: per-key ordering breaks across the change");
        long moved = List.of("order-1", "order-2", "order-3", "order-4", "order-5", "order-6").stream()
                .filter(k -> Topic.partitionFor(k, 3) != Topic.partitionFor(k, 4))
                .count();
        System.out.println("3 -> 4 partitions: " + moved + " of 6 keys change partition. Size partitions up front.");
    }

    private static String values(List<PartitionLog.Record> records) {
        return records.stream().map(PartitionLog.Record::value).collect(Collectors.joining(",", "[", "]"));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
