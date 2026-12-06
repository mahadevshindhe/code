# Observer

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/observer](https://refactoring.guru/design-patterns/observer)

## Intent
Define a subscription mechanism that notifies multiple objects about events that happen to the object they're observing.

## Problem (before)
The store calls each interested party directly.

```java
public void addProduct(String p) {
    email.notifyCustomers("New product: " + p);
    audit.record("New product: " + p);
    // SMS? analytics? → edit Store again
}
```

- `Store` is coupled to every consumer.
- Listeners can't be added or removed at runtime.

## Solution (after)
The publisher (`Store`) owns an `EventManager`. Subscribers implement `EventListener` and register for event types. The store announces events without knowing who listens.

```java
store.events().subscribe("newProduct", (type, data) -> sendEmail(data));
store.events().subscribe("newProduct", (type, data) -> audit(data));
store.addProduct("iPhone");
```

## Structure
```mermaid
classDiagram
    class Store {
        -events: EventManager
        +addProduct(p)
    }
    class EventManager {
        -listeners: Map
        +subscribe(type, l)
        +unsubscribe(type, l)
        +notify(type, data)
    }
    class EventListener {
        <<interface>>
        +update(type, data)
    }
    Store --> EventManager
    EventManager o--> "*" EventListener
```

> Real-world examples: Swing/JavaFX listeners, Spring `ApplicationEvent` / `@EventListener`, `java.util.concurrent.Flow` (reactive streams).

## When to use
- Changes in one object require changing others, and the set of those objects isn't known in advance or changes dynamically.
- Some objects must observe others only for a limited time.

## Pros and cons
| Pros | Cons |
|---|---|
| Open/Closed: new subscribers, no publisher changes | Notification order is not guaranteed |
| Relationships set up at runtime | Forgotten subscriptions leak memory (lapsed listener problem) |

**Related:** [Mediator](mediator.md) often uses Observer internally. [Chain of Responsibility](chain-of-responsibility.md) passes a request along a chain until it is handled, while Observer broadcasts to all subscribers.

## Code
- Before: [`Store.java`](../../src/main/java/com/designpatterns/behavioral/observer/before/Store.java)
- After: [`Store.java`](../../src/main/java/com/designpatterns/behavioral/observer/after/Store.java), [`EventManager.java`](../../src/main/java/com/designpatterns/behavioral/observer/after/EventManager.java), [`EventListener.java`](../../src/main/java/com/designpatterns/behavioral/observer/after/EventListener.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/observer/before/StoreTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/observer/after/StoreTest.java)
