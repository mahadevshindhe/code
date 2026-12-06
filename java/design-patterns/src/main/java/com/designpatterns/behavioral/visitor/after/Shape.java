package com.designpatterns.behavioral.visitor.after;

/**
 * AFTER: shapes only know how to accept a visitor ("double dispatch").
 * Operations live in visitors, so a new operation is a new class and no
 * shape changes.
 */
public interface Shape {
    <R> R accept(ShapeVisitor<R> visitor);
}

record Circle(double radius) implements Shape {
    @Override
    public <R> R accept(ShapeVisitor<R> visitor) { return visitor.visitCircle(this); }
}

record Rectangle(double width, double height) implements Shape {
    @Override
    public <R> R accept(ShapeVisitor<R> visitor) { return visitor.visitRectangle(this); }
}
