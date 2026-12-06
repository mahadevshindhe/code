# Builder

> **Category:** Creational · **Reference:** [refactoring.guru/design-patterns/builder](https://refactoring.guru/design-patterns/builder)

## Intent
Construct complex objects step by step. The same construction process can produce different configurations.

## Problem (before)
A `House` with many optional parts uses **telescoping constructors**.

```java
new House(4, 2, 6, true, false, true);   // which boolean is the pool?
```

- Calls are unreadable, and swapped arguments of the same type still compile.
- Each new optional part needs another constructor overload.
- No single place validates the combination (a house with 0 doors is accepted).

## Solution (after)
A nested `Builder` collects the parts through named, chainable methods. `build()` validates once and returns an immutable `House`.

```java
House house = House.builder()
        .doors(2).windows(6)
        .withGarage().withPool()
        .build();            // throws IllegalStateException if invalid
```

## Structure
```mermaid
classDiagram
    class House {
        -walls
        -doors
        -windows
        -hasGarage
        -hasPool
        -hasGarden
        +builder() Builder
    }
    class Builder {
        +walls(n)
        +doors(n)
        +windows(n)
        +withGarage()
        +withPool()
        +withGarden()
        +build() House
    }
    House +-- Builder
    Builder ..> House : builds
```

> This is the common Java variant (Effective Java, item 2). The full GoF form adds a *Director* that runs a fixed sequence of builder steps, and several builders that produce different products.

## When to use
- Constructors have many parameters, especially optional ones of the same type.
- You want immutable objects that are validated before they exist.
- The same steps should create different representations.

## Pros and cons
| Pros | Cons |
|---|---|
| Readable, self-documenting construction | Extra class to maintain |
| Immutable result, validated in one place | Somewhat more verbose than a constructor for small objects |
| Defaults are explicit | |

**Related:** [Abstract Factory](abstract-factory.md) returns a product immediately, while Builder assembles it in steps. Builders are useful for creating [Composite](../structural/composite.md) trees.

## Code
- Before: [`House.java`](../../src/main/java/com/designpatterns/creational/builder/before/House.java)
- After: [`House.java`](../../src/main/java/com/designpatterns/creational/builder/after/House.java)
- Tests: [before](../../src/test/java/com/designpatterns/creational/builder/before/HouseTest.java) · [after](../../src/test/java/com/designpatterns/creational/builder/after/HouseTest.java)
