package com.trees.labs;

import java.util.ArrayList;
import java.util.List;

/** Point quadtree: a square splits into four equal squares once it holds too many points. Supports live inserts. */
public final class Lab20QuadTree {

    public record Point(int x, int y) {}

    private static final int CAPACITY = 4;

    private final int x; // lower corner, inclusive
    private final int y;
    private final int size; // side length, a power of two; the upper borders are exclusive
    private final List<Point> points = new ArrayList<>(); // used while this square is a leaf
    private Lab20QuadTree[] quadrants;                    // null while this square is a leaf

    /** Covers x..x+size-1 and y..y+size-1. size must be a power of two. */
    public Lab20QuadTree(int x, int y, int size) {
        if (Integer.bitCount(size) != 1 || size < 0) throw new IllegalArgumentException("size must be a power of two");
        this.x = x;
        this.y = y;
        this.size = size;
    }

    /** Returns false if the point is outside the square. A 1x1 square never splits, so duplicates are safe. */
    public boolean add(Point p) {
        if (p.x < x || p.y < y || (long) p.x >= (long) x + size || (long) p.y >= (long) y + size) return false;
        if (quadrants == null) {
            points.add(p);
            if (points.size() > CAPACITY && size > 1) split();
        } else {
            quadrantFor(p).add(p);
        }
        return true;
    }

    /** Points inside the rectangle, borders included, in any order. */
    public List<Point> inRectangle(int minX, int minY, int maxX, int maxY) {
        List<Point> out = new ArrayList<>();
        search(minX, minY, maxX, maxY, out);
        return out;
    }

    private void split() {
        int half = size / 2;
        quadrants = new Lab20QuadTree[] {
            new Lab20QuadTree(x, y, half), new Lab20QuadTree(x + half, y, half),
            new Lab20QuadTree(x, y + half, half), new Lab20QuadTree(x + half, y + half, half)
        };
        for (Point p : points) quadrantFor(p).add(p);
        points.clear();
    }

    private Lab20QuadTree quadrantFor(Point p) {
        int half = size / 2;
        return quadrants[(p.x >= x + half ? 1 : 0) + (p.y >= y + half ? 2 : 0)];
    }

    private void search(int minX, int minY, int maxX, int maxY, List<Point> out) {
        if (maxX < x || maxY < y || (long) minX >= (long) x + size || (long) minY >= (long) y + size) return;
        for (Point p : points) {
            if (minX <= p.x && p.x <= maxX && minY <= p.y && p.y <= maxY) out.add(p);
        }
        if (quadrants != null) {
            for (Lab20QuadTree q : quadrants) q.search(minX, minY, maxX, maxY, out);
        }
    }

    /** Given: number of levels. Used by the tests. */
    int depth() {
        int deepest = 0;
        if (quadrants != null) for (Lab20QuadTree q : quadrants) deepest = Math.max(deepest, q.depth());
        return 1 + deepest;
    }
}
