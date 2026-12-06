# Bridge

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/bridge](https://refactoring.guru/design-patterns/bridge)

## Intent
Split a large class, or a set of closely related classes, into two separate hierarchies, *abstraction* and *implementation*, that can be developed independently.

## Problem (before)
Remote type and device type are combined through inheritance.

```
Remote
├── BasicTvRemote      └── AdvancedTvRemote
└── BasicRadioRemote   └── AdvancedRadioRemote
```

- 2 remotes × 2 devices = 4 classes. Adding a speaker or a voice remote multiplies the count.
- Volume and mute logic is copied into every combination.

## Solution (after)
Use composition instead of inheritance. A `RemoteControl` (abstraction) **holds** a `Device` (implementation). The two hierarchies grow separately: *N + M* classes instead of *N × M*.

```java
new AdvancedRemoteControl(new Radio()).mute();   // any remote × any device
```

## Structure
```mermaid
classDiagram
    class RemoteControl {
        #device: Device
        +volumeUp()
    }
    class Device {
        <<interface>>
        +name()
        +volume()
        +setVolume(v)
    }
    RemoteControl <|-- AdvancedRemoteControl
    RemoteControl o--> Device : bridge
    Device <|.. Tv
    Device <|.. Radio
```

## When to use
- A class varies along two (or more) independent dimensions.
- You want to switch implementations at runtime.
- You want to split a monolithic class with several variants of some feature (for example cross-platform code).

## Pros and cons
| Pros | Cons |
|---|---|
| Avoids class explosion | More indirection; can be overkill for one dimension |
| Abstraction and implementation evolve independently | |
| Client works with high-level abstraction only | |

**Related:** looks like [Adapter](adapter.md) but is designed up front. [Abstract Factory](../creational/abstract-factory.md) can create matching abstraction and implementation pairs. Structurally similar to [State](../behavioral/state.md) and [Strategy](../behavioral/strategy.md).

## Code
- Before: [`Remote.java`](../../src/main/java/com/designpatterns/structural/bridge/before/Remote.java)
- After: [`RemoteControl.java`](../../src/main/java/com/designpatterns/structural/bridge/after/RemoteControl.java), [`Device.java`](../../src/main/java/com/designpatterns/structural/bridge/after/Device.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/bridge/before/RemoteTest.java) · [after](../../src/test/java/com/designpatterns/structural/bridge/after/RemoteControlTest.java)
