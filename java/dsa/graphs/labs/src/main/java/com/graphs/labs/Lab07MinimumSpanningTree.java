package com.graphs.labs;

import com.graphs.labs.Lab01Representations.Edge;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.PriorityQueue;

/** Cheapest set of edges connecting an undirected graph. Empty result means it is disconnected. */
public final class Lab07MinimumSpanningTree {

    private Lab07MinimumSpanningTree() {}

    /** O(E log E). Take the cheapest edge that joins two different components. */
    public static OptionalLong kruskal(int n, int[][] edges) {
        int[][] sorted = edges.clone();
        Arrays.sort(sorted, Comparator.comparingInt(e -> e[2]));
        Lab05UnionFind sets = new Lab05UnionFind(n);
        long total = 0;
        for (int[] e : sorted) {
            if (sets.union(e[0], e[1])) total += e[2];
        }
        return sets.components() <= 1 ? OptionalLong.of(total) : OptionalLong.empty();
    }

    /** O(E log E). Grow one tree, always adding the cheapest edge that leaves it. */
    public static OptionalLong prim(List<List<Edge>> adj) {
        int n = adj.size();
        if (n == 0) return OptionalLong.of(0);
        boolean[] inTree = new boolean[n];
        PriorityQueue<Edge> heap = new PriorityQueue<>(Comparator.comparingInt(Edge::weight));
        heap.add(new Edge(0, 0));
        long total = 0;
        int joined = 0;
        while (!heap.isEmpty() && joined < n) {
            Edge cheapest = heap.poll();
            if (inTree[cheapest.to()]) continue;
            inTree[cheapest.to()] = true;
            joined++;
            total += cheapest.weight();
            for (Edge e : adj.get(cheapest.to())) {
                if (!inTree[e.to()]) heap.add(e);
            }
        }
        return joined == n ? OptionalLong.of(total) : OptionalLong.empty();
    }
}
