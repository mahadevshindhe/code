package com.designpatterns.behavioral.visitor.after;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShapeVisitorTest {

    private final List<Shape> shapes = List.of(new Circle(1), new Rectangle(2, 3));

    @Test
    void areaIsAVisitor() {
        double total = shapes.stream().mapToDouble(s -> s.accept(new AreaVisitor())).sum();
        assertEquals(Math.PI + 6, total, 1e-9);
    }

    @Test
    void exportIsAnotherVisitor() {
        List<String> json = shapes.stream().map(s -> s.accept(new JsonExportVisitor())).toList();
        assertEquals(List.of(
                "{\"type\":\"circle\",\"radius\":1.0}",
                "{\"type\":\"rectangle\",\"width\":2.0,\"height\":3.0}"), json);
    }

    @Test
    void newOperationWithoutTouchingShapes() {
        ShapeVisitor<String> namer = new ShapeVisitor<>() {
            @Override public String visitCircle(Circle c) { return "circle"; }
            @Override public String visitRectangle(Rectangle r) { return "rectangle"; }
        };
        assertEquals(List.of("circle", "rectangle"), shapes.stream().map(s -> s.accept(namer)).toList());
    }
}
