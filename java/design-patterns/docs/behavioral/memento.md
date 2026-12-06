# Memento

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/memento](https://refactoring.guru/design-patterns/memento)

## Intent
Save and restore the previous state of an object without revealing the details of its implementation.

## Problem (before)
To support undo from outside, `History` reads and writes the editor's fields through public getters and setters.

```java
states.push(new State(editor.getText(), editor.getCursor()));
...
editor.setText(s.text()); editor.setCursor(s.cursor());
```

- The editor's internals are public, so anyone can corrupt it (`setCursor(999)`).
- `History` must change every time the editor gains a field.

## Solution (after)
The **originator** (`Editor`) creates and restores its own `Snapshot`. The snapshot's fields are private and only `Editor` can read them. The **caretaker** (`History`) stores snapshots without looking inside.

```java
history.backup(editor);   // editor.save()
history.undo(editor);     // editor.restore(snapshot)
```

## Structure
```mermaid
classDiagram
    class Editor {
        -text
        -cursor
        +type(s)
        +save() Snapshot
        +restore(s)
    }
    class Snapshot {
        -text
        -cursor
    }
    class History {
        -snapshots: Deque~Snapshot~
        +backup(editor)
        +undo(editor)
    }
    Editor +-- Snapshot
    Editor ..> Snapshot : creates
    History o--> Snapshot : stores (opaque)
```

## When to use
- You need snapshots for undo/redo, transactions or rollbacks.
- Direct access to an object's fields would break its encapsulation.

## Pros and cons
| Pros | Cons |
|---|---|
| Encapsulation is preserved | Many snapshots use a lot of RAM |
| Originator stays simple; caretaker handles history | Caretakers must track the originator's lifecycle to drop old snapshots |

**Related:** [Command](command.md) offers undo through reverse operations. Combining both (a command stores a memento before it executes) is common. [Prototype](../creational/prototype.md) can be a simpler alternative when the object's state is easy to copy.

## Code
- Before: [`Editor.java`](../../src/main/java/com/designpatterns/behavioral/memento/before/Editor.java), [`History.java`](../../src/main/java/com/designpatterns/behavioral/memento/before/History.java)
- After: [`Editor.java`](../../src/main/java/com/designpatterns/behavioral/memento/after/Editor.java), [`History.java`](../../src/main/java/com/designpatterns/behavioral/memento/after/History.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/memento/before/EditorTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/memento/after/EditorTest.java)
