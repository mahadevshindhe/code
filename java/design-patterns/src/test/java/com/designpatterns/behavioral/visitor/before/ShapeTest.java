package com.designpatterns.behavioral.visitor.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShapeTest {

    @Test
    void everyOperationLivesInEveryShape() {
        Shape rect = new Rectangle(2, 3);
        assertEquals(6.0, rect.area(), 1e-9);
        assertEquals("{\"type\":\"rectangle\",\"width\":2.0,\"height\":3.0}", rect.toJson());
    }
}
