# Prototype

> **Category:** Creational · **Reference:** [refactoring.guru/design-patterns/prototype](https://refactoring.guru/design-patterns/prototype)

## Intent
Copy existing objects without making your code depend on their classes.

## Problem (before)
A `ShapeCopier` copies shapes from the outside.

```java
if (shape instanceof Circle c)    return new Circle(c.x, c.y, c.color, c.radius);
if (shape instanceof Rectangle r) return new Rectangle(r.x, r.y, r.color, r.width, r.height);
throw new IllegalArgumentException("Don't know how to copy " + ...);
```

- The copier must know every concrete class, so each new shape (`Triangle`) needs a new branch.
- Fields must be exposed so outside code can read them. Private state could not be copied.

## Solution (after)
Each shape implements `copy()` using a private **copy constructor**. Clients copy through the abstract type.

```java
Shape copy = anyShape.copy();   // no instanceof, private fields stay private
```

## Structure
```mermaid
classDiagram
    class Shape {
        <<abstract>>
        -x
        -y
        -color
        #Shape(Shape source)
        +copy() Shape
    }
    class Circle {
        -radius
        +copy() Circle
    }
    class Rectangle {
        -width
        -height
        +copy() Rectangle
    }
    Shape <|-- Circle
    Shape <|-- Rectangle
```

> Java's `Cloneable`/`Object.clone()` is a built-in version of this idea, but it is widely considered broken (shallow copies, no constructor call, checked exception). Copy constructors behind a `copy()` method are the recommended way.

## When to use
- Code must copy objects whose concrete class it doesn't know (for example objects from third-party code behind an interface).
- You want to replace many subclasses that differ only in initial configuration with preconfigured prototypes.

## Pros and cons
| Pros | Cons |
|---|---|
| Copy without coupling to concrete classes | Deep copies of objects with circular references are tricky |
| Encapsulation is preserved | Each class must implement `copy()` correctly |
| Preconfigured prototypes replace subclasses | |

**Related:** an alternative to [Factory Method](factory-method.md) when creation by copying is cheaper. Works well with [Composite](../structural/composite.md) and [Decorator](../structural/decorator.md) for cloning complex structures.

## Code
- Before: [`Shape.java`](../../src/main/java/com/designpatterns/creational/prototype/before/Shape.java), [`ShapeCopier.java`](../../src/main/java/com/designpatterns/creational/prototype/before/ShapeCopier.java)
- After: [`Shape.java`](../../src/main/java/com/designpatterns/creational/prototype/after/Shape.java)
- Tests: [before](../../src/test/java/com/designpatterns/creational/prototype/before/ShapeCopierTest.java) · [after](../../src/test/java/com/designpatterns/creational/prototype/after/ShapeTest.java)
