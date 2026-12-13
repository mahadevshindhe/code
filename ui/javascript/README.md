# JavaScript for Java Solution Architects

A practical, architecture-oriented JavaScript learning repository. It teaches modern JavaScript (ES2024+ where supported) from language fundamentals through browser, Node.js, asynchronous systems, testing, security, performance, and production architecture.

## Learning philosophy

You already understand Java, OO design, APIs, concurrency, distributed systems, and enterprise architecture. This repository uses those concepts as bridges—but calls out where JavaScript behaves differently:

- JavaScript is dynamically typed; TypeScript adds a static type-checking layer.
- Objects are prototype-based, even when using `class` syntax.
- Functions are first-class values and closures are central to the language.
- The event loop, promises, and async/await are not Java threads.
- The browser and Node.js are different runtimes with different APIs.
- The module system, package ecosystem, and deployment model differ from the JVM.

## Prerequisites

- Node.js 22 LTS or newer
- npm
- VS Code or another editor
- Basic command-line and Git knowledge

## Quick start

```bash
npm install
npm test
npm run examples
```

Run an individual example:

```bash
node src/01-language-basics/variables-types.js
```

Browser examples are under `browser/`; open the HTML file in a browser or serve the repository with a local static server.

## Curriculum

| Stage | Topics | Java architect outcome |
|---|---|---|
| 00 | Setup, runtime, tooling | Understand V8, Node.js, browser runtime |
| 01 | Syntax, variables, types, coercion | Read and reason about JS values |
| 02 | Operators, control flow, errors | Write predictable logic |
| 03 | Functions, scope, closures, `this` | Understand callbacks and functional composition |
| 04 | Arrays, objects, prototypes, classes | Model domain behavior and object reuse |
| 05 | Modern syntax, destructuring, spread, optional chaining | Read idiomatic modern JS |
| 06 | Modules, npm, package management | Structure maintainable applications |
| 07 | Promises, async/await, event loop | Design non-blocking I/O workflows |
| 08 | Browser APIs, DOM, events, fetch | Understand frontend execution |
| 09 | Node.js, filesystem, streams, HTTP | Build backend services |
| 10 | HTTP, REST, WebSocket, GraphQL concepts | Integrate with enterprise systems |
| 11 | Testing, debugging, linting | Establish engineering quality |
| 12 | Security, performance, observability | Operate production-grade systems |
| 13 | TypeScript | Add compile-time safety to JS systems |
| 14 | Design patterns and architecture | Design scalable JS applications |
| 15 | Projects and interview practice | Demonstrate end-to-end capability |

## Recommended study plan

- **Week 1:** Stages 00–05. Focus on language semantics and Java comparisons.
- **Week 2:** Stages 06–09. Build a small Node.js service and browser client.
- **Week 3:** Stages 10–13. Add tests, security, observability, and TypeScript.
- **Week 4:** Stages 14–15. Complete the capstone and architecture review.

For each topic: read the guide, run every example, change the code, complete the exercises, and explain the Java-vs-JavaScript differences in your own words.

## Repository structure

```text
docs/                 Concept guides and architecture notes
src/                  Runnable JavaScript examples by topic
browser/              HTML/CSS/JS browser labs
exercises/            Practice tasks and solutions
projects/             End-to-end learning projects
tests/                Automated tests
```

## Standards

- Prefer `const`; use `let` when reassignment is required; avoid `var` in new code.
- Use ES modules (`import`/`export`).
- Prefer `===` and `!==` over coercive equality.
- Handle rejected promises and expected errors.
- Validate untrusted input at system boundaries.
- Keep I/O at the edges and business logic testable.
- Never commit secrets, tokens, or `.env` files.

## Official references

- MDN JavaScript Guide: https://developer.mozilla.org/en-US/docs/Web/JavaScript/Guide
- ECMAScript specification: https://tc39.es/ecma262/
- Node.js documentation: https://nodejs.org/docs/latest/api/
- TypeScript handbook: https://www.typescriptlang.org/docs/
- web.dev: https://web.dev/learn/

## Progress tracking

Use [ROADMAP.md](ROADMAP.md) as the learning checklist. Each topic folder includes a guide, runnable example, and exercises or prompts. Expand the repository as you learn; treat it as a living engineering notebook.
