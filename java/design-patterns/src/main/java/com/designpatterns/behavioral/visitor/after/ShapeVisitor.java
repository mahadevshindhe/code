package com.designpatterns.behavioral.visitor.after;

import java.util.Locale;

/** One method per element type; one implementation per operation. */
public interface ShapeVisitor<R> {
    R visitCircle(Circle circle);
    R visitRectangle(Rectangle rectangle);
}

class AreaVisitor implements ShapeVisitor<Double> {
    @Override public Double visitCircle(Circle c) { return Math.PI * c.radius() * c.radius(); }
    @Override public Double visitRectangle(Rectangle r) { return r.width() * r.height(); }
}

class JsonExportVisitor implements ShapeVisitor<String> {
    @Override public String visitCircle(Circle c) {
        return String.format(Locale.ROOT, "{\"type\":\"circle\",\"radius\":%.1f}", c.radius());
    }

    @Override public String visitRectangle(Rectangle r) {
        return String.format(Locale.ROOT, "{\"type\":\"rectangle\",\"width\":%.1f,\"height\":%.1f}", r.width(), r.height());
    }
}
