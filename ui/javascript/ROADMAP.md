# Learning roadmap

## Stage 00 — Environment
- [ ] JavaScript language vs ECMAScript vs runtime
- [ ] Browser runtime vs Node.js vs V8
- [ ] Node/npm, package.json, scripts, semantic versioning
- [ ] ESM modules and developer tools

## Stage 01 — Language foundations
- [ ] Statements, expressions, comments, strict mode
- [ ] `let`, `const`, `var`, hoisting, temporal dead zone
- [ ] Primitive types and reference values
- [ ] `typeof`, `undefined`, `null`, `NaN`, `BigInt`, `Symbol`
- [ ] Type coercion, truthy/falsy, equality
- [ ] Strings, template literals, numbers, Math, Date, RegExp

## Stage 02 — Logic and errors
- [ ] Operators and precedence
- [ ] if/else, switch, loops
- [ ] break, continue, labels
- [ ] Error types, throw, try/catch/finally
- [ ] Custom errors and error boundaries

## Stage 03 — Functions
- [ ] Function declarations and expressions
- [ ] Arrow functions and lexical `this`
- [ ] Parameters, defaults, rest, arguments
- [ ] Scope, lexical environment, closures
- [ ] Callbacks and higher-order functions
- [ ] `this`, call, apply, bind
- [ ] Pure functions, recursion, currying, composition

## Stage 04 — Data and object model
- [ ] Arrays and common methods
- [ ] Objects, property descriptors, getters/setters
- [ ] Destructuring and spread/rest
- [ ] Map, Set, WeakMap, WeakSet
- [ ] Prototypes and prototype chain
- [ ] Classes, inheritance, private fields, static members
- [ ] Iterables, iterators, generators

## Stage 05 — Modern JavaScript
- [ ] Optional chaining and nullish coalescing
- [ ] Enhanced object literals
- [ ] Modules and top-level await
- [ ] Internationalization and structuredClone
- [ ] Newer ECMAScript features: check runtime support

## Stage 06 — Modules and packages
- [ ] ESM vs CommonJS
- [ ] npm dependencies and lockfiles
- [ ] package exports and scripts
- [ ] Environment configuration
- [ ] Bundlers and build pipeline concepts

## Stage 07 — Asynchronous JavaScript
- [ ] Call stack, task queue, microtask queue
- [ ] Event loop and run-to-completion
- [ ] Promise states and chaining
- [ ] async/await and error propagation
- [ ] Promise.all, allSettled, race, any
- [ ] Timers, cancellation with AbortController
- [ ] Concurrency limits, retries, timeouts, backpressure

## Stage 08 — Browser platform
- [ ] DOM and rendering lifecycle
- [ ] Event propagation and delegation
- [ ] Forms and validation
- [ ] fetch, storage, cookies
- [ ] CORS, CSP, same-origin policy
- [ ] Web Workers, Service Workers, WebSockets

## Stage 09 — Node.js
- [ ] Node runtime and event loop
- [ ] Built-in modules and filesystem
- [ ] Streams and buffers
- [ ] HTTP server and routing
- [ ] Process, signals, child processes, worker threads
- [ ] Configuration and graceful shutdown

## Stage 10 — API and integration
- [ ] REST clients and servers
- [ ] Authentication and authorization
- [ ] JSON schema and input validation
- [ ] WebSockets and server-sent events
- [ ] Messaging and event-driven integration
- [ ] API versioning, idempotency, pagination

## Stage 11 — Engineering quality
- [ ] Node test runner / Jest / Vitest concepts
- [ ] Unit, integration, contract, end-to-end tests
- [ ] Mocks, stubs, test doubles
- [ ] ESLint, Prettier, debugging, source maps
- [ ] CI quality gates

## Stage 12 — Production concerns
- [ ] XSS, CSRF, injection, dependency risks
- [ ] Secrets, secure headers, TLS
- [ ] Memory, CPU, profiling, garbage collection
- [ ] Logging, metrics, tracing, correlation IDs
- [ ] Caching, rate limiting, resilience
- [ ] Deployment, containers, serverless

## Stage 13 — TypeScript
- [ ] Type system, inference, unions, narrowing
- [ ] Interfaces, type aliases, generics
- [ ] Utility types and mapped types
- [ ] Async types and API contracts
- [ ] Strict compiler settings and migration strategy

## Stage 14 — Architecture
- [ ] Layered architecture and modular monolith
- [ ] Hexagonal architecture and dependency inversion
- [ ] Clean boundaries and domain modeling
- [ ] Dependency injection approaches
- [ ] CQRS/event-driven integration trade-offs
- [ ] BFF, microfrontends, frontend state
- [ ] Node service scalability and deployment patterns

## Stage 15 — Projects
- [ ] CLI file processor
- [ ] REST API with persistence abstraction
- [ ] Browser dashboard consuming an API
- [ ] Async job processor with bounded concurrency
- [ ] Production-readiness architecture review
