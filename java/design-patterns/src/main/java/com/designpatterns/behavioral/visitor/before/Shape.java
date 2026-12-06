package com.designpatterns.behavioral.visitor.before;

import java.util.Locale;

/**
 * BEFORE: every new operation (area, JSON export, XML export...) is added to
 * every shape class. Shapes fill up with unrelated concerns, and one new
 * operation touches all of them.
 */
public interface Shape {
    double area();
    String toJson();
}

class Circle implements Shape {
    final double radius;

    Circle(double radius) { this.radius = radius; }

    @Override public double area() { return Math.PI * radius * radius; }

    @Override public String toJson() {
        return String.format(Locale.ROOT, "{\"type\":\"circle\",\"radius\":%.1f}", radius);
    }
}

class Rectangle implements Shape {
    final double width;
    final double height;

    Rectangle(double width, double height) {
        this.width = width;
        this.height = height;
    }

    @Override public double area() { return width * height; }

    @Override public String toJson() {
        return String.format(Locale.ROOT, "{\"type\":\"rectangle\",\"width\":%.1f,\"height\":%.1f}", width, height);
    }
}
