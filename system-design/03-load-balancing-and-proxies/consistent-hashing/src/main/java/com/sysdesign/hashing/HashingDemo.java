package com.sysdesign.hashing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.IntStream;

/** Runs every consistent hashing scenario in order. */
public class HashingDemo {

    static final List<String> KEYS = IntStream.range(0, 100_000).mapToObj(i -> "user:" + i).toList();

    public static void main(String[] args) {
        addingANode();
        removingANode();
        balanceVsVirtualNodes();
        boundedLoads();
        weightsAndReplicas();
    }

    static List<String> nodes(int n) {
        return IntStream.range(0, n).mapToObj(i -> "cache-" + i).toList();
    }

    static ConsistentHashRing ring(List<String> nodes, int vnodes) {
        ConsistentHashRing ring = new ConsistentHashRing(vnodes);
        nodes.forEach(ring::add);
        return ring;
    }

    /** Share of keys whose node differs between two routers. */
    static double moved(Function<String, String> before, Function<String, String> after) {
        return KEYS.stream().filter(k -> !before.apply(k).equals(after.apply(k))).count() / (double) KEYS.size();
    }

    static void addingANode() {
        header("1. Scale 4 -> 5 cache nodes: share of 100,000 keys that move (ideal: 1/5 = 20%)");
        List<String> four = nodes(4), five = nodes(5);
        System.out.printf("%-34s %5.1f%%%n", "hash mod N", 100 * moved(new ModuloRouter(four)::nodeFor, new ModuloRouter(five)::nodeFor));
        System.out.printf("%-34s %5.1f%%%n", "consistent hash ring (200 vnodes)", 100 * moved(ring(four, 200)::nodeFor, ring(five, 200)::nodeFor));
        System.out.printf("%-34s %5.1f%%%n", "rendezvous hashing", 100 * moved(new RendezvousHashing(four)::nodeFor, new RendezvousHashing(five)::nodeFor));
        System.out.printf("%-34s %5.1f%%%n", "jump hash", 100 * moved(k -> "b" + JumpHash.bucket(Hashing.hash64(k), 4), k -> "b" + JumpHash.bucket(Hashing.hash64(k), 5)));
        System.out.println("With a cache, every moved key is a miss that falls through to the database.");
    }

    static void removingANode() {
        header("2. cache-2 of 5 dies: who loses keys?");
        ConsistentHashRing before = ring(nodes(5), 200);
        ConsistentHashRing after = ring(nodes(5), 200).remove("cache-2");
        long fromDead = KEYS.stream().filter(k -> before.nodeFor(k).equals("cache-2")).count();
        long movedBetweenSurvivors = KEYS.stream()
                .filter(k -> !before.nodeFor(k).equals("cache-2") && !before.nodeFor(k).equals(after.nodeFor(k))).count();
        Map<String, Long> newHomes = new TreeMap<>();
        KEYS.stream().filter(k -> before.nodeFor(k).equals("cache-2"))
                .forEach(k -> newHomes.merge(after.nodeFor(k), 1L, Long::sum));
        System.out.printf("ring: %,d keys of cache-2 re-homed %s; keys moved between survivors: %d%n", fromDead, newHomes, movedBetweenSurvivors);
        ModuloRouter m5 = new ModuloRouter(nodes(5));
        ModuloRouter m4 = new ModuloRouter(List.of("cache-0", "cache-1", "cache-3", "cache-4"));
        System.out.printf("mod N: %.0f%% of ALL keys move, including ones on healthy nodes%n", 100 * moved(m5::nodeFor, m4::nodeFor));
    }

    static void balanceVsVirtualNodes() {
        header("3. Balance vs virtual nodes (10 nodes, 100,000 keys; perfect = 10,000 each)");
        System.out.printf("%-14s %12s %12s %10s%n", "vnodes/node", "min keys", "max keys", "max/avg");
        for (int v : new int[]{1, 10, 100, 1000}) {
            ConsistentHashRing ring = ring(nodes(10), v);
            Collection<Long> counts = countBy(ring::nodeFor).values();
            long min = counts.stream().mapToLong(Long::longValue).min().orElse(0);
            long max = counts.stream().mapToLong(Long::longValue).max().orElse(0);
            System.out.printf("%-14d %12d %12d %10.2f%n", v, min, max, max / 10_000.0);
        }
    }

    static Map<String, Long> countBy(Function<String, String> router) {
        Map<String, Long> counts = new TreeMap<>();
        KEYS.forEach(k -> counts.merge(router.apply(k), 1L, Long::sum));
        return counts;
    }

    static void boundedLoads() {
        header("4. Bounded loads (1 vnode per node, so the plain ring is badly skewed)");
        ConsistentHashRing ring = ring(nodes(10), 1);
        long plainMax = countBy(ring::nodeFor).values().stream().mapToLong(Long::longValue).max().orElse(0);
        BoundedLoadRing bounded = new BoundedLoadRing(ring, 1.25);
        KEYS.forEach(bounded::assign);
        int boundedMax = bounded.loads().values().stream().mapToInt(Integer::intValue).max().orElse(0);
        System.out.printf("plain ring: busiest node %,d keys (%.2fx average)%n", plainMax, plainMax / 10_000.0);
        System.out.printf("bounded c=1.25: busiest node %,d keys (%.2fx average)%n", boundedMax, boundedMax / 10_000.0);
    }

    static void weightsAndReplicas() {
        header("5. Weights and replica placement");
        ConsistentHashRing ring = new ConsistentHashRing(200).add("small-1").add("small-2").add("large", 2);
        System.out.println("keys per node (large has weight 2): " + countBy(ring::nodeFor));
        ConsistentHashRing dynamo = ring(List.of("A", "B", "C", "D", "E", "F"), 100);
        List<String> rows = new ArrayList<>();
        for (String key : List.of("cart:alice", "cart:bob", "cart:carol")) {
            rows.add(key + " -> " + dynamo.preferenceList(key, 3));
        }
        System.out.println("replicas (N=3, distinct nodes clockwise): " + String.join("   ", rows));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
