# Template Method

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/template-method](https://refactoring.guru/design-patterns/template-method)

## Intent
Define the skeleton of an algorithm in a superclass, and let subclasses override specific steps without changing its structure.

## Problem (before)
`CsvReport` and `JsonReport` both clean the input, parse numbers, total them and format a report. Only the parsing step differs, yet the whole algorithm is copied into both.

```java
String data = raw.strip();                       // duplicated
List<Integer> values = /* format-specific */;
int total = values.stream()...sum();             // duplicated
return "Report: " + values.size() + ...;         // duplicated
```

A fix to any shared step must be copied into every class.

## Solution (after)
`DataReport.generate()` is the **template method**. It is `final` and fixes the order of the steps. Subclasses implement the required `parse()` step and may override the optional `title()` **hook**.

```java
public final String generate(String raw) {
    List<Integer> values = parse(raw.strip());   // abstract step
    int total = ...;
    return title() + ": " + values.size() + " values, total " + total;   // hook
}
```

## Structure
```mermaid
classDiagram
    class DataReport {
        <<abstract>>
        +generate(raw) String
        #parse(data) List*
        #title() String
    }
    DataReport <|-- CsvReport
    DataReport <|-- JsonReport
    class JsonReport {
        #parse(data)
        #title()
    }
    class CsvReport {
        #parse(data)
    }
```

> JDK examples: `AbstractList` (implement `get` and `size`, inherit the rest), `InputStream.read(byte[])` built on `read()`.

## When to use
- Several classes contain nearly identical algorithms with small differences.
- Clients should be able to extend only particular steps of an algorithm, not its structure.

## Pros and cons
| Pros | Cons |
|---|---|
| Duplicate code moves into the superclass | Clients are limited by the skeleton |
| Clients override only what they need | Inheritance-based, so less flexible than composition |
| | Many steps make it harder to maintain |

**Related:** [Factory Method](../creational/factory-method.md) is a specialisation of Template Method. [Strategy](strategy.md) varies behaviour through composition at runtime, while Template Method varies it through inheritance at compile time.

## Code
- Before: [`CsvReport.java`](../../src/main/java/com/designpatterns/behavioral/templatemethod/before/CsvReport.java)
- After: [`DataReport.java`](../../src/main/java/com/designpatterns/behavioral/templatemethod/after/DataReport.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/templatemethod/before/CsvReportTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/templatemethod/after/DataReportTest.java)
