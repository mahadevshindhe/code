package com.sysdesign.indexing;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class IndexingTest {

    @Test
    void bplusTreeMatchesTreeMapOnRandomInserts() {
        BPlusTree<Integer, Integer> tree = new BPlusTree<>(4);
        TreeMap<Integer, Integer> expected = new TreeMap<>();
        for (int k : IndexingDemo.shuffled(5_000, 1)) {
            tree.put(k % 3_000, k);       // duplicates overwrite
            expected.put(k % 3_000, k);
        }
        assertEquals(expected.size(), tree.size());
        for (int k = 0; k < 3_000; k++) {
            assertEquals(expected.get(k), tree.get(k));
        }
        assertNull(tree.get(-1));
        assertEquals(List.copyOf(expected.subMap(100, 900).values()), tree.range(100, 900));
        assertTrue(tree.splits > 0);
    }

    @Test
    void bplusTreeStaysShallow() {
        BPlusTree<Integer, Integer> tree = new BPlusTree<>(100);
        IntStream.range(0, 100_000).forEach(k -> tree.put(k, k));
        assertTrue(tree.height() <= 4, "fan-out 100: 100^3 > 100,000");
        tree.pageReads = 0;
        tree.get(54_321);
        assertEquals(tree.height(), tree.pageReads, "one page per level");
    }

    @Test
    void lsmReturnsNewestValueAndHonoursTombstones() {
        LsmTree lsm = new LsmTree(2, true);
        lsm.put("a", "1");
        lsm.put("b", "1");   // flush -> SSTable 1
        lsm.put("a", "2");
        lsm.delete("b");     // flush -> SSTable 2
        lsm.put("c", "1");
        assertEquals(2, lsm.sstableCount());
        assertEquals("2", lsm.get("a"));
        assertNull(lsm.get("b"), "tombstone in a newer SSTable shadows the old value");
        assertEquals("1", lsm.get("c"));

        lsm.flush();
        lsm.compact();
        assertEquals(1, lsm.sstableCount());
        assertEquals("2", lsm.get("a"));
        assertNull(lsm.get("b"));
        assertTrue(lsm.writeAmplification() > 1, "compaction rewrites data already on disk");
    }

    @Test
    void bloomFiltersSkipMostSstablesOnMisses() {
        LsmTree lsm = new LsmTree(100, true);
        for (int i = 0; i < 10_000; i++) {
            lsm.put("key-" + i, "v");
        }
        for (int i = 0; i < 1_000; i++) {
            assertNull(lsm.get("absent-" + i));
        }
        long probes = lsm.sstablesSearched + lsm.bloomSkips;
        assertEquals(100 * 1_000, probes);
        assertTrue(lsm.sstablesSearched < probes * 0.05, "1% target rate, generous margin");
    }

    @Test
    void bloomFilterHasNoFalseNegatives() {
        BloomFilter f = new BloomFilter(1_000, 0.01);
        IntStream.range(0, 1_000).forEach(i -> f.add("k" + i));
        IntStream.range(0, 1_000).forEach(i -> assertTrue(f.mightContain("k" + i)));
        assertEquals(7, f.hashCount(), "k = m/n * ln 2 for 1%");
    }

    @Test
    void compositeIndexFollowsTheLeftmostPrefixRule() {
        CompositeIndex idx = new CompositeIndex();
        idx.add(new CompositeIndex.Row(1, "in", "pune"));
        idx.add(new CompositeIndex.Row(2, "in", "delhi"));
        idx.add(new CompositeIndex.Row(3, "us", "pune"));   // a Pune in another country
        idx.add(new CompositeIndex.Row(4, "in", "pune"));

        assertEquals(List.of(1, 4), idx.byCountryAndCity("in", "pune"));
        assertEquals(2, idx.entriesExamined);

        idx.entriesExamined = 0;
        assertEquals(List.of(2, 1, 4), idx.byCountry("in"));
        assertEquals(3, idx.entriesExamined);

        idx.entriesExamined = 0;
        assertEquals(List.of(1, 4, 3), idx.byCity("pune"));
        assertEquals(4, idx.entriesExamined, "every entry");
    }
}
