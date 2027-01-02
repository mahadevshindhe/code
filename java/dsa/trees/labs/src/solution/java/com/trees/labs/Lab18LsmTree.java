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
        write(key, Optional.of(value));
    }

    /** Runs are immutable, so a delete is a write too. */
    public void delete(String key) {
        write(key, Optional.empty());
    }

    /** The newest value, or null if the key is absent or deleted. */
    public String get(String key) {
        Optional<String> found = memtable.get(key);
        Iterator<NavigableMap<String, Optional<String>>> older = runs.iterator();
        while (found == null && older.hasNext()) found = older.next().get(key);
        return found == null ? null : found.orElse(null);
    }

    /** Live entries with from <= key <= to. */
    public NavigableMap<String, String> scan(String from, String to) {
        NavigableMap<String, Optional<String>> merged = new TreeMap<>();
        runs.descendingIterator().forEachRemaining(run -> merged.putAll(run.subMap(from, true, to, true)));
        merged.putAll(memtable.subMap(from, true, to, true));
        NavigableMap<String, String> live = new TreeMap<>();
        merged.forEach((key, value) -> value.ifPresent(v -> live.put(key, v)));
        return live;
    }

    /** Turns the memtable into the newest run, then compacts if there are more than maxRuns. */
    public void flush() {
        if (memtable.isEmpty()) return;
        runs.addFirst(memtable);
        memtable = new TreeMap<>();
        if (runs.size() > maxRuns) compact();
    }

    /** Merges all runs into one. Nothing older remains, so tombstones can be dropped. */
    public void compact() {
        NavigableMap<String, Optional<String>> merged = new TreeMap<>();
        runs.descendingIterator().forEachRemaining(merged::putAll); // oldest first, so newer values win
        merged.values().removeIf(Optional::isEmpty);
        runs.clear();
        if (!merged.isEmpty()) runs.add(merged);
    }

    private void write(String key, Optional<String> value) {
        memtable.put(key, value);
        if (memtable.size() >= memtableLimit) flush();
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
