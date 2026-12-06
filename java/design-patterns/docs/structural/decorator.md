# Decorator

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/decorator](https://refactoring.guru/design-patterns/decorator)

## Intent
Attach new behaviour to objects by placing them inside wrapper objects that contain the behaviour.

## Problem (before)
Notifications can go out through Email, SMS and Slack in any combination. With inheritance, each combination is a subclass.

```
EmailNotifier
├── EmailSmsNotifier ── EmailSmsSlackNotifier
└── EmailSlackNotifier
```

- The number of classes grows exponentially with the number of channels.
- Combinations are fixed at compile time, so users can't choose channels at runtime.

## Solution (after)
Each channel is a **decorator** that implements `Notifier`, wraps another `Notifier`, and adds its own step. Decorators stack at runtime.

```java
Notifier n = new SlackDecorator(new SmsDecorator(new EmailNotifier()));
n.send("hi");   // [Email: hi, SMS: hi, Slack: hi]
```

## Structure
```mermaid
classDiagram
    class Notifier {
        <<interface>>
        +send(msg) List
    }
    class NotifierDecorator {
        <<abstract>>
        -wrapped: Notifier
        +send(msg)
        #channel()
    }
    Notifier <|.. EmailNotifier
    Notifier <|.. NotifierDecorator
    NotifierDecorator o--> Notifier : wraps
    NotifierDecorator <|-- SmsDecorator
    NotifierDecorator <|-- SlackDecorator
```

> JDK example: `new BufferedReader(new InputStreamReader(new FileInputStream(f)))`.

## When to use
- You need to add responsibilities to objects at runtime without affecting other objects.
- Extending by inheritance is impossible (`final` classes) or leads to an explosion of subclasses.

## Pros and cons
| Pros | Cons |
|---|---|
| Add or remove behaviour at runtime | Removing a specific wrapper from the middle of a stack is hard |
| Combine behaviours freely | Behaviour can depend on decorator order |
| Single Responsibility: one concern per class | Deeply wrapped objects are harder to debug |

**Related:** [Adapter](adapter.md) changes the interface, while Decorator keeps it. [Proxy](proxy.md) has the same structure but manages access, not features. [Chain of Responsibility](../behavioral/chain-of-responsibility.md) handlers can stop the flow, but decorators can't.

## Code
- Before: [`EmailNotifier.java`](../../src/main/java/com/designpatterns/structural/decorator/before/EmailNotifier.java)
- After: [`Notifier.java`](../../src/main/java/com/designpatterns/structural/decorator/after/Notifier.java), [`NotifierDecorator.java`](../../src/main/java/com/designpatterns/structural/decorator/after/NotifierDecorator.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/decorator/before/EmailNotifierTest.java) · [after](../../src/test/java/com/designpatterns/structural/decorator/after/NotifierDecoratorTest.java)
