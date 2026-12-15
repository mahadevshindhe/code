package com.sysdesign.indexing;

import java.util.Random;

/** Runs every indexing scenario in order. */
public class IndexingDemo {

    public static void main(String[] args) {
        btreeFanOut();
        btreeRangeScan();
        lsmReadsAndCompaction();
        compositeIndex();
    }

    static void btreeFanOut() {
        header("1. B+ tree height: page reads per lookup for 1,000,000 keys");
        int[] shuffled = shuffled(1_000_000, 7);
        for (int fanOut : new int[]{4, 16, 100, 400}) {
            BPlusTree<Integer, Integer> tree = new BPlusTree<>(fanOut);
            for (int k : shuffled) {
                tree.put(k, k);
            }
            tree.pageReads = 0;
            for (int i = 0; i < 1_000; i++) {
                tree.get(shuffled[i]);
            }
            System.out.printf("%3d keys/page -> height %d, %.1f page reads per lookup%n",
                    fanOut, tree.height(), tree.pageReads / 1_000.0);
        }
        System.out.println("(a binary search tree would need about 20 reads: log2 of 1,000,000)");
    }

    static void btreeRangeScan() {
        header("2. Range scan: descend once, then walk the leaf chain");
        BPlusTree<Integer, Integer> tree = new BPlusTree<>(100);
        for (int k : shuffled(1_000_000, 7)) {
            tree.put(k, k);
        }
        for (int width : new int[]{10, 1_000, 100_000}) {
            tree.pageReads = 0;
            int n = tree.range(500_000, 500_000 + width).size();
            System.out.printf("%,7d keys -> %,5d page reads%n", n, tree.pageReads);
        }
    }

    static void lsmReadsAndCompaction() {
        header("3. LSM tree: 200,000 writes over 20,000 keys, memtable of 2,000 entries");
        for (boolean bloom : new boolean[]{false, true}) {
            LsmTree lsm = new LsmTree(2_000, bloom);
            Random rnd = new Random(3);
            for (int i = 0; i < 200_000; i++) {
                lsm.put("key-" + rnd.nextInt(20_000), "v" + i);
            }
            lsm.flush();
            int sstables = lsm.sstableCount();
            readMisses(lsm);
            System.out.printf("bloom=%-5s %3d SSTables, 1,000 reads of absent keys searched %,7d SSTables (%,d skipped by bloom)%n",
                    bloom, sstables, lsm.sstablesSearched, lsm.bloomSkips);
            if (bloom) {
                lsm.compact();
                readMisses(lsm);
                System.out.printf("after compact: %d SSTable, write amplification %.2f (each entry written %.2f times)%n",
                        lsm.sstableCount(), lsm.writeAmplification(), lsm.writeAmplification());
            }
        }
    }

    private static void readMisses(LsmTree lsm) {
        lsm.sstablesSearched = 0;
        lsm.bloomSkips = 0;
        for (int i = 0; i < 1_000; i++) {
            lsm.get("absent-" + i);
        }
    }

    static void compositeIndex() {
        header("4. Composite index (country, city) over 100,000 rows: the leftmost-prefix rule");
        CompositeIndex idx = new CompositeIndex();
        Random rnd = new Random(5);
        for (int id = 0; id < 100_000; id++) {
            int country = rnd.nextInt(20);
            idx.add(new CompositeIndex.Row(id, "c" + country, "c" + country + "-city" + rnd.nextInt(25)));
        }
        idx.entriesExamined = 0;
        int a = idx.byCountryAndCity("c3", "c3-city7").size();
        System.out.printf("country = ? AND city = ? -> %,6d rows, %,7d entries examined%n", a, idx.entriesExamined);
        idx.entriesExamined = 0;
        int b = idx.byCountry("c3").size();
        System.out.printf("country = ?              -> %,6d rows, %,7d entries examined%n", b, idx.entriesExamined);
        idx.entriesExamined = 0;
        int c = idx.byCity("c3-city7").size();
        System.out.printf("city = ?                 -> %,6d rows, %,7d entries examined (no leading column)%n", c, idx.entriesExamined);
    }

    static int[] shuffled(int n, long seed) {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) {
            a[i] = i;
        }
        Random rnd = new Random(seed);
        for (int i = n - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            int t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
        return a;
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
