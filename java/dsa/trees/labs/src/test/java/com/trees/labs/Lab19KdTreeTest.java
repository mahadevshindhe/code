package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import com.trees.labs.Lab19KdTree.Point;
import org.junit.jupiter.api.Test;

class Lab19KdTreeTest {
    @Test
    void matchesAFullScan() {
        Random random = new Random(1);
        for (int round = 0; round < 500; round++) {
            List<Point> points = new ArrayList<>();
            for (int i = 1 + random.nextInt(60); i > 0; i--) points.add(new Point(random.nextInt(30), random.nextInt(30)));
            Lab19KdTree tree = new Lab19KdTree(points);

            Point target = new Point(random.nextInt(40) - 5, random.nextInt(40) - 5);
            long expected = points.stream().mapToLong(p -> p.distanceTo(target)).min().getAsLong();
            assertEquals(expected, tree.nearest(target).distanceTo(target));

            int minX = random.nextInt(30);
            int minY = random.nextInt(30);
            int maxX = minX + random.nextInt(15);
            int maxY = minY + random.nextInt(15);
            Comparator<Point> order = Comparator.comparingInt(Point::x).thenComparingInt(Point::y);
            assertEquals(
                    points.stream().filter(p -> minX <= p.x() && p.x() <= maxX && minY <= p.y() && p.y() <= maxY).sorted(order).toList(),
                    tree.inRectangle(minX, minY, maxX, maxY).stream().sorted(order).toList());
        }
    }

    @Test
    void emptyTree() {
        assertNull(new Lab19KdTree(List.of()).nearest(new Point(0, 0)));
    }
}
