package com.sysdesign.indexing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Log-structured merge tree (RocksDB, Cassandra, LevelDB): writes go to a sorted in-memory memtable,
 * which is flushed as an immutable sorted file (SSTable). Reads check the memtable, then SSTables
 * newest first. Compaction merges SSTables to bound read cost, at the price of rewriting data.
 * The write-ahead log that makes the memtable durable is left out.
 */
public final class LsmTree {

    private static final String TOMBSTONE = "\u0000tombstone";

    /** An immutable, sorted run on "disk". */
    static final class SsTable {
        final String[] keys;
        final String[] values;
        final BloomFilter bloom;

        SsTable(TreeMap<String, String> data) {
            keys = data.keySet().toArray(String[]::new);
            values = data.values().toArray(String[]::new);
            bloom = new BloomFilter(keys.length, 0.01);
            for (String key : keys) {
                bloom.add(key);
            }
        }

        String get(String key) {
            int i = Arrays.binarySearch(keys, key);
            return i >= 0 ? values[i] : null;
        }
    }

    private final int memtableLimit;
    private final boolean useBloomFilters;
    private TreeMap<String, String> memtable = new TreeMap<>();
    private final List<SsTable> sstables = new ArrayList<>(); // newest first

    public long userWrites;
    public long entriesWrittenToDisk;
    public long sstablesSearched;
    public long bloomSkips;

    public LsmTree(int memtableLimit, boolean useBloomFilters) {
        this.memtableLimit = memtableLimit;
        this.useBloomFilters = useBloomFilters;
    }

    public void put(String key, String value) {
        userWrites++;
        memtable.put(key, value); // no read before write: this is why LSM writes are cheap
        if (memtable.size() >= memtableLimit) {
            flush();
        }
    }

    /** Deletes are writes too: a tombstone shadows older values until compaction drops it. */
    public void delete(String key) {
        put(key, TOMBSTONE);
    }

    public String get(String key) {
        String v = memtable.get(key);
        if (v != null) {
            return live(v);
        }
        for (SsTable t : sstables) {
            if (useBloomFilters && !t.bloom.mightContain(key)) {
                bloomSkips++;
                continue;
            }
            sstablesSearched++;
            v = t.get(key);
            if (v != null) {
                return live(v);
            }
        }
        return null;
    }

    public void flush() {
        if (memtable.isEmpty()) {
            return;
        }
        sstables.add(0, new SsTable(memtable));
        entriesWrittenToDisk += memtable.size();
        memtable = new TreeMap<>();
    }

    /** Full compaction: merge every SSTable into one, newest value wins, tombstones dropped. */
    public void compact() {
        TreeMap<String, String> merged = new TreeMap<>();
        for (int i = sstables.size() - 1; i >= 0; i--) { // oldest first so newer values overwrite
            SsTable t = sstables.get(i);
            for (int j = 0; j < t.keys.length; j++) {
                merged.put(t.keys[j], t.values[j]);
            }
        }
        merged.values().removeIf(TOMBSTONE::equals); // safe only because this merges every run
        sstables.clear();
        if (!merged.isEmpty()) {
            sstables.add(new SsTable(merged));
            entriesWrittenToDisk += merged.size();
        }
    }

    public int sstableCount() {
        return sstables.size();
    }

    /** Disk entries written per user write. */
    public double writeAmplification() {
        return userWrites == 0 ? 0 : (double) entriesWrittenToDisk / userWrites;
    }

    public Map<String, String> memtableView() {
        return Map.copyOf(memtable);
    }

    private static String live(String v) {
        return TOMBSTONE.equals(v) ? null : v;
    }
}
