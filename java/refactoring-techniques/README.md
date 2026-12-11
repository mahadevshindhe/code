# Refactoring Techniques — Notes for Java Developers

Reference: [refactoring.guru — Refactoring Catalog](https://refactoring.guru/refactoring/catalog)

**Refactoring** = changing the internal structure of code without changing its observable behavior.
Do it in small steps, keep tests green after every step, and commit often.

## Contents

| # | File | What it covers |
|---|------|----------------|
| 0 | [00-code-smells.md](00-code-smells.md) | The symptoms that tell you *what* to refactor |
| 1 | [01-composing-methods.md](01-composing-methods.md) | Untangling long methods |
| 2 | [02-moving-features-between-objects.md](02-moving-features-between-objects.md) | Putting behavior in the right class |
| 3 | [03-organizing-data.md](03-organizing-data.md) | Better data handling and encapsulation |
| 4 | [04-simplifying-conditional-expressions.md](04-simplifying-conditional-expressions.md) | Taming `if`/`switch` logic |
| 5 | [05-simplifying-method-calls.md](05-simplifying-method-calls.md) | Cleaner method signatures and APIs |
| 6 | [06-dealing-with-generalization.md](06-dealing-with-generalization.md) | Inheritance, interfaces, delegation |

## Golden rules

1. **Have tests first.** No tests → write characterization tests before touching the code.
2. **Small steps.** One refactoring at a time; compile + run tests after each.
3. **Don't mix refactoring with feature work** in the same commit.
4. **Let the IDE do it.** IntelliJ / Eclipse automate most of these safely
   (`Ctrl+Alt+M` Extract Method, `Ctrl+Alt+V` Extract Variable, `Ctrl+Alt+N` Inline, `F6` Move, `Shift+F6` Rename — IntelliJ on Windows).
5. **Clean code is the goal**, not the refactoring itself. Stop when the code is clear.

## When to refactor

- **Rule of three:** the third time you duplicate something, refactor.
- **Before adding a feature:** make the change easy, then make the easy change.
- **While fixing a bug:** bugs hide in messy code.
- **During code review.**

## Smell → technique quick map

| Smell | Typical fixes |
|-------|---------------|
| Long Method | Extract Method, Replace Temp with Query, Decompose Conditional |
| Large Class | Extract Class, Extract Subclass, Extract Interface |
| Primitive Obsession | Replace Data Value with Object, Replace Type Code with Class, Introduce Parameter Object |
| Long Parameter List | Introduce Parameter Object, Preserve Whole Object |
| Switch Statements | Replace Conditional with Polymorphism, Replace Type Code with State/Strategy |
| Duplicate Code | Extract Method, Pull Up Method, Form Template Method |
| Feature Envy | Move Method, Extract Method |
| Message Chains | Hide Delegate |
| Middle Man | Remove Middle Man, Inline Method |
| Data Class | Encapsulate Field, Encapsulate Collection, Move Method |
