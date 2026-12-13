package com.jdktools.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class BoundedCacheTest {

    @Test
    void lruCacheNeverGrowsPastItsLimitAndEvictsLeastRecentlyUsed() {
        Map<Long, String> cache = MemoryLeakDemo.boundedLru(3);
        cache.put(1L, "a");
        cache.put(2L, "b");
        cache.put(3L, "c");
        cache.get(1L);        // 1 is now most recently used
        cache.put(4L, "d");   // evicts 2
        assertEquals(3, cache.size());
        assertTrue(cache.containsKey(1L));
        assertFalse(cache.containsKey(2L));
    }
}
