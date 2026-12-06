# Abstract Factory

> **Category:** Creational · **Reference:** [refactoring.guru/design-patterns/abstract-factory](https://refactoring.guru/design-patterns/abstract-factory)

## Intent
Produce families of related objects without specifying their concrete classes.

## Problem (before)
A UI application checks the operating system every time it creates a component.

```java
public String renderButton() {
    if ("windows".equals(os)) return new WindowsButton().paint();
    if ("mac".equals(os))     return new MacButton().paint();
    throw ...;
}
// ...and the same again in renderCheckbox(), renderMenu(), ...
```

- Nothing stops code from mixing a Windows button with a Mac checkbox.
- A new OS means editing every creation method.

## Solution (after)
A `GUIFactory` interface declares one creation method per product. Each concrete factory creates one consistent family. The OS is checked **once**, when the factory is chosen.

```java
Application app = new Application(GUIFactory.forOs("mac"));
app.render();   // "Mac button + Mac checkbox", always a matching family
```

## Structure
```mermaid
classDiagram
    class GUIFactory {
        <<interface>>
        +createButton() Button
        +createCheckbox() Checkbox
    }
    class Button {
        <<interface>>
        +paint()
    }
    class Checkbox {
        <<interface>>
        +paint()
    }
    GUIFactory <|.. WindowsFactory
    GUIFactory <|.. MacFactory
    Button <|.. WindowsButton
    Button <|.. MacButton
    Checkbox <|.. WindowsCheckbox
    Checkbox <|.. MacCheckbox
    Application --> GUIFactory
```

## When to use
- Code must work with several families of related products (themes, platforms, database vendors).
- You want to guarantee that products from one family are used together.

## Pros and cons
| Pros | Cons |
|---|---|
| Products are guaranteed to be compatible | Many new interfaces and classes |
| Client is decoupled from concrete products | Adding a new *kind* of product changes every factory |
| Open/Closed for new families | |

**Related:** often built from several [Factory Methods](factory-method.md). Concrete factories are frequently [Singletons](singleton.md).

## Code
- Before: [`Application.java`](../../src/main/java/com/designpatterns/creational/abstractfactory/before/Application.java)
- After: [`GUIFactory.java`](../../src/main/java/com/designpatterns/creational/abstractfactory/after/GUIFactory.java), [`Button.java`](../../src/main/java/com/designpatterns/creational/abstractfactory/after/Button.java), [`Checkbox.java`](../../src/main/java/com/designpatterns/creational/abstractfactory/after/Checkbox.java), [`Application.java`](../../src/main/java/com/designpatterns/creational/abstractfactory/after/Application.java)
- Tests: [before](../../src/test/java/com/designpatterns/creational/abstractfactory/before/ApplicationTest.java) · [after](../../src/test/java/com/designpatterns/creational/abstractfactory/after/ApplicationTest.java)
