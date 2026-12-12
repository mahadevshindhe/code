package com.sysdesign.cap;

import com.sysdesign.cap.cluster.Cluster;
import com.sysdesign.cap.cluster.ReplicatedKvStore;
import com.sysdesign.cap.cluster.ReplicatedKvStore.Mode;
import com.sysdesign.cap.cluster.ReplicatedKvStore.UnavailableException;
import com.sysdesign.cap.pacelc.ReplicationLatencyModel;
import com.sysdesign.cap.quorum.QuorumConfig;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CapTest {

    @Test
    void partitionControlsReachability() {
        var c = new Cluster("a", "b", "c");
        assertEquals(3, c.reachableFrom("a").size());
        c.partition(Set.of("a"));
        assertFalse(c.canReach("a", "b"));
        assertTrue(c.canReach("b", "c"));
        assertEquals(1, c.reachableFrom("a").size());
        c.heal();
        assertTrue(c.canReach("a", "b"));
        assertThrows(IllegalArgumentException.class, () -> c.partition(Set.of("zzz")));
    }

    @Test
    void cpRejectsOnMinoritySideAndStaysConsistent() {
        var c = new Cluster("n1", "n2", "n3", "n4", "n5");
        var store = new ReplicatedKvStore(c, Mode.CP);
        store.put("n1", "k", "v1");
        c.partition(Set.of("n1", "n2"));

        assertThrows(UnavailableException.class, () -> store.put("n1", "k", "minority"));
        assertThrows(UnavailableException.class, () -> store.get("n2", "k"));
        store.put("n3", "k", "v2");
        assertEquals("v2", store.get("n5", "k").orElseThrow());

        c.heal();
        assertEquals("v2", store.get("n1", "k").orElseThrow(), "majority read overlaps the majority write");
    }

    @Test
    void apStaysAvailableButDivergesThenLastWriteWins() {
        var c = new Cluster("n1", "n2", "n3", "n4", "n5");
        var store = new ReplicatedKvStore(c, Mode.AP);
        store.put("n1", "k", "v1");
        c.partition(Set.of("n1", "n2"));

        store.put("n1", "k", "left");
        store.put("n3", "k", "right");
        assertEquals("left", store.get("n2", "k").orElseThrow());
        assertEquals("right", store.get("n4", "k").orElseThrow());

        assertThrows(IllegalStateException.class, store::antiEntropy);
        c.heal();
        store.antiEntropy();
        for (String n : List.of("n1", "n2", "n3", "n4", "n5")) {
            assertEquals("right", c.node(n).get("k").orElseThrow().value(), "all nodes converge on the later write");
        }
    }

    @Test
    void quorumMath() {
        var strong = new QuorumConfig(3, 2, 2);
        assertTrue(strong.readsSeeLatestWrite());
        assertTrue(strong.preventsSplitBrainWrites());
        assertEquals(1, strong.writeFailuresTolerated());

        var fast = new QuorumConfig(3, 1, 1);
        assertFalse(fast.readsSeeLatestWrite());
        assertFalse(fast.preventsSplitBrainWrites());
        assertEquals(2, fast.readFailuresTolerated());

        assertTrue(new QuorumConfig(3, 3, 1).readsSeeLatestWrite());
        assertThrows(IllegalArgumentException.class, () -> new QuorumConfig(3, 4, 1));
    }

    @Test
    void writeLatencyIsTheKthFastestReplica() {
        var rtts = List.of(Duration.ofMillis(120), Duration.ofMillis(1), Duration.ofMillis(3));
        assertEquals(Duration.ofMillis(1), ReplicationLatencyModel.writeLatency(rtts, 1));
        assertEquals(Duration.ofMillis(3), ReplicationLatencyModel.writeLatency(rtts, 2));
        assertEquals(Duration.ofMillis(120), ReplicationLatencyModel.writeLatency(rtts, 3));
        assertThrows(IllegalArgumentException.class, () -> ReplicationLatencyModel.writeLatency(rtts, 4));
    }
}
