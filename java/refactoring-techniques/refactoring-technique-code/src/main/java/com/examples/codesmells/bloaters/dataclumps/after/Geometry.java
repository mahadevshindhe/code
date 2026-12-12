package com.examples.codesmells.bloaters.dataclumps.after;

/**
 * Fix: Extract Class for the fields, then Introduce Parameter Object / Preserve Whole Object for the methods.
 * Every (x, y) pair is now a Point, and midpoint returns a Point instead of a double[].
 */
public class Geometry {

    private Point origin;

    public Geometry(Point origin) {
        this.origin = origin;
    }

    public double distanceFromOrigin(Point p) {
        return origin.distanceTo(p);
    }

    public void moveOrigin(double dx, double dy) {
        origin = origin.translate(dx, dy);
    }
}
