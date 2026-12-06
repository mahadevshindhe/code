# Mediator

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/mediator](https://refactoring.guru/design-patterns/mediator)

## Intent
Reduce chaotic dependencies between objects. Objects stop talking directly and collaborate only through a mediator object.

## Problem (before)
Chat users keep direct references to each other.

```java
alice.addContact(bob);   // forgot alice → carol
alice.send("hi");        // carol never receives it, and nothing warns you
```

- Each newcomer must be wired to every existing member (*n²* links).
- Users can't be reused outside this web of references.

## Solution (after)
A `ChatRoom` mediator owns the membership and routing. Users only know the room.

```java
ChatRoom room = new ChatRoom();
User alice = room.join("alice");
room.join("bob"); room.join("carol");
alice.send("hi");   // the room delivers to everyone else
```

## Structure
```mermaid
classDiagram
    class ChatRoom {
        -members: List~User~
        +join(name) User
        ~broadcast(from, msg)
    }
    class User {
        -name
        -room
        +send(msg)
        ~receive(msg)
        +inbox()
    }
    ChatRoom o--> "*" User
    User --> ChatRoom : mediator
```

## When to use
- Classes are hard to change because they are tightly coupled to many others.
- You can't reuse a component because it depends on too many others.
- Many subclasses exist only to reuse a behaviour in a different context.

## Pros and cons
| Pros | Cons |
|---|---|
| Single place for communication rules | The mediator can grow into a "god object" |
| Components are decoupled and reusable | |
| Open/Closed: new mediators without changing components | |

**Related:** [Observer](observer.md) is often used to implement a mediator. In [Facade](../structural/facade.md) the subsystem doesn't know the facade, while in Mediator colleagues know the mediator. [Chain of Responsibility](chain-of-responsibility.md), [Command](command.md) and Observer are other ways to connect senders and receivers.

## Code
- Before: [`User.java`](../../src/main/java/com/designpatterns/behavioral/mediator/before/User.java)
- After: [`ChatRoom.java`](../../src/main/java/com/designpatterns/behavioral/mediator/after/ChatRoom.java), [`User.java`](../../src/main/java/com/designpatterns/behavioral/mediator/after/User.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/mediator/before/UserTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/mediator/after/ChatRoomTest.java)
