# 02 — Functions, scope, closures, and `this`

Functions are values: they can be assigned, passed, returned, and composed. This is foundational to callbacks, middleware, event handlers, and dependency injection by composition.

## Scope and closures

A closure is a function bundled with access to its lexical environment. It can retain state after the outer function returns.

```js
function createCounter() {
  let count = 0;
  return () => ++count;
}
const next = createCounter();
next(); // 1
next(); // 2
```

Java analogy: a lambda can capture effectively-final local variables; JavaScript closures can retain and mutate bindings from their lexical environment.

## `this`

- Regular function: determined by how it is called.
- Arrow function: captures `this` lexically from the surrounding scope.
- `call`, `apply`, and `bind` control `this` for regular functions.

Avoid assuming `this` behaves like Java's implicit instance receiver.

## Functional design

Prefer small pure functions for domain rules. Isolate side effects such as database access, HTTP calls, filesystem operations, and logging.
