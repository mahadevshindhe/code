# Singleton

> **Category:** Creational · **Reference:** [refactoring.guru/design-patterns/singleton](https://refactoring.guru/design-patterns/singleton)

## Intent
Ensure a class has only one instance, and provide a global access point to it.

## Problem (before)
`AppConfig` has a public constructor.

```java
AppConfig a = new AppConfig();   // loads config
AppConfig b = new AppConfig();   // loads it again
a.set("env", "prod");
b.get("env");                    // still "dev": the instances disagree
```

- The expensive load runs once per instance.
- State is split across instances.

## Solution (after)
A private constructor plus the **initialization-on-demand holder** idiom.

```java
private AppConfig() { ... }
private static final class Holder { static final AppConfig INSTANCE = new AppConfig(); }
public static AppConfig getInstance() { return Holder.INSTANCE; }
```

The JVM loads `Holder` only on the first call and guarantees that class initialisation runs once. The result is **lazy and thread-safe, with no locks**. The settings map is a `ConcurrentHashMap` because the shared instance is used from many threads.

## Structure
```mermaid
classDiagram
    class AppConfig {
        -AppConfig()
        +getInstance() AppConfig$
        +get(key)
        +set(key, value)
    }
    class Holder {
        +AppConfig INSTANCE$
    }
    AppConfig +-- Holder
```

### Variants
| Variant | Lazy | Thread-safe | Notes |
|---|---|---|---|
| `static final` field | ✗ | ✓ | Simplest; created at class load |
| Holder idiom (used here) | ✓ | ✓ | No locking cost |
| `enum AppConfig { INSTANCE }` | ✗ | ✓ | Also safe against serialization and reflection |
| Double-checked locking | ✓ | ✓ (needs `volatile`) | Verbose; easy to get wrong |

## When to use
- Exactly one instance of a shared resource must exist (configuration, registry, connection pool).
- You need stricter control than a global variable.

## Pros and cons
| Pros | Cons |
|---|---|
| Single instance guaranteed | Hidden global state; harder to unit test and mock |
| Lazy initialisation | Violates Single Responsibility (manages its own lifecycle) |
| Global access point | Needs care with concurrency |

> In applications with a DI container (Spring and others), prefer a singleton-*scoped* bean injected where needed. It keeps the single instance and is easy to test.

**Related:** [Facade](../structural/facade.md) and [Abstract Factory](abstract-factory.md) objects are often singletons.

## Code
- Before: [`AppConfig.java`](../../src/main/java/com/designpatterns/creational/singleton/before/AppConfig.java)
- After: [`AppConfig.java`](../../src/main/java/com/designpatterns/creational/singleton/after/AppConfig.java)
- Tests: [before](../../src/test/java/com/designpatterns/creational/singleton/before/AppConfigTest.java) · [after](../../src/test/java/com/designpatterns/creational/singleton/after/AppConfigTest.java)
