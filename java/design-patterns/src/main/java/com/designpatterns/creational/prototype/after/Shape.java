package com.designpatterns.creational.prototype.after;

/**
 * AFTER: every shape can copy itself. Clients call {@link #copy()} without
 * knowing the concrete class, and private state stays private.
 */
public abstract class Shape {

    private final int x;
    private final int y;
    private final String color;

    protected Shape(int x, int y, String color) {
        this.x = x;
        this.y = y;
        this.color = color;
    }

    /** Copy constructor used by subclasses. */
    protected Shape(Shape source) {
        this(source.x, source.y, source.color);
    }

    public abstract Shape copy();

    protected String base() {
        return x + "," + y + "," + color;
    }
}

class Circle extends Shape {
    private final int radius;

    Circle(int x, int y, String color, int radius) {
        super(x, y, color);
        this.radius = radius;
    }

    private Circle(Circle source) {
        super(source);
        this.radius = source.radius;
    }

    @Override
    public Circle copy() { return new Circle(this); }

    @Override
    public String toString() { return "Circle(" + base() + ",r=" + radius + ")"; }
}

class Rectangle extends Shape {
    private final int width;
    private final int height;

    Rectangle(int x, int y, String color, int width, int height) {
        super(x, y, color);
        this.width = width;
        this.height = height;
    }

    private Rectangle(Rectangle source) {
        super(source);
        this.width = source.width;
        this.height = source.height;
    }

    @Override
    public Rectangle copy() { return new Rectangle(this); }

    @Override
    public String toString() { return "Rectangle(" + base() + "," + width + "x" + height + ")"; }
}
