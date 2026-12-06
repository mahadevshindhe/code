# State

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/state](https://refactoring.guru/design-patterns/state)

## Intent
Let an object alter its behaviour when its internal state changes. It appears as if the object changed its class.

## Problem (before)
A document workflow (draft → moderation → published) uses a state string checked in every method.

```java
switch (state) {
    case "draft"      -> state = "moderation";
    case "moderation" -> { if (userIsAdmin) state = "published"; }
    ...
}
```

- Adding a state ("archived") means editing every `switch`.
- Transition rules are scattered across methods and easily become inconsistent.

## Solution (after)
Each state is a class implementing `DocumentState`. Each method returns the **next** state. The `Document` context delegates to its current state.

```java
public void publish() { state = state.publish(this); }
```

## Structure
```mermaid
classDiagram
    class Document {
        -state: DocumentState
        +publish()
        +reject()
        +state()
    }
    class DocumentState {
        <<interface>>
        +publish(doc) DocumentState
        +reject() DocumentState
        +label()
    }
    Document o--> DocumentState
    DocumentState <|.. Draft
    DocumentState <|.. Moderation
    DocumentState <|.. Published
```

```mermaid
stateDiagram-v2
    [*] --> Draft
    Draft --> Moderation : publish
    Moderation --> Published : publish (admin)
    Moderation --> Draft : reject
```

## When to use
- An object behaves differently depending on its state, there are many states, and the state-specific code changes often.
- A class is polluted with large conditionals on field values.

## Pros and cons
| Pros | Cons |
|---|---|
| Single Responsibility: one class per state | Overkill for a few rarely changing states |
| Open/Closed: new states without editing others | |
| Removes bulky conditionals | |

**Related:** structurally like [Strategy](strategy.md). The difference is that states know about each other and trigger transitions, while strategies are independent and chosen by the client. [Bridge](../structural/bridge.md) also delegates to a composed object.

## Code
- Before: [`Document.java`](../../src/main/java/com/designpatterns/behavioral/state/before/Document.java)
- After: [`Document.java`](../../src/main/java/com/designpatterns/behavioral/state/after/Document.java), [`DocumentState.java`](../../src/main/java/com/designpatterns/behavioral/state/after/DocumentState.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/state/before/DocumentTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/state/after/DocumentTest.java)
