package com.trees.labs;

import java.util.Random;

/** Random trees, and slow but obvious answers to compare with. Labs 23 to 26. */
final class RandomTree {

    final int n;
    final int[][] edges; // {parent, child, weight}
    final int[] parent;

    RandomTree(Random random, int n) {
        this.n = n;
        edges = new int[n - 1][];
        parent = new int[n];
        parent[0] = -1;
        int reach = 1 + random.nextInt(n); // a small reach gives long chains, a large one gives bushy trees
        for (int v = 1; v < n; v++) {
            parent[v] = Math.max(0, v - 1 - random.nextInt(reach));
            edges[v - 1] = new int[] {parent[v], v, random.nextInt(10)};
        }
    }

    boolean isAncestor(int a, int v) {
        while (v > a) v = parent[v]; // a parent always has the smaller number
        return v == a;
    }

    int lca(int a, int b) {
        while (!isAncestor(a, b)) a = parent[a];
        return a;
    }

    int distance(int a, int b) {
        int meet = lca(a, b);
        int steps = 0;
        for (; a != meet; a = parent[a]) steps++;
        for (; b != meet; b = parent[b]) steps++;
        return steps;
    }

    static int[][] chain(int n) {
        int[][] edges = new int[n - 1][];
        for (int v = 1; v < n; v++) edges[v - 1] = new int[] {v - 1, v, 1};
        return edges;
    }
}
