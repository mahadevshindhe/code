package com.trees.labs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 2-d tree: a BST that splits by x on even levels and by y on odd levels. Built once from a fixed set of points. */
public final class Lab19KdTree {

    public record Point(int x, int y) {
        /** Squared, so there is no rounding and no square root. */
        long distanceTo(Point other) {
            long dx = (long) x - other.x;
            long dy = (long) y - other.y;
            return dx * dx + dy * dy;
        }
    }

    private record Node(Point point, Node left, Node right) {}

    private final Node root;

    /** Target: O(n log^2 n) by splitting at the median, which keeps the tree balanced. */
    public Lab19KdTree(List<Point> points) {
        throw new UnsupportedOperationException("TODO");
    }

    /** A closest point to target, or null if the tree is empty. O(log n) on average for evenly spread points. */
    public Point nearest(Point target) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Points inside the rectangle, borders included, in any order. O(sqrt(n) + k). */
    public List<Point> inRectangle(int minX, int minY, int maxX, int maxY) {
        throw new UnsupportedOperationException("TODO");
    }
}
