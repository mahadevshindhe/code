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
        root = build(new ArrayList<>(points), true);
    }

    /** A closest point to target, or null if the tree is empty. O(log n) on average for evenly spread points. */
    public Point nearest(Point target) {
        return nearest(root, target, true, null);
    }

    /** Points inside the rectangle, borders included, in any order. O(sqrt(n) + k). */
    public List<Point> inRectangle(int minX, int minY, int maxX, int maxY) {
        List<Point> out = new ArrayList<>();
        search(root, true, minX, minY, maxX, maxY, out);
        return out;
    }

    private static Node build(List<Point> points, boolean byX) {
        if (points.isEmpty()) return null;
        points.sort(byX ? Comparator.comparingInt(Point::x) : Comparator.comparingInt(Point::y));
        int mid = points.size() / 2; // ties may land on either side, so searches treat both sides as inclusive
        return new Node(points.get(mid),
                build(points.subList(0, mid), !byX),
                build(points.subList(mid + 1, points.size()), !byX));
    }

    private static Point nearest(Node n, Point target, boolean byX, Point best) {
        if (n == null) return best;
        if (best == null || n.point.distanceTo(target) < best.distanceTo(target)) best = n.point;
        long toSplit = byX ? (long) target.x - n.point.x : (long) target.y - n.point.y;
        Node near = toSplit < 0 ? n.left : n.right;
        Node far = toSplit < 0 ? n.right : n.left;
        best = nearest(near, target, !byX, best);
        // The far side can only win if the splitting line is closer than the best point so far.
        return toSplit * toSplit < best.distanceTo(target) ? nearest(far, target, !byX, best) : best;
    }

    private static void search(Node n, boolean byX, int minX, int minY, int maxX, int maxY, List<Point> out) {
        if (n == null) return;
        Point p = n.point;
        if (minX <= p.x && p.x <= maxX && minY <= p.y && p.y <= maxY) out.add(p);
        if (byX ? minX <= p.x : minY <= p.y) search(n.left, !byX, minX, minY, maxX, maxY, out);
        if (byX ? p.x <= maxX : p.y <= maxY) search(n.right, !byX, minX, minY, maxX, maxY, out);
    }
}
