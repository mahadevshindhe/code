package com.examples.codesmells.bloaters.dataclumps.after;

/** Extract Class: the clump becomes a type, and the behavior that used it moves in with it. */
public record Point(double x, double y) {

    public double distanceTo(Point other) {
        return Math.hypot(other.x - x, other.y - y);
    }

    public Point midpoint(Point other) {
        return new Point((x + other.x) / 2, (y + other.y) / 2);
    }

    public Point translate(double dx, double dy) {
        return new Point(x + dx, y + dy);
    }
}
