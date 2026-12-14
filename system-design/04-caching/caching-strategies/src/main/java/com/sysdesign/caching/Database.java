package com.sysdesign.caching;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** The system of record. Counts every round trip, which is what a cache exists to save. */
public final class Database {

    private final Map<String, String> rows = new ConcurrentHashMap<>();
    private final AtomicLong reads = new AtomicLong();
    private final AtomicLong writeRoundTrips = new AtomicLong();
    private final AtomicLong rowsWritten = new AtomicLong();

    public String read(String key) {
        reads.incrementAndGet();
        return rows.get(key);
    }

    public void write(String key, String value) {
        writeRoundTrips.incrementAndGet();
        rowsWritten.incrementAndGet();
        rows.put(key, value);
    }

    /** One round trip for many rows (JDBC batch, multi-row upsert). */
    public void writeAll(Map<String, String> batch) {
        if (batch.isEmpty()) {
            return;
        }
        writeRoundTrips.incrementAndGet();
        rowsWritten.addAndGet(batch.size());
        rows.putAll(batch);
    }

    /** Test and demo setup: bypasses the counters. */
    public void seed(String key, String value) {
        rows.put(key, value);
    }

    public String peek(String key) {
        return rows.get(key);
    }

    public long reads() {
        return reads.get();
    }

    public long writeRoundTrips() {
        return writeRoundTrips.get();
    }

    public long rowsWritten() {
        return rowsWritten.get();
    }
}
