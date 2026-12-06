# Strategy

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/strategy](https://refactoring.guru/design-patterns/strategy)

## Intent
Define a family of algorithms, put each one in a separate class, and make their objects interchangeable.

## Problem (before)
Every pricing rule is a branch in one method.

```java
return switch (customerType) {
    case "regular" -> amount;
    case "member"  -> amount * 90 / 100;
    case "vip"     -> amount * 80 / 100;
    default        -> throw new IllegalArgumentException(...);   // black-friday? edit me
};
```

- Every new rule edits this class.
- Rules can't be tested, reused or swapped independently.

## Solution (after)
`DiscountStrategy` is a functional interface, so a strategy can be a constant, a class, or a one-line lambda. `DiscountCalculator` (the context) uses whichever strategy it is given and can switch at runtime.

```java
DiscountStrategy blackFriday = amount -> amount / 2;
new DiscountCalculator(blackFriday).finalPrice(10_000);   // 5_000
```

> Amounts are in **cents** (`long`) so money arithmetic stays exact.

## Structure
```mermaid
classDiagram
    class DiscountCalculator {
        -strategy: DiscountStrategy
        +setStrategy(s)
        +finalPrice(amount)
    }
    class DiscountStrategy {
        <<interface>>
        +apply(amount) long
    }
    DiscountCalculator o--> DiscountStrategy
    DiscountStrategy <|.. NONE
    DiscountStrategy <|.. MEMBER
    DiscountStrategy <|.. VIP
    DiscountStrategy <|.. lambda
```

> JDK example: `Comparator` passed to `List.sort`.

## When to use
- You need different variants of an algorithm and want to switch between them at runtime.
- A class has a large conditional that selects between variants of the same behaviour.
- You want to isolate business logic from algorithm details.

## Pros and cons
| Pros | Cons |
|---|---|
| Swap algorithms at runtime | Clients must know the strategies to pick one |
| Each algorithm is isolated and testable | Overkill when there are only a couple of fixed algorithms |
| Open/Closed: new strategies without editing the context | |

**Related:** [State](state.md) looks the same, but states switch themselves. [Template Method](template-method.md) varies parts of an algorithm through inheritance, while Strategy varies the whole algorithm through composition. [Command](command.md) parametrises *what* to do, and Strategy parametrises *how*.

## Code
- Before: [`DiscountCalculator.java`](../../src/main/java/com/designpatterns/behavioral/strategy/before/DiscountCalculator.java)
- After: [`DiscountStrategy.java`](../../src/main/java/com/designpatterns/behavioral/strategy/after/DiscountStrategy.java), [`DiscountCalculator.java`](../../src/main/java/com/designpatterns/behavioral/strategy/after/DiscountCalculator.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/strategy/before/DiscountCalculatorTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/strategy/after/DiscountCalculatorTest.java)
