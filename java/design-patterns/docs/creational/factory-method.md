# Factory Method

> **Category:** Creational · **Reference:** [refactoring.guru/design-patterns/factory-method](https://refactoring.guru/design-patterns/factory-method)

## Intent
Define a method for creating objects in a superclass, and let subclasses decide which concrete class to create.

## Problem (before)
A logistics service creates trucks and ships itself, using `if/else` on a transport type.

```java
if ("road".equals(type)) return new Truck().deliver(cargo);
else if ("sea".equals(type)) return new Ship().deliver(cargo);
throw new IllegalArgumentException(...);
```

- Adding air freight means editing the service. This breaks the **Open/Closed principle**.
- The delivery logic is coupled to every concrete transport class.

## Solution (after)
The creation step moves into an overridable **factory method**, `createTransport()`. The shared algorithm, `planDelivery()`, depends only on the `Transport` interface.

```java
public abstract class Logistics {
    protected abstract Transport createTransport();   // factory method
    public String planDelivery(String cargo) { return createTransport().deliver(cargo); }
}
class AirLogistics extends Logistics {                 // new type, no edits elsewhere
    protected Transport createTransport() { return new Plane(); }
}
```

## Structure
```mermaid
classDiagram
    class Logistics {
        <<abstract>>
        +planDelivery(cargo)
        #createTransport() Transport
    }
    class Transport {
        <<interface>>
        +deliver(cargo)
    }
    Logistics <|-- RoadLogistics
    Logistics <|-- SeaLogistics
    Logistics <|-- AirLogistics
    Transport <|.. Truck
    Transport <|.. Ship
    Transport <|.. Plane
    Logistics ..> Transport : creates
```

## When to use
- You don't know ahead of time which exact types your code must work with.
- You want users of a library or framework to extend its internal components.
- You want to reuse existing objects (pooling or caching) instead of always creating new ones.

## Pros and cons
| Pros | Cons |
|---|---|
| Loose coupling between creator and products | One subclass per product type can add many classes |
| Single Responsibility: creation code lives in one place | |
| Open/Closed: add products without editing clients | |

**Related:** often evolves into [Abstract Factory](abstract-factory.md). It is a specialisation of [Template Method](../behavioral/template-method.md).

## Code
- Before: [`LogisticsService.java`](../../src/main/java/com/designpatterns/creational/factorymethod/before/LogisticsService.java)
- After: [`Logistics.java`](../../src/main/java/com/designpatterns/creational/factorymethod/after/Logistics.java), [`Transport.java`](../../src/main/java/com/designpatterns/creational/factorymethod/after/Transport.java)
- Tests: [before](../../src/test/java/com/designpatterns/creational/factorymethod/before/LogisticsServiceTest.java) · [after](../../src/test/java/com/designpatterns/creational/factorymethod/after/LogisticsTest.java)
