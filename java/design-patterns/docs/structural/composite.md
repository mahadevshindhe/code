# Composite

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/composite](https://refactoring.guru/design-patterns/composite)

## Intent
Compose objects into tree structures and work with them as if they were individual objects.

## Problem (before)
An order contains products and boxes, and boxes can contain more boxes. The calculator walks the tree itself.

```java
if (item instanceof Product p) return p.price;
if (item instanceof Box b) { for (Object child : b.contents) sum += total(child); ... }
throw new IllegalArgumentException("Unknown item");
```

- The client must know every element type and the tree's internals.
- `List<Object>` accepts anything, so errors appear only at runtime.

## Solution (after)
Leaves (`Product`) and containers (`Box`) implement one interface, `OrderItem.price()`. A box answers by summing its children recursively.

```java
OrderItem order = new Box().add(new Product("phone", 500))
                           .add(new Box().add(new Product("charger", 20)));
order.price();   // 520
```

## Structure
```mermaid
classDiagram
    class OrderItem {
        <<interface>>
        +price() int
    }
    class Product {
        +name
        +price()
    }
    class Box {
        -contents: List~OrderItem~
        +add(item)
        +price()
    }
    OrderItem <|.. Product
    OrderItem <|.. Box
    Box o--> "*" OrderItem : children
```

## When to use
- Your model is a tree (file systems, UI components, org charts, menus, orders).
- Clients should treat simple and complex elements the same way.

## Pros and cons
| Pros | Cons |
|---|---|
| Recursive structures become simple to use | A common interface can be too general for very different elements |
| Open/Closed: new element types fit in | |

**Related:** [Builder](../creational/builder.md) can create composite trees. [Iterator](../behavioral/iterator.md) and [Visitor](../behavioral/visitor.md) traverse or operate on them. [Decorator](decorator.md) has a similar structure but only one child.

## Code
- Before: [`PriceCalculator.java`](../../src/main/java/com/designpatterns/structural/composite/before/PriceCalculator.java)
- After: [`OrderItem.java`](../../src/main/java/com/designpatterns/structural/composite/after/OrderItem.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/composite/before/PriceCalculatorTest.java) · [after](../../src/test/java/com/designpatterns/structural/composite/after/OrderItemTest.java)
