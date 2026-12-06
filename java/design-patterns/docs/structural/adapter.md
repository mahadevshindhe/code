# Adapter

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/adapter](https://refactoring.guru/design-patterns/adapter)

## Intent
Allow objects with incompatible interfaces to collaborate.

## Problem (before)
Checkout talks to two payment APIs with different shapes. The modern one takes `pay(double)`. The legacy third-party one takes `makePayment(String cents, String currency)`.

```java
if ("modern".equals(provider)) return modern.pay(amount);
if ("legacy".equals(provider)) {
    long cents = Math.round(amount * 100);
    return legacy.makePayment(String.valueOf(cents), "USD");
}
```

- Conversion logic leaks into business code and repeats in every place that pays.
- Each new provider adds another branch.

## Solution (after)
Define the interface the application wants (`PaymentProcessor`). Wrap the legacy system in a `LegacyPaymentAdapter` that implements it and does the conversion in one place.

```java
PaymentProcessor processor = new LegacyPaymentAdapter(new LegacyPaymentSystem());
new CheckoutService(processor).checkout(12.50);   // "LEGACY OK 1250 USD"
```

## Structure
```mermaid
classDiagram
    class PaymentProcessor {
        <<interface>>
        +pay(amount)
    }
    class LegacyPaymentSystem {
        +makePayment(cents, currency)
    }
    PaymentProcessor <|.. ModernPaymentGateway
    PaymentProcessor <|.. LegacyPaymentAdapter
    LegacyPaymentAdapter --> LegacyPaymentSystem : adaptee
    CheckoutService --> PaymentProcessor
```

> This is an **object adapter** (composition). A *class adapter* extends the adaptee instead. It needs multiple inheritance of classes, so in Java it is rarely possible.

## When to use
- You want to use an existing class whose interface doesn't match the rest of your code.
- You want to reuse several existing subclasses that lack common functionality you can't add to them.

## Pros and cons
| Pros | Cons |
|---|---|
| Single Responsibility: conversion is isolated | Extra classes; sometimes changing the service is simpler |
| Open/Closed: new adapters, no client changes | |

**Related:** [Bridge](bridge.md) is designed up front, while Adapter retrofits existing code. [Decorator](decorator.md) keeps the interface and adds behaviour, while Adapter changes the interface. [Facade](facade.md) defines a new, simpler interface for a whole subsystem.

## Code
- Before: [`CheckoutService.java`](../../src/main/java/com/designpatterns/structural/adapter/before/CheckoutService.java)
- After: [`PaymentProcessor.java`](../../src/main/java/com/designpatterns/structural/adapter/after/PaymentProcessor.java), [`LegacyPaymentAdapter.java`](../../src/main/java/com/designpatterns/structural/adapter/after/LegacyPaymentAdapter.java), [`LegacyPaymentSystem.java`](../../src/main/java/com/designpatterns/structural/adapter/after/LegacyPaymentSystem.java), [`CheckoutService.java`](../../src/main/java/com/designpatterns/structural/adapter/after/CheckoutService.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/adapter/before/CheckoutServiceTest.java) · [after](../../src/test/java/com/designpatterns/structural/adapter/after/CheckoutServiceTest.java)
