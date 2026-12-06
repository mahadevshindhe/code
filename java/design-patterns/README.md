# Java Design Patterns: Before & After

All **22 classic design patterns** from the [refactoring.guru catalog](https://refactoring.guru/design-patterns/catalog), implemented in Java 21.

Each pattern has two versions side by side:

| | |
|---|---|
| **`before`** | Working code with the problem the pattern solves (conditionals, duplication, class explosion, tight coupling...) |
| **`after`** | The same use case refactored with the pattern |

Each side has its own tests. The **before** tests make the problem visible (names start with `problem_`). The **after** tests show that the pattern fixes it.

---

## Quick start

Requirements: **JDK 21+** and **Maven 3.9+**.

```bash
mvn test                                         # run all 91 tests
mvn test -Dtest='*Logistics*'                    # run tests for one pattern
mvn test -Dtest='com.designpatterns.behavioral.**'   # one category
```

## Project layout

```
design-patterns/
├── pom.xml
├── docs/                                 one page per pattern
│   ├── creational/  structural/  behavioral/
└── src/
    ├── main/java/com/designpatterns/
    │   └── <category>/<pattern>/
    │       ├── before/                   the problem
    │       └── after/                    the pattern applied
    └── test/java/com/designpatterns/
        └── <category>/<pattern>/{before,after}/
```

**Code conventions**
- Each file holds one public type. Small implementations of it (for example `Truck`, `Ship` for `Transport`) are package-private classes in the same file, so a pattern reads top to bottom in a few files.
- Tests live in the same package as the code, so they can reach package-private types.
- The class Javadoc of every `before` class explains what is wrong. The `after` Javadoc explains how the pattern fixes it.
- Money is handled in cents (`long`) wherever arithmetic happens.

## Pattern catalog

### Creational: how objects are created

| Pattern | Example use case | Problem in `before` | Docs |
|---|---|---|---|
| Factory Method | Logistics: truck / ship / plane | `if/else` on transport type inside the service | [📄](docs/creational/factory-method.md) |
| Abstract Factory | Cross-platform UI (Windows / Mac) | OS checks in every method; families can be mixed | [📄](docs/creational/abstract-factory.md) |
| Builder | House with optional parts | Telescoping constructors, unreadable booleans | [📄](docs/creational/builder.md) |
| Prototype | Copying shapes | Copier needs `instanceof` and exposed fields | [📄](docs/creational/prototype.md) |
| Singleton | Application config | Multiple instances, repeated loads, split state | [📄](docs/creational/singleton.md) |

### Structural: how objects are composed

| Pattern | Example use case | Problem in `before` | Docs |
|---|---|---|---|
| Adapter | Legacy payment gateway | Unit conversion and branching in business code | [📄](docs/structural/adapter.md) |
| Bridge | Remotes × devices | N × M subclasses, duplicated logic | [📄](docs/structural/bridge.md) |
| Composite | Order of products and boxes | Client walks the tree with `instanceof` | [📄](docs/structural/composite.md) |
| Decorator | Email / SMS / Slack notifications | One subclass per channel combination | [📄](docs/structural/decorator.md) |
| Facade | Video conversion library | Client orchestrates 4 subsystem classes | [📄](docs/structural/facade.md) |
| Flyweight | Forest of trees | Every tree holds its own heavy texture | [📄](docs/structural/flyweight.md) |
| Proxy | Caching a slow video service | Same video downloaded on every request | [📄](docs/structural/proxy.md) |

### Behavioral: how objects communicate

| Pattern | Example use case | Problem in `before` | Docs |
|---|---|---|---|
| Chain of Responsibility | Request auth / role / validation | All checks hard-coded in one method | [📄](docs/behavioral/chain-of-responsibility.md) |
| Command | Text editor with undo | UI mutates state directly; no undo | [📄](docs/behavioral/command.md) |
| Iterator | Book shelf traversal | Internal array exposed to clients | [📄](docs/behavioral/iterator.md) |
| Mediator | Chat room | Users wired to each other (n² links) | [📄](docs/behavioral/mediator.md) |
| Memento | Editor undo snapshots | Public setters break encapsulation | [📄](docs/behavioral/memento.md) |
| Observer | Store product notifications | Store calls every consumer directly | [📄](docs/behavioral/observer.md) |
| State | Document workflow | `switch` on a state string in every method | [📄](docs/behavioral/state.md) |
| Strategy | Customer discounts | One `switch` per pricing rule | [📄](docs/behavioral/strategy.md) |
| Template Method | CSV / JSON reports | Same algorithm copied into each class | [📄](docs/behavioral/template-method.md) |
| Visitor | Shape area / JSON export | Every operation added to every shape | [📄](docs/behavioral/visitor.md) |

## How to study a pattern

1. Read the pattern's page in [`docs/`](docs). Each page has the same sections: Intent → Problem → Solution → Structure diagram → When to use → Pros & cons → Related patterns → Code links.
2. Open the `before` package and find the pain point described in the class Javadoc.
3. Run the `before` test. The `problem_*` tests show the issue.
4. Open the `after` package and compare the two versions.
5. Run the `after` test, then try extending it (add a transport, a notifier channel, a state...) and notice which files you *don't* have to touch.

## Choosing a pattern

| If your code has... | Consider |
|---|---|
| `if/switch` choosing which class to `new` | Factory Method, Abstract Factory |
| Constructors with many optional parameters | Builder |
| `if/switch` choosing an algorithm | Strategy |
| `if/switch` on a status field in many methods | State |
| A subclass per combination of features | Decorator, Bridge |
| An incompatible third-party API | Adapter |
| Clients orchestrating many library classes | Facade |
| Objects that must react to another object's changes | Observer |
| A need for undo | Command, Memento |
| A tree of part–whole objects | Composite (+ Visitor / Iterator) |
| The same algorithm copied with small differences | Template Method |
| Many objects referencing each other directly | Mediator |
| A sequence of checks or filters | Chain of Responsibility |

## References
- [refactoring.guru: Design Patterns Catalog](https://refactoring.guru/design-patterns/catalog)
- Gamma, Helm, Johnson, Vlissides: *Design Patterns: Elements of Reusable Object-Oriented Software* (1994)
- Joshua Bloch: *Effective Java*, 3rd ed. (Builder, Singleton, `Cloneable`)
