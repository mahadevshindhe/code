package com.sysdesign.consistency;

import com.sysdesign.consistency.crdt.GCounter;
import com.sysdesign.consistency.crdt.OrSet;
import com.sysdesign.consistency.optimistic.VersionedRepository;
import com.sysdesign.consistency.optimistic.VersionedRepository.StaleVersionException;
import com.sysdesign.consistency.session.ReplicatedLog;
import com.sysdesign.consistency.session.SessionClient;
import com.sysdesign.consistency.vectorclock.VersionVector;
import com.sysdesign.consistency.vectorclock.VersionVector.Order;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ConsistencyTest {

    @Test
    void eventualReadsCanGoBackInTime() {
        var db = new ReplicatedLog(2);
        int[] next = {0};
        var client = new SessionClient(db, () -> next[0]++ % 2, false);
        client.write("k", "v1");
        db.replicateTo(0, 1);

        assertEquals(Optional.of("v1"), client.readValue("k"), "replica 0 is caught up");
        assertEquals(Optional.empty(), client.readValue("k"), "replica 1 lags: the value disappears");
    }

    @Test
    void sessionClientGivesReadYourWritesAndMonotonicReads() {
        var db = new ReplicatedLog(2);
        int[] next = {0};
        var client = new SessionClient(db, () -> next[0]++ % 2, true);
        client.write("k", "v1");

        var r = client.read("k");
        assertEquals("leader", r.servedBy(), "no replica has the write yet");
        assertEquals(Optional.of("v1"), r.value());

        db.replicateTo(0, 1);
        db.replicateTo(1, 1);
        assertTrue(client.read("k").servedBy().startsWith("replica"), "caught-up replicas can serve again");
    }

    @Test
    void sessionClientNeverReadsOlderThanWhatItSaw() {
        var db = new ReplicatedLog(2);
        db.write("k", "v1");
        db.write("k", "v2");
        db.replicateTo(0, 2);
        db.replicateTo(1, 1);
        int[] next = {0};
        var client = new SessionClient(db, () -> next[0]++ % 2, true);

        assertEquals(Optional.of("v2"), client.readValue("k"));
        assertEquals(Optional.of("v2"), client.readValue("k"), "replica 1 is behind, so the leader answers");
    }

    @Test
    void versionVectorOrdering() {
        var a = VersionVector.empty().increment("n1");
        var b = a.increment("n1");
        var c = a.increment("n2");
        assertEquals(Order.BEFORE, a.compareTo(b));
        assertEquals(Order.AFTER, b.compareTo(a));
        assertEquals(Order.EQUAL, b.compareTo(a.increment("n1")));
        assertEquals(Order.CONCURRENT, b.compareTo(c));
        var merged = b.merge(c);
        assertEquals(Map.of("n1", 2L, "n2", 1L), merged.counters());
        assertEquals(Order.AFTER, merged.compareTo(b));
        assertEquals(Order.AFTER, merged.compareTo(c));
    }

    @Test
    void gCounterConvergesAndMergeIsIdempotent() {
        var a = new GCounter("a");
        var b = new GCounter("b");
        a.increment(3);
        b.increment(4);
        a.merge(b);
        a.merge(b);
        b.merge(a);
        assertEquals(7, a.value());
        assertEquals(7, b.value());
        assertThrows(IllegalArgumentException.class, () -> a.increment(-1));
    }

    @Test
    void orSetKeepsConcurrentAddsAndConverges() {
        var a = new OrSet<String>();
        a.add("book");
        var b = a.copy();
        a.add("pen");
        b.add("lamp");
        b.remove("book");
        a.merge(b);
        b.merge(a);
        assertEquals(Set.of("pen", "lamp"), a.elements());
        assertEquals(a.elements(), b.elements());
    }

    @Test
    void orSetAddWinsOverConcurrentRemove() {
        var a = new OrSet<String>();
        a.add("book");
        var b = a.copy();
        a.remove("book");
        b.add("book"); // concurrent re-add with a new tag
        a.merge(b);
        assertTrue(a.contains("book"));
    }

    @Test
    void blindUpdatesLoseWrites_versionedUpdatesDetectConflicts() {
        var repo = new VersionedRepository<Integer>();
        repo.insert("x", 100);
        var t1 = repo.find("x").orElseThrow();
        var t2 = repo.find("x").orElseThrow();
        repo.blindUpdate("x", t1.value() + 50);
        repo.blindUpdate("x", t2.value() + 30);
        assertEquals(130, repo.find("x").orElseThrow().value());

        repo.insert("y", 100);
        var r1 = repo.find("y").orElseThrow();
        var r2 = repo.find("y").orElseThrow();
        assertEquals(1, repo.update("y", r1.value() + 50, r1.version()).version());
        assertThrows(StaleVersionException.class, () -> repo.update("y", r2.value() + 30, r2.version()));
        var fresh = repo.find("y").orElseThrow();
        assertEquals(180, repo.update("y", fresh.value() + 30, fresh.version()).value());
    }
}
