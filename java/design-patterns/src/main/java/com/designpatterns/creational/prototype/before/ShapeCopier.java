package com.designpatterns.creational.prototype.before;

/**
 * BEFORE: to copy a shape the client must know its concrete class and read
 * every field.
 * <ul>
 *   <li>Each new shape adds a branch here.</li>
 *   <li>Private fields could not be copied at all from outside.</li>
 * </ul>
 */
public class ShapeCopier {

    public Shape copy(Shape shape) {
        if (shape instanceof Circle c) {
            return new Circle(c.x, c.y, c.color, c.radius);
        }
        if (shape instanceof Rectangle r) {
            return new Rectangle(r.x, r.y, r.color, r.width, r.height);
        }
        throw new IllegalArgumentException("Don't know how to copy " + shape.getClass().getSimpleName());
    }
}
