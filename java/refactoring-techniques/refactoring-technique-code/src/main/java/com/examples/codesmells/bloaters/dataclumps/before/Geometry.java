package com.examples.codesmells.bloaters.dataclumps.before;

/**
 * Smell: Data Clumps — the same group (x, y) appears in method after method, and in fields too.
 * The test: delete one of them, and the rest makes no sense on its own.
 */
public class Geometry {

    private double originX;
    private double originY;

    public Geometry(double originX, double originY) {
        this.originX = originX;
        this.originY = originY;
    }

    public double distance(double x1, double y1, double x2, double y2) {
        return Math.hypot(x2 - x1, y2 - y1);
    }

    public double distanceFromOrigin(double x, double y) {
        return distance(originX, originY, x, y);
    }

    public double[] midpoint(double x1, double y1, double x2, double y2) {
        return new double[] {(x1 + x2) / 2, (y1 + y2) / 2};
    }

    public void moveOrigin(double dx, double dy) {
        originX += dx;
        originY += dy;
    }
}
