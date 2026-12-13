package com.sysdesign.hashing;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static com.sysdesign.hashing.HashingDemo.*;
import static org.junit.jupiter.api.Assertions.*;

class HashingTest {

    @Test
    void moduloMovesMostKeysConsistentSchemesMoveAboutOneNth() {
        List<String> four = nodes(4), five = nodes(5);
        assertTrue(moved(new ModuloRouter(four)::nodeFor, new ModuloRouter(five)::nodeFor) > 0.75);
        assertEquals(0.20, moved(ring(four, 200)::nodeFor, ring(five, 200)::nodeFor), 0.03);
        assertEquals(0.20, moved(new RendezvousHashing(four)::nodeFor, new RendezvousHashing(five)::nodeFor), 0.02);
        assertEquals(0.20, moved(k -> "" + JumpHash.bucket(Hashing.hash64(k), 4), k -> "" + JumpHash.bucket(Hashing.hash64(k), 5)), 0.02);
    }

    @Test
    void removingANodeOnlyMovesItsOwnKeys() {
        ConsistentHashRing before = ring(nodes(5), 100);
        ConsistentHashRing after = ring(nodes(5), 100).remove("cache-3");
        for (String k : KEYS.subList(0, 20_000)) {
            String was = before.nodeFor(k);
            if (!was.equals("cache-3")) {
                assertEquals(was, after.nodeFor(k));
            }
        }
    }

    @Test
    void moreVirtualNodesBalanceBetter() {
        double skew1 = maxOverAvg(ring(nodes(10), 1));
        double skew500 = maxOverAvg(ring(nodes(10), 500));
        assertTrue(skew1 > 1.5, "one point per node is very uneven: " + skew1);
        assertTrue(skew500 < 1.15, "many points even it out: " + skew500);
    }

    private static double maxOverAvg(ConsistentHashRing ring) {
        return countBy(ring::nodeFor).values().stream().mapToLong(Long::longValue).max().orElse(0) / 10_000.0;
    }

    @Test
    void boundedLoadsCapTheBusiestNode() {
        BoundedLoadRing bounded = new BoundedLoadRing(ring(nodes(10), 1), 1.25);
        KEYS.forEach(bounded::assign);
        assertTrue(bounded.loads().values().stream().allMatch(load -> load <= 12_500));
        assertThrows(IllegalArgumentException.class, () -> new BoundedLoadRing(ring(nodes(2), 1), 0.9));
    }

    @Test
    void weightsAndPreferenceLists() {
        ConsistentHashRing ring = new ConsistentHashRing(300).add("a").add("big", 3);
        Map<String, Long> counts = countBy(ring::nodeFor);
        assertEquals(3.0, (double) counts.get("big") / counts.get("a"), 0.5);

        ConsistentHashRing six = ring(List.of("A", "B", "C", "D", "E", "F"), 50);
        List<String> replicas = six.preferenceList("cart:alice", 3);
        assertEquals(3, new HashSet<>(replicas).size());
        assertEquals(six.nodeFor("cart:alice"), replicas.getFirst(), "the owner comes first");
        assertEquals(6, six.preferenceList("x", 10).size(), "cannot exceed the node count");
    }

    @Test
    void jumpHashIsStableAndInRange() {
        for (long key = 0; key < 1000; key++) {
            int b10 = JumpHash.bucket(key, 10);
            int b11 = JumpHash.bucket(key, 11);
            assertTrue(b10 >= 0 && b10 < 10);
            assertTrue(b11 == b10 || b11 == 10, "keys only ever move to the new bucket");
        }
        assertThrows(IllegalStateException.class, () -> new ConsistentHashRing(10).nodeFor("k"));
    }
}
