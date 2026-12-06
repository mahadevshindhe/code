# Flyweight

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/flyweight](https://refactoring.guru/design-patterns/flyweight)

## Intent
Fit more objects into the available RAM by sharing the common parts of state between many objects, instead of keeping all of the data in each one.

## Problem (before)
Each tree in a forest stores its own name, color and a heavy `Texture`.

```java
trees.add(new Tree(x, y, name, color, Texture.load(name)));   // 1000 trees → 1000 textures
```

The test plants 1,000 trees of 2 kinds and finds **1,000 texture objects** in memory.

## Solution (after)
Split the state:
- **Intrinsic** (shared, immutable): name, color, texture. Held in a `TreeType` flyweight.
- **Extrinsic** (unique per object): x, y. Kept in the small `Tree` context.

A `TreeFactory` caches and reuses flyweights.

```java
trees.add(new Tree(x, y, factory.get(name, color)));          // 1000 trees → 2 textures
```

## Structure
```mermaid
classDiagram
    class Forest {
        +plantTree(x, y, name, color)
    }
    class Tree {
        <<record>>
        +x
        +y
        +type
    }
    class TreeType {
        -name
        -color
        -texture
        +draw(x, y)
    }
    class TreeFactory {
        -cache: Map
        +get(name, color) TreeType
    }
    Forest --> TreeFactory
    Forest o--> "*" Tree
    Tree --> TreeType : shared
    TreeFactory o--> "*" TreeType
```

> JDK examples: `Integer.valueOf(int)` caches -128..127; string interning.

## When to use
- The program creates a huge number of similar objects and RAM is the bottleneck.
- Most object state can be made extrinsic.

## Pros and cons
| Pros | Cons |
|---|---|
| Large memory savings | Extrinsic state must be passed in or recomputed (CPU vs RAM trade-off) |
| | Code is more complex; flyweights must be immutable |

**Related:** leaf nodes of a [Composite](composite.md) can be flyweights. Unlike a [Singleton](../creational/singleton.md), there are many flyweight instances (one per intrinsic state), and they are immutable.

## Code
- Before: [`Forest.java`](../../src/main/java/com/designpatterns/structural/flyweight/before/Forest.java)
- After: [`TreeType.java`](../../src/main/java/com/designpatterns/structural/flyweight/after/TreeType.java), [`TreeFactory.java`](../../src/main/java/com/designpatterns/structural/flyweight/after/TreeFactory.java), [`Forest.java`](../../src/main/java/com/designpatterns/structural/flyweight/after/Forest.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/flyweight/before/ForestTest.java) · [after](../../src/test/java/com/designpatterns/structural/flyweight/after/ForestTest.java)
