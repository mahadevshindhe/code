# Visitor

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/visitor](https://refactoring.guru/design-patterns/visitor)

## Intent
Separate algorithms from the objects on which they operate.

## Problem (before)
Every new operation is added to every shape class.

```java
public interface Shape {
    double area();
    String toJson();
    // String toXml();  ← every shape must change again
}
```

- Shapes fill up with unrelated concerns (geometry, serialisation, rendering...).
- Each new operation touches all element classes.

## Solution (after)
Shapes only implement `accept(visitor)` and call back the matching `visitXxx` method (**double dispatch**). Each operation is a separate `ShapeVisitor<R>` implementation.

```java
double area = shape.accept(new AreaVisitor());
String json = shape.accept(new JsonExportVisitor());
```

## Structure
```mermaid
classDiagram
    class Shape {
        <<interface>>
        +accept(visitor) R
    }
    class ShapeVisitor~R~ {
        <<interface>>
        +visitCircle(c) R
        +visitRectangle(r) R
    }
    Shape <|.. Circle
    Shape <|.. Rectangle
    ShapeVisitor <|.. AreaVisitor
    ShapeVisitor <|.. JsonExportVisitor
    Circle ..> ShapeVisitor : visitCircle(this)
    Rectangle ..> ShapeVisitor : visitRectangle(this)
```

> **Modern Java alternative:** with a `sealed interface Shape permits Circle, Rectangle`, an exhaustive `switch (shape) { case Circle c -> ...; case Rectangle r -> ... }` gives the same "new operation without touching shapes" benefit. The compiler still flags every switch when a new shape is added.

## When to use
- You need to perform many unrelated operations on a stable set of element classes.
- You want to keep auxiliary behaviour (export, reporting) out of domain classes.

## Pros and cons
| Pros | Cons |
|---|---|
| Open/Closed for new operations | Adding a new element type changes every visitor |
| Related behaviour is grouped in one class | Visitors may need access to elements' internals |
| Visitors can accumulate state while traversing | |

**Related:** often traverses a [Composite](../structural/composite.md) tree, sometimes with an [Iterator](iterator.md). It is a more powerful form of [Command](command.md) that works across different element types.

## Code
- Before: [`Shape.java`](../../src/main/java/com/designpatterns/behavioral/visitor/before/Shape.java)
- After: [`Shape.java`](../../src/main/java/com/designpatterns/behavioral/visitor/after/Shape.java), [`ShapeVisitor.java`](../../src/main/java/com/designpatterns/behavioral/visitor/after/ShapeVisitor.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/visitor/before/ShapeTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/visitor/after/ShapeVisitorTest.java)
