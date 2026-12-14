package com.examples.concurrency.lab03;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import java.util.List;

/** Lab 03: the same check {@code jstack} does, from inside the JVM (works for ReentrantLock too). */
public final class DeadlockDetector {

    private static final ThreadMXBean MX = ManagementFactory.getThreadMXBean();

    private DeadlockDetector() {
    }

    public static List<String> deadlockedThreadNames() {
        long[] ids = MX.findDeadlockedThreads();
        if (ids == null) {
            return List.of();
        }
        return Arrays.stream(MX.getThreadInfo(ids)).map(ThreadInfo::getThreadName).toList();
    }
}
