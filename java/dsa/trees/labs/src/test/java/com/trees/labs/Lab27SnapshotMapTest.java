package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

class Lab27SnapshotMapTest {
    @Test
    void behavesLikeTreeMap() {
        Random random = new Random(1);
        TreeMap<Integer, Integer> expected = new TreeMap<>();
        Lab27SnapshotMap<Integer, Integer> map = new Lab27SnapshotMap<>();
        for (int i = 0; i < 5_000; i++) {
            int key = random.nextInt(200);
            if (random.nextInt(3) > 0) {
                map.put(key, i);
                expected.put(key, i);
            } else {
                map.remove(key);
                expected.remove(key);
            }
            int probe = random.nextInt(200);
            assertEquals(expected.get(probe), map.get(probe));
        }
        assertEquals(new ArrayList<>(expected.keySet()), map.snapshot().keys());
    }

    @Test
    void aSnapshotNeverChanges() {
        Lab27SnapshotMap<String, Integer> map = new Lab27SnapshotMap<>();
        map.put("a", 1);
        map.put("b", 2);
        Lab27SnapshotMap.Snapshot<String, Integer> before = map.snapshot();
        map.put("a", 99);
        map.remove("b");
        map.put("c", 3);
        assertEquals(List.of("a", "b"), before.keys());
        assertEquals(1, before.get("a"));
        assertEquals(List.of("a", "c"), map.snapshot().keys());
    }

    @Test
    void concurrentWritersLoseNothing() throws Exception {
        int writers = 4;
        int each = 5_000;
        Lab27SnapshotMap<Integer, Integer> map = new Lab27SnapshotMap<>();
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(writers)) {
            List<Future<?>> done = new ArrayList<>();
            for (int w = 0; w < writers; w++) {
                int offset = w;
                done.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < each; i++) map.put(i * writers + offset, i);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : done) f.get();
        }
        assertEquals(writers * each, map.snapshot().keys().size());
    }
}
