# Command

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/command](https://refactoring.guru/design-patterns/command)

## Intent
Turn a request into a stand-alone object that contains all information about the request. This lets you pass requests as arguments, queue or log them, and support undo.

## Problem (before)
UI handlers modify the text buffer directly.

```java
public void onTypeClicked(String s)  { text.append(s); }
public void onDeleteClicked(int n)   { text.setLength(text.length() - n); }
public void onUndoClicked()          { throw new UnsupportedOperationException(); }
```

- Nothing records what happened, so **undo is impossible**.
- The same action triggered from a button, a shortcut and a menu is duplicated in each.

## Solution (after)
Each action is a `Command` with `execute()` and `undo()`. The invoker (`TextEditor`) runs commands and keeps them in a history stack. The receiver (`Editor`) does the real work.

```java
ui.run(new TypeCommand(editor, "Hello"));
ui.run(new DeleteCommand(editor, 3));
ui.undo();   // DeleteCommand restores exactly what it removed
```

## Structure
```mermaid
classDiagram
    class Command {
        <<interface>>
        +execute()
        +undo()
    }
    class TextEditor {
        -history: Deque~Command~
        +run(cmd)
        +undo()
    }
    class Editor {
        +insert(s)
        +deleteLast(n) String
        +text()
    }
    Command <|.. TypeCommand
    Command <|.. DeleteCommand
    TextEditor o--> Command : history
    TypeCommand --> Editor : receiver
    DeleteCommand --> Editor : receiver
```

## When to use
- You want undo/redo, or to queue, schedule, log or replay operations.
- You want to parametrise UI elements (buttons, menus) with actions.

## Pros and cons
| Pros | Cons |
|---|---|
| Undo/redo and deferred execution | A new layer between senders and receivers |
| Decouples invoker from receiver | Many small classes (lambdas help when undo isn't needed) |
| Commands can be composed into macros | |

**Related:** [Memento](memento.md) is an alternative way to implement undo, using snapshots instead of reverse operations. [Strategy](strategy.md) objects describe *how* to do something, while commands describe *what* to do. `Runnable` is Java's simplest command.

## Code
- Before: [`TextEditor.java`](../../src/main/java/com/designpatterns/behavioral/command/before/TextEditor.java)
- After: [`Command.java`](../../src/main/java/com/designpatterns/behavioral/command/after/Command.java), [`Editor.java`](../../src/main/java/com/designpatterns/behavioral/command/after/Editor.java), [`TextEditor.java`](../../src/main/java/com/designpatterns/behavioral/command/after/TextEditor.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/command/before/TextEditorTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/command/after/TextEditorTest.java)
