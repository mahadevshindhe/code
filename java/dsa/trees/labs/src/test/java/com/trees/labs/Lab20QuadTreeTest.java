package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import com.trees.labs.Lab20QuadTree.Point;
import org.junit.jupiter.api.Test;

class Lab20QuadTreeTest {
    @Test
    void matchesAFullScan() {
        Random random = new Random(1);
        Lab20QuadTree tree = new Lab20QuadTree(-32, -32, 64);
        List<Point> points = new ArrayList<>();
        Comparator<Point> order = Comparator.comparingInt(Point::x).thenComparingInt(Point::y);
        for (int i = 0; i < 1_000; i++) {
            Point p = new Point(random.nextInt(64) - 32, random.nextInt(64) - 32);
            assertTrue(tree.add(p));
            points.add(p);
            int minX = random.nextInt(70) - 35;
            int minY = random.nextInt(70) - 35;
            int maxX = minX + random.nextInt(20);
            int maxY = minY + random.nextInt(20);
            assertEquals(
                    points.stream().filter(q -> minX <= q.x() && q.x() <= maxX && minY <= q.y() && q.y() <= maxY).sorted(order).toList(),
                    tree.inRectangle(minX, minY, maxX, maxY).stream().sorted(order).toList());
        }
        assertTrue(tree.depth() > 3, "the tree never split");
    }

    @Test
    void bordersAndDuplicates() {
        Lab20QuadTree tree = new Lab20QuadTree(0, 0, 8);
        assertFalse(tree.add(new Point(8, 0)));
        assertFalse(tree.add(new Point(0, -1)));
        for (int i = 0; i < 100; i++) assertTrue(tree.add(new Point(3, 3)));
        assertEquals(100, tree.inRectangle(3, 3, 3, 3).size());
        assertEquals(4, tree.depth()); // 8, 4, 2, 1
    }
}
