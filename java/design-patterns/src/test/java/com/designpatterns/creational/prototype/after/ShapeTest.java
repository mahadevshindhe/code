package com.designpatterns.creational.prototype.after;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShapeTest {

    @Test
    void eachShapeCopiesItself() {
        List<Shape> shapes = List.of(new Circle(1, 2, "red", 5), new Rectangle(0, 0, "blue", 3, 4));
        for (Shape original : shapes) {
            Shape copy = original.copy(); // no instanceof, no knowledge of concrete class
            assertNotSame(original, copy);
            assertEquals(original.getClass(), copy.getClass());
            assertEquals(original.toString(), copy.toString());
        }
    }
}
