package com.sysdesign.kafka;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A consumer group reading one topic. Each partition is owned by exactly one member, so a group scales
 * out only up to the partition count. Progress is the committed offset per partition (in Kafka, the
 * __consumer_offsets topic). After a rebalance, a partition's new owner resumes from the last commit,
 * so anything processed but not committed is delivered again.
 */
public final class ConsumerGroup {

    private final Topic topic;
    private final List<String> members = new ArrayList<>();
    private final Map<Integer, String> owner = new HashMap<>();
    private final Map<Integer, Long> position = new HashMap<>();
    private final Map<Integer, Long> committed = new HashMap<>();
    private int generation;

    public ConsumerGroup(Topic topic) {
        this.topic = topic;
    }

    public void join(String member) {
        members.add(member);
        rebalance();
    }

    /** A member left cleanly or was kicked out after session.timeout.ms / max.poll.interval.ms. */
    public void leave(String member) {
        members.remove(member);
        rebalance();
    }

    /** Range-style assignment, as eager rebalancing: every partition is revoked and reassigned. */
    private void rebalance() {
        generation++;
        owner.clear();
        position.clear(); // uncommitted progress is lost: the new owner starts from the committed offset
        if (members.isEmpty()) {
            return;
        }
        // RangeAssignor: P / M partitions each, the first P % M members get one extra
        int base = topic.partitionCount() / members.size();
        int extra = topic.partitionCount() % members.size();
        int p = 0;
        for (int i = 0; i < members.size(); i++) {
            for (int n = 0; n < base + (i < extra ? 1 : 0); n++) {
                owner.put(p++, members.get(i));
            }
        }
    }

    public Map<String, List<Integer>> assignment() {
        Map<String, List<Integer>> out = new LinkedHashMap<>();
        members.forEach(m -> out.put(m, new ArrayList<>()));
        owner.forEach((p, m) -> out.get(m).add(p));
        return out;
    }

    /** Fetches up to {@code maxPerPartition} records from each partition the member owns. */
    public List<PartitionLog.Record> poll(String member, int maxPerPartition) {
        List<PartitionLog.Record> out = new ArrayList<>();
        for (var e : owner.entrySet()) {
            if (!e.getValue().equals(member)) {
                continue;
            }
            int p = e.getKey();
            PartitionLog log = topic.partition(p);
            // auto.offset.reset=earliest; a position below the log start means retention deleted unread data
            long from = Math.max(position.getOrDefault(p, committed.getOrDefault(p, 0L)), log.startOffset());
            List<PartitionLog.Record> batch = log.read(from, maxPerPartition);
            out.addAll(batch);
            if (!batch.isEmpty()) {
                position.put(p, batch.get(batch.size() - 1).offset() + 1);
            }
        }
        return out;
    }

    /** commitSync(): store the member's current positions as the group's committed offsets. */
    public void commit(String member) {
        position.forEach((p, off) -> {
            if (member.equals(owner.get(p))) {
                committed.put(p, off);
            }
        });
    }

    /** Replay: reset committed offsets to the start (kafka-consumer-groups --reset-offsets --to-earliest). */
    public void resetToEarliest() {
        for (int p = 0; p < topic.partitionCount(); p++) {
            committed.put(p, topic.partition(p).startOffset());
        }
        position.clear();
    }

    /** Consumer lag: records written but not yet committed by the group. The key scaling metric. */
    public long lag() {
        long lag = 0;
        for (int p = 0; p < topic.partitionCount(); p++) {
            lag += topic.partition(p).endOffset() - committed.getOrDefault(p, 0L);
        }
        return lag;
    }

    public int generation() {
        return generation;
    }
}
