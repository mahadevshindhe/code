package com.designpatterns.creational.prototype.before;

/** Shapes expose their fields so outside code can copy them. */
public abstract class Shape {
    final int x;
    final int y;
    final String color;

    Shape(int x, int y, String color) {
        this.x = x;
        this.y = y;
        this.color = color;
    }
}

class Circle extends Shape {
    final int radius;

    Circle(int x, int y, String color, int radius) {
        super(x, y, color);
        this.radius = radius;
    }

    @Override
    public String toString() { return "Circle(" + x + "," + y + "," + color + ",r=" + radius + ")"; }
}

class Rectangle extends Shape {
    final int width;
    final int height;

    Rectangle(int x, int y, String color, int width, int height) {
        super(x, y, color);
        this.width = width;
        this.height = height;
    }

    @Override
    public String toString() { return "Rectangle(" + x + "," + y + "," + color + "," + width + "x" + height + ")"; }
}

/** A shape the copier was never taught about. */
class Triangle extends Shape {
    Triangle(int x, int y, String color) {
        super(x, y, color);
    }
}
