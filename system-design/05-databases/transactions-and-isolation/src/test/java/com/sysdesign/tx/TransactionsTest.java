package com.sysdesign.tx;

import com.sysdesign.tx.MvccStore.Isolation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TransactionsTest {

    @Test
    void readCommittedAllowsNonRepeatableReadsSnapshotDoesNot() {
        assertArrayEquals(new String[]{"100", "50"}, Anomalies.nonRepeatableRead(Isolation.READ_COMMITTED));
        assertArrayEquals(new String[]{"100", "100"}, Anomalies.nonRepeatableRead(Isolation.SNAPSHOT));
        assertArrayEquals(new String[]{"100", "100"}, Anomalies.nonRepeatableRead(Isolation.SERIALIZABLE),
                "read-only transactions never abort");
    }

    @Test
    void lostUpdateOnlyUnderReadCommitted() {
        assertEquals("balance 110 (expected 120)", Anomalies.lostUpdate(Isolation.READ_COMMITTED));
        assertTrue(Anomalies.lostUpdate(Isolation.SNAPSHOT).startsWith("T2 aborted"));
        assertTrue(Anomalies.lostUpdate(Isolation.SERIALIZABLE).startsWith("T2 aborted"));
    }

    @Test
    void writeSkewPassesSnapshotButNotSerializable() {
        assertEquals("on call: 0 (rule needs at least 1)", Anomalies.writeSkew(Isolation.READ_COMMITTED));
        assertEquals("on call: 0 (rule needs at least 1)", Anomalies.writeSkew(Isolation.SNAPSHOT));
        String serializable = Anomalies.writeSkew(Isolation.SERIALIZABLE);
        assertTrue(serializable.startsWith("Bob aborted"), serializable);
        assertTrue(serializable.endsWith("on call: 1"), serializable);
    }

    @Test
    void mvccKeepsOldVersionsForOpenSnapshots() {
        MvccStore db = new MvccStore();
        db.put("k", "v1");
        MvccStore.Tx reader = db.begin(Isolation.SNAPSHOT);
        db.put("k", "v2");
        assertEquals("v1", reader.get("k"), "readers don't block writers and still see their snapshot");
        assertEquals("v2", db.latest("k"));
        assertEquals(2, db.versionCount("k"));
        reader.commit();
        assertThrows(IllegalStateException.class, () -> reader.get("k"));
    }

    @Test
    void jdbcInterleavingLosesAnUpdateWithoutVersionCheck() throws Exception {
        assertEquals(110, new Bank("t-lost", 100).interleavedLostUpdate());
        Bank opt = new Bank("t-cas", 100);
        assertEquals(120, opt.interleavedOptimistic());
        assertEquals(1, opt.optimisticRetries.get());
    }

    @Test
    void allThreeFixesAreCorrectUnderConcurrency() throws Exception {
        assertEquals(800, TransactionsDemo.concurrently(new Bank("t-atomic", 0), b -> b.atomicDeposit(1), 4, 200));
        assertEquals(800, TransactionsDemo.concurrently(new Bank("t-opt", 0), b -> b.optimisticDeposit(1), 4, 200));
        assertEquals(800, TransactionsDemo.concurrently(new Bank("t-pess", 0), b -> b.pessimisticDeposit(1), 4, 200));
        long naive = TransactionsDemo.concurrently(new Bank("t-naive", 0), b -> b.naiveDeposit(1), 4, 200);
        assertTrue(naive <= 800, "the naive version can only lose deposits, never invent them");
    }
}
