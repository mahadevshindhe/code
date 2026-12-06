package com.designpatterns.creational.prototype.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShapeCopierTest {

    private final ShapeCopier copier = new ShapeCopier();

    @Test
    void copiesKnownShapesFieldByField() {
        Circle circle = new Circle(1, 2, "red", 5);
        Shape copy = copier.copy(circle);
        assertNotSame(circle, copy);
        assertEquals(circle.toString(), copy.toString());
    }

    @Test
    void problem_newShapeTypesCannotBeCopied() {
        assertThrows(IllegalArgumentException.class, () -> copier.copy(new Triangle(0, 0, "blue")));
    }
}
