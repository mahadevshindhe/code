package com.graphs.problems.p1_traversal;

import java.util.*;

/** Clone Graph (Medium). Target: O(V + E). Statement and hints: README.md in this folder. */
public class CloneGraph {

    public static class Node {
        public final int val;
        public final List<Node> neighbors = new ArrayList<>();

        public Node(int val) {
            this.val = val;
        }
    }

    public static Node cloneGraph(Node node) {
        throw new UnsupportedOperationException("TODO");
    }
}
