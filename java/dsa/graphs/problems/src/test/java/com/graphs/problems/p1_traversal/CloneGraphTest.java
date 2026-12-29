package com.graphs.problems.p1_traversal;

import static org.junit.jupiter.api.Assertions.*;

import com.graphs.problems.p1_traversal.CloneGraph.Node;
import java.util.*;
import org.junit.jupiter.api.Test;

class CloneGraphTest {
    @Test
    void copiesStructureWithoutSharingNodes() {
        Node a = new Node(1);
        Node b = new Node(2);
        Node c = new Node(3);
        link(a, b);
        link(b, c);
        link(c, a);

        Node copy = CloneGraph.cloneGraph(a);

        assertNotSame(a, copy);
        assertEquals(1, copy.val);
        assertEquals(List.of(2, 3), copy.neighbors.stream().map(n -> n.val).toList());
        Node copyB = copy.neighbors.get(0);
        assertNotSame(b, copyB);
        assertSame(copy, copyB.neighbors.get(0), "the copy must contain its own cycle");
        assertSame(copy.neighbors.get(1), copyB.neighbors.get(1), "each node is copied once");
    }

    @Test
    void nullStaysNull() {
        assertNull(CloneGraph.cloneGraph(null));
    }

    private static void link(Node x, Node y) {
        x.neighbors.add(y);
        y.neighbors.add(x);
    }
}
