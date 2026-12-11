# Code Smells

A code smell is a surface symptom that usually points to a deeper design problem.
Smells are *hints*, not bugs — use judgment.

## 1. Bloaters — code that grew too big

| Smell | Signs in Java | Fix with |
|-------|---------------|----------|
| **Long Method** | Method > ~10–20 lines, needs comments to explain sections | Extract Method, Replace Temp with Query, Replace Method with Method Object, Decompose Conditional |
| **Large Class** | God class / `*Manager` / `*Util` with dozens of fields and methods | Extract Class, Extract Subclass, Extract Interface |
| **Primitive Obsession** | `String email`, `int status`, `double[] range`, constants like `ROLE_ADMIN = 1` | Replace Data Value with Object, Replace Type Code with Class/Subclasses/State, Introduce Parameter Object |
| **Long Parameter List** | More than 3–4 parameters | Replace Parameter with Method Call, Preserve Whole Object, Introduce Parameter Object |
| **Data Clumps** | Same group of fields/params everywhere (`street, city, zip`) | Extract Class, Introduce Parameter Object |

## 2. Object-Orientation Abusers — OO used incorrectly

| Smell | Signs in Java | Fix with |
|-------|---------------|----------|
| **Switch Statements** | Same `switch`/`if-else instanceof` repeated in several places | Replace Conditional with Polymorphism, Replace Type Code with Subclasses / State/Strategy |
| **Temporary Field** | Field only set/used in some situations, `null` otherwise | Extract Class, Introduce Null Object |
| **Refused Bequest** | Subclass overrides parent methods to throw `UnsupportedOperationException` | Replace Inheritance with Delegation, Extract Superclass |
| **Alternative Classes with Different Interfaces** | Two classes do the same job with different method names | Rename Method, Move Method, Extract Superclass |

## 3. Change Preventers — one change forces many edits

| Smell | Signs | Fix with |
|-------|-------|----------|
| **Divergent Change** | One class changes for many unrelated reasons (violates SRP) | Extract Class |
| **Shotgun Surgery** | One change forces small edits across many classes | Move Method, Move Field, Inline Class |
| **Parallel Inheritance Hierarchies** | Adding a subclass to one hierarchy forces a subclass in another | Move Method, Move Field (make one hierarchy refer to the other) |

## 4. Dispensables — things you can remove

| Smell | Signs | Fix with |
|-------|-------|----------|
| **Comments** | Comments explaining *what* code does | Extract Variable, Extract Method, Rename Method, Introduce Assertion |
| **Duplicate Code** | Copy-pasted blocks | Extract Method, Pull Up Method, Form Template Method, Substitute Algorithm |
| **Lazy Class** | Class that does almost nothing | Inline Class, Collapse Hierarchy |
| **Data Class** | Only fields + getters/setters, logic lives elsewhere | Encapsulate Field/Collection, Move Method, Remove Setting Method |
| **Dead Code** | Unused variables, methods, params, unreachable branches | Delete it (IDE "unused" inspection), Remove Parameter |
| **Speculative Generality** | Abstract classes / hooks "for the future" nobody uses | Collapse Hierarchy, Inline Class, Remove Parameter |

## 5. Couplers — excessive coupling between classes

| Smell | Signs | Fix with |
|-------|-------|----------|
| **Feature Envy** | Method uses another object's data more than its own | Move Method, Extract Method |
| **Inappropriate Intimacy** | Classes poke into each other's private details | Move Method/Field, Change Bidirectional Association to Unidirectional, Hide Delegate |
| **Message Chains** | `a.getB().getC().getD().doIt()` | Hide Delegate, Extract Method + Move Method |
| **Middle Man** | Class that only delegates to another | Remove Middle Man |
| **Incomplete Library Class** | Library lacks a method you need and you can't edit it | Introduce Foreign Method, Introduce Local Extension |
