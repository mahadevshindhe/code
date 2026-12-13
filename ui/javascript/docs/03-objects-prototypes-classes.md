# 03 — Objects, prototypes, and classes

JavaScript objects are dynamic property collections. Property lookup follows the prototype chain.

`class` syntax is a cleaner abstraction over prototype-based inheritance; it does not turn JavaScript into a class-based runtime identical to Java.

```js
class Account {
  #balance = 0;
  deposit(amount) {
    if (!Number.isFinite(amount) || amount <= 0) throw new RangeError("amount must be positive");
    this.#balance += amount;
  }
  get balance() { return this.#balance; }
}
```

## Composition over inheritance

Use composition for assembling capabilities. Use inheritance when there is a stable substitutable relationship. Keep mutable state encapsulated.

## Object identity

Two separately-created objects are not equal by value:

```js
({ id: 1 }) === ({ id: 1 }); // false
```

Use explicit domain identifiers or deep comparison when required. `structuredClone` can clone supported data structures, but it is not a universal clone for every object type.
