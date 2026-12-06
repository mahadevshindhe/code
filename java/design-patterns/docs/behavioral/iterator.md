# Iterator

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/iterator](https://refactoring.guru/design-patterns/iterator)

## Intent
Traverse the elements of a collection without exposing its underlying representation (list, array, tree, ...).

## Problem (before)
`BookShelf` hands out its internal array.

```java
String[] books = shelf.getBooks();
books.length;        // 10, not 2: empty slots leak out
books[0] = "Hacked"; // and the shelf is modified behind its back
```

- Clients write index loops tied to the storage, so switching to a list or a database breaks every one of them.
- Encapsulation is gone.

## Solution (after)
`BookShelf implements Iterable<String>`. Iterators keep the traversal state, while the storage stays private and can grow. Several traversals are offered side by side.

```java
for (String book : shelf) { ... }            // forward
shelf.reverseIterator().forEachRemaining(...);  // reverse
```

## Structure
```mermaid
classDiagram
    class Iterable~T~ {
        <<interface>>
        +iterator() Iterator~T~
    }
    class Iterator~T~ {
        <<interface>>
        +hasNext()
        +next() T
    }
    class BookShelf {
        -books: String[]
        +add(book)
        +iterator()
        +reverseIterator()
    }
    Iterable <|.. BookShelf
    BookShelf ..> Iterator : creates
```

> Java has the pattern built in (`Iterable` / `Iterator`), and it powers the enhanced `for` loop and `Spliterator` for streams.

## When to use
- A collection has a complex structure that you want to hide from clients.
- You need several traversal orders (depth-first, breadth-first, reverse, filtered).
- You want uniform traversal code over different collections.

## Pros and cons
| Pros | Cons |
|---|---|
| Storage and traversal are separated | Overkill for simple collections |
| Several independent iterations in parallel | Can be slower than direct access for some collections |
| Open/Closed: new iterators without changing the collection | |

**Related:** used to traverse [Composite](../structural/composite.md) trees. [Visitor](visitor.md) can run an operation on each element an iterator yields. [Memento](memento.md) can capture iteration state.

## Code
- Before: [`BookShelf.java`](../../src/main/java/com/designpatterns/behavioral/iterator/before/BookShelf.java)
- After: [`BookShelf.java`](../../src/main/java/com/designpatterns/behavioral/iterator/after/BookShelf.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/iterator/before/BookShelfTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/iterator/after/BookShelfTest.java)
