package com.trees.labs;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Log-structured merge tree, in memory. Writes go to a sorted memtable; full memtables become immutable runs; reads
 * check newest first; compaction merges runs.
 * shortcut: no write-ahead log, files or Bloom filters, add them if you need durability or fast misses.
 */
public final class Lab18LsmTree {

    private final int memtableLimit;
    private final int maxRuns;
    private NavigableMap<String, Optional<String>> memtable = new TreeMap<>(); // Optional.empty() is a tombstone
    private final Deque<NavigableMap<String, Optional<String>>> runs = new ArrayDeque<>(); // newest first

    public Lab18LsmTree(int memtableLimit, int maxRuns) {
        this.memtableLimit = memtableLimit;
        this.maxRuns = maxRuns;
    }

    public void put(String key, String value) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Runs are immutable, so a delete is a write too. */
    public void delete(String key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** The newest value, or null if the key is absent or deleted. */
    public String get(String key) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Live entries with from <= key <= to. */
    public NavigableMap<String, String> scan(String from, String to) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Turns the memtable into the newest run, then compacts if there are more than maxRuns. */
    public void flush() {
        throw new UnsupportedOperationException("TODO");
    }

    /** Merges all runs into one. Nothing older remains, so tombstones can be dropped. */
    public void compact() {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: used by the tests. */
    int runCount() {
        return runs.size();
    }

    /** Given: entries in all runs, counting old versions and tombstones. Used by the tests. */
    int storedEntries() {
        return runs.stream().mapToInt(NavigableMap::size).sum();
    }
}
