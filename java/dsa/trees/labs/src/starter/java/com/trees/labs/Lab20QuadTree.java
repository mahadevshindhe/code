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
        throw new UnsupportedOperationException("TODO");
    }

    /** Points inside the rectangle, borders included, in any order. */
    public List<Point> inRectangle(int minX, int minY, int maxX, int maxY) {
        throw new UnsupportedOperationException("TODO");
    }

    /** Given: number of levels. Used by the tests. */
    int depth() {
        int deepest = 0;
        if (quadrants != null) for (Lab20QuadTree q : quadrants) deepest = Math.max(deepest, q.depth());
        return 1 + deepest;
    }
}
