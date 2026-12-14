# TypeScript for Solution Architects — Coding Labs

Hands-on labs for the 50 topics in [`../docs`](../docs/README.md). Each lab maps exercises to topic numbers and comes with reference answers you can run. Every reference answer is a test, so "run the answers" and "check the answers" are the same command.

## Prerequisites

- Node.js 24+ (runs `.ts` files directly by stripping types)
- A bash shell for lab 04 (Git Bash, WSL, macOS or Linux)

```bash
cd labs
npm install              # TypeScript 7.0, @types/node, zod 4
npm run verify           # type check + all tests + lab 04 script
```

## How the labs run

- **Node runs, `tsc` checks.** Node strips types and runs the files; it never type-checks. `npm run typecheck` (`tsc -p .`) is the separate check, exactly the split from docs topics 1, 29 and 30.
- **Two kinds of assertions.** Runtime checks use `node:test` + `node:assert`. Type-level checks use `Expect<Equal<A, B>>` (from `shared/type-test.ts`) and `// @ts-expect-error`, which fail `tsc` when a type is wrong, or when an expected error disappears.
- **One strict config.** `tsconfig.json` is the baseline from topic 28: `strict`, `noUncheckedIndexedAccess`, `exactOptionalPropertyTypes`, `verbatimModuleSyntax`, `erasableSyntaxOnly`.

## Labs

| Lab | Topics | Format | Run the reference answers |
|---|---|---|---|
| [01 Language foundations](lab-01-foundations/) | 1–9 | tests + type tests | `node --test lab-01-foundations/solutions.test.ts` |
| [02 Type-level programming](lab-02-type-level/) | 10–18 | mostly type tests | `node --test lab-02-type-level/solutions.test.ts` + `npx tsc -p .` |
| [03 Domain modelling](lab-03-domain-modelling/) | 19–26 | domain model + tests | `node --test lab-03-domain-modelling/solutions.test.ts` |
| [04 Modules, compiler, tooling](lab-04-tooling/) | 27–35 | bash + a library package | `npm run lab04` |
| [05 Runtime and async](lab-05-async/) | 36–39, 42 | utilities + tests | `node --test lab-05-async/solutions.test.ts` |
| [06 A typed service](lab-06-service/) | 22, 25, 39–42, 44, 50 | runnable HTTP service + tests | `npm run start:lab06`, `node --test lab-06-service/service.test.ts` |

Suggested way to work: read the docs topic, do the exercise in the README yourself (put scratch files next to the lab, e.g. `my-answers.test.ts`), then run the reference answer and compare.

## Findings from building these labs

These came out of running the labs on TypeScript 7.0.2 and Node 24, and are worth remembering:
- **`tsc file.ts` inside a project fails** with TS5112 when a `tsconfig.json` is found: TypeScript 7 refuses to silently ignore it. Pass `--ignoreConfig` for one-off checks (lab 04, step 4.1).
- **Removed, not deprecated:** `baseUrl`, `target: es5`, `moduleResolution: node10` and `outFile` are hard errors (TS5102/TS5108) in 7.0 (lab 04, step 4.3).
- **The TS 7 npm package has no stable JavaScript compiler API**, only `typescript/unstable/*`. Tools built on the old API (linters, codegen) need their own TS 7 support (docs topic 33).
- **`process.nextTick` is not always first:** inside an async function or ESM module the promise microtask queue drains before the `nextTick` queue (lab 05, exercise 5.1).
- **`readonly` is compile-time only:** `@ts-expect-error` proves `push` is rejected, and the same call still mutates the array at runtime (lab 03, exercise 3.6).
- **Zod objects strip unknown keys by default**, including a `__proto__` key from `JSON.parse`, which helps against prototype pollution at the boundary (lab 03, exercise 3.5).
