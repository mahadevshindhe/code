# 00 — JavaScript runtime and mental model

## JavaScript, ECMAScript, engines, and hosts

- **JavaScript** is the language developers write.
- **ECMAScript** is the language specification standardized by ECMA-262.
- **Engine** executes JavaScript (V8, SpiderMonkey, JavaScriptCore).
- **Host runtime** supplies capabilities: browsers provide DOM, fetch, storage; Node.js provides filesystem, networking, processes.

Java analogy: ECMAScript is the language specification; V8 is an implementation/runtime component. Node.js is not just V8—it adds host APIs and a runtime environment.

## Dynamic typing

A variable does not have a fixed declared type. A value has a type.

```js
let value = 42;
value = "now a string"; // legal JavaScript
```

TypeScript can detect many such mistakes before runtime, but JavaScript itself remains dynamically typed.

## Execution model

JavaScript execution is commonly single-threaded per agent/event loop, but runtimes can perform I/O asynchronously and expose workers for parallel execution. Do not equate `async` with a new thread.

## Strict mode and modules

ES modules run in strict mode automatically. Prefer ESM for modern Node.js and browser code.

## Runtime inspection

```js
console.log(process.version);       // Node.js only
console.log(globalThis);             // global object in current realm
console.log(import.meta.url);        // current ESM module URL
```

## Architect's checklist

- Identify the runtime before assuming APIs exist.
- Check Node/browser version compatibility.
- Keep business logic independent from runtime-specific I/O.
- Treat external input as untrusted.
