package com.graphs.problems.p2_bfs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class OpenTheLockTest {
    @Test
    void avoidsDeadEnds() {
        assertEquals(6, OpenTheLock.openLock(new String[] {"0201", "0101", "0102", "1212", "2002"}, "0202"));
    }

    @Test
    void wheelsWrapAround() {
        assertEquals(1, OpenTheLock.openLock(new String[] {"8888"}, "0009"));
    }

    @Test
    void startIsDead() {
        assertEquals(-1, OpenTheLock.openLock(new String[] {"0000"}, "8888"));
    }

    @Test
    void alreadyOpen() {
        assertEquals(0, OpenTheLock.openLock(new String[] {}, "0000"));
    }
}
