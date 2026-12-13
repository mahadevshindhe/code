package com.jdktools.memory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PROBLEM: classic heap leak. A static "session cache" stores every session forever.
 * Old gen grows after every full GC, GC runs more and more often, latency climbs, and
 * finally {@code java.lang.OutOfMemoryError: Java heap space}.
 *
 * DIAGNOSE:
 * <ol>
 *   <li>{@code jstat -gcutil <pid> 1s}: O (old gen %) keeps rising after each FGC. A healthy
 *       app returns to the same floor after GC; a leak has a rising floor.</li>
 *   <li>{@code jcmd <pid> GC.class_histogram} twice: {@code byte[]} and {@code HashMap$Node}
 *       counts only grow.</li>
 *   <li>{@code jcmd <pid> GC.heap_dump /tmp/heap.hprof}, or the automatic dump from
 *       {@code -XX:+HeapDumpOnOutOfMemoryError}. Open it in Eclipse MAT / VisualVM:
 *       the dominator tree shows {@code MemoryLeakDemo.SESSIONS} retaining ~all of the heap.</li>
 * </ol>
 *
 * FIX: bound the cache. Here an LRU {@link LinkedHashMap} with {@code removeEldestEntry};
 * in production use a cache library with size + TTL eviction (e.g. Caffeine).
 *
 * Run: java -Xmx128m -XX:+HeapDumpOnOutOfMemoryError -cp target/classes com.jdktools.memory.MemoryLeakDemo [fixed]
 */
public class MemoryLeakDemo {

    static final int SESSION_BYTES = 10 * 1024;

    // The leak: static, unbounded, never removed from.
    static final Map<Long, byte[]> SESSIONS = new HashMap<>();

    static <K, V> Map<K, V> boundedLru(int maxEntries) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxEntries;
            }
        };
    }

    public static void main(String[] args) throws InterruptedException {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));
        Map<Long, byte[]> sessions = fixed ? boundedLru(1_000) : SESSIONS;

        for (long id = 0; ; id++) {
            sessions.put(id, new byte[SESSION_BYTES]); // one "login"
            if (id % 100 == 0) {
                Thread.sleep(200); // ~5 MB/s: slow enough to watch with jstat
            }
            if (id % 1_000 == 0) {
                Runtime rt = Runtime.getRuntime();
                System.out.printf("sessions=%,d used=%,d KB%n", sessions.size(), (rt.totalMemory() - rt.freeMemory()) / 1024);
            }
        }
    }
}
