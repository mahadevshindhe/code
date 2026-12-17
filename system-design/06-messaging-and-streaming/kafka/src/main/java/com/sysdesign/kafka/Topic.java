package com.sysdesign.kafka;

import java.util.ArrayList;
import java.util.List;

/** A topic is a set of partition logs. The producer picks the partition from the record key. */
public final class Topic {

    public record RecordMetadata(int partition, long offset) {
    }

    private final String name;
    private final List<PartitionLog> partitions = new ArrayList<>();
    private int roundRobin;

    public Topic(String name, int partitionCount) {
        this.name = name;
        for (int i = 0; i < partitionCount; i++) {
            partitions.add(new PartitionLog());
        }
    }

    /**
     * Same key, same partition: that is the only ordering Kafka gives you.
     * shortcut: Kafka's default partitioner uses murmur2 on the serialized key; String.hashCode shows the same idea.
     */
    public static int partitionFor(String key, int partitionCount) {
        return (key.hashCode() & Integer.MAX_VALUE) % partitionCount;
    }

    public RecordMetadata send(String key, String value, long timestamp) {
        // null key: spread the load (Kafka 2.4+ uses a "sticky" partitioner that fills one batch at a time)
        int p = key == null ? roundRobin++ % partitions.size() : partitionFor(key, partitions.size());
        return new RecordMetadata(p, partitions.get(p).append(key, value, timestamp));
    }

    public PartitionLog partition(int p) {
        return partitions.get(p);
    }

    public int partitionCount() {
        return partitions.size();
    }

    public String name() {
        return name;
    }
}
