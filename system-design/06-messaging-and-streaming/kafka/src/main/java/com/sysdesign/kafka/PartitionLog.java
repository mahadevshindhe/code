package com.sysdesign.kafka;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One Kafka partition: an append-only log where every record gets the next offset. Offsets never
 * change and are never reused; retention and compaction delete records, which leaves gaps (and moves
 * the log start offset) but keeps every surviving record at its original offset.
 */
public final class PartitionLog {

    /** A stored record. A null value is a tombstone: "delete this key" for compacted topics. */
    public record Record(long offset, String key, String value, long timestamp) {
    }

    private List<Record> records = new ArrayList<>();
    private long nextOffset;

    public long append(String key, String value, long timestamp) {
        records.add(new Record(nextOffset, key, value, timestamp));
        return nextOffset++;
    }

    /** Up to {@code max} records with offset >= {@code fromOffset}. */
    public List<Record> read(long fromOffset, int max) {
        List<Record> out = new ArrayList<>();
        for (Record r : records) {
            if (r.offset() >= fromOffset && out.size() < max) {
                out.add(r);
            }
        }
        return out;
    }

    /** The offset the next record will get ("high watermark" here, as there is no replication). */
    public long endOffset() {
        return nextOffset;
    }

    /** The oldest offset still stored. A consumer whose position is below it has lost data. */
    public long startOffset() {
        return records.isEmpty() ? nextOffset : records.get(0).offset();
    }

    /**
     * Time-based retention (retention.ms): drop records older than {@code now - retentionMs}.
     * shortcut: Kafka deletes whole closed segments, not single records, so real retention is coarser.
     */
    public int enforceRetention(long now, long retentionMs) {
        int before = records.size();
        records.removeIf(r -> r.timestamp() < now - retentionMs);
        return before - records.size();
    }

    /** Log compaction (cleanup.policy=compact): keep only the latest record per key, then drop tombstones. */
    public int compact() {
        Map<String, Long> latest = new HashMap<>();
        records.forEach(r -> latest.put(r.key(), r.offset()));
        int before = records.size();
        records = new ArrayList<>(records.stream()
                .filter(r -> latest.get(r.key()) == r.offset() && r.value() != null)
                .toList());
        return before - records.size();
    }

    public int size() {
        return records.size();
    }
}
