# Level 4 – Modules, compiler and tooling

Topics 27–35. Goal: choose module formats, compiler settings and a build pipeline on purpose, and know what changed in TypeScript 6 and 7.

---

## 27. ES modules vs CommonJS

**Concept.** Node runs two module systems:

| | ES modules (ESM) | CommonJS (CJS) |
|---|---|---|
| Syntax | `import` / `export` | `require` / `module.exports` |
| Chosen by | `.mjs`, `.mts`, or `"type": "module"` in package.json | `.cjs`, `.cts`, or no `"type"` |
| Loading | async, static graph, top-level `await` | sync |
| Relative imports | need the file extension: `./order.js` | extension optional |

Since Node 22.12 / 20.19, CJS code can `require()` an ES module (unless it uses top-level `await`), which removed the worst interop pain.

**Example.**
```jsonc
// package.json
{ "type": "module" }
// tsconfig.json
{ "compilerOptions": { "module": "nodenext" } }   // module resolution follows Node's rules exactly
```
```ts
import { placeOrder } from "./place-order.js";     // .js even though the file is .ts: you import what will run
import config from "./config.json" with { type: "json" };
```

**Architect's view.** New code: ESM only. Set `"type": "module"` and `module: nodenext` for Node services; use `module: preserve` with `moduleResolution: bundler` for code a bundler (Vite, esbuild, webpack) builds. Publish libraries as ESM; dual ESM+CJS packages are mostly unnecessary now that `require(esm)` works.

**Pitfalls.** The "dual package hazard": a dual package can load twice (once as ESM, once as CJS), giving two copies of module state and broken `instanceof`.

---

## 28. `tsconfig.json` as an architecture decision

**Concept.** `tsconfig.json` decides how strict the codebase is, what runtime it targets, and how modules resolve. TypeScript 6.0 changed defaults and deprecated old options; **TypeScript 7.0 removed them**.

| Option | TS 7 status |
|---|---|
| `strict` | **on by default** |
| `module` default | `esnext` (`tsc --init` writes `nodenext`) |
| `types` default | `[]`: list `@types` packages explicitly, e.g. `"types": ["node"]` |
| `target: es5`, `downlevelIteration` | removed |
| `moduleResolution: node10` / `classic` | removed: use `nodenext` or `bundler` |
| `baseUrl` | removed: use `paths` (relative to the tsconfig) or package.json `imports` (`#src/*`) |
| `outFile`, `module: amd/umd/system` | removed: use a bundler |

A sound baseline for a Node 24 service:

```jsonc
{
  "compilerOptions": {
    "target": "es2024",
    "module": "nodenext",
    "types": ["node"],
    "strict": true,
    "noUncheckedIndexedAccess": true,
    "exactOptionalPropertyTypes": true,
    "noImplicitOverride": true,
    "noFallthroughCasesInSwitch": true,
    "verbatimModuleSyntax": true,       // type-only imports must say 'import type'
    "isolatedModules": true,            // each file compilable alone (needed by esbuild/swc/Node)
    "erasableSyntaxOnly": true,         // no enums/namespaces/parameter properties (topic 29)
    "skipLibCheck": true,
    "outDir": "dist",
    "rootDir": "src"
  },
  "include": ["src"]
}
```

**Architect's view.** Keep one shared base config (for example a `@company/tsconfig` package) and let projects `extends` it. Turning off a strict flag should be a reviewed exception, never a project-local habit.

**Pitfalls.** `paths` only changes how the **compiler** resolves imports. Node does not read `tsconfig.json`, so aliases that work in the editor fail at runtime unless the bundler or package.json `imports` maps them too.

---

## 29. Erasable syntax and running TypeScript directly

**Concept.** Most TypeScript syntax is **erasable**: delete the annotations and valid JavaScript is left. A few features generate code: `enum`, `namespace` with values, constructor parameter properties, and legacy `experimentalDecorators` metadata. Node 22.18+/24 runs `.ts` files directly by **stripping types**, which works only for erasable syntax. The `erasableSyntaxOnly` flag makes the compiler enforce the same rule.

**Example.**
```bash
node src/main.ts                   # Node 24: strips types, runs. No type check!
npx tsc --noEmit                   # the type check, as a separate CI step
```
```ts
// Instead of enum:
export const OrderStatus = { Draft: "draft", Placed: "placed", Paid: "paid" } as const;
export type OrderStatus = (typeof OrderStatus)[keyof typeof OrderStatus];
```

**Architect's view.** "Erasable only + `verbatimModuleSyntax` + `isolatedModules`" is the modern baseline. Any tool can then transpile any file alone: Node, esbuild, swc, Bun, Deno. That keeps you portable across build tools.

**Pitfalls.** Node's type stripping does not read `tsconfig.json`: no `paths`, no JSX, no down-levelling. Relative imports must use the real `.ts` extension, or you set `rewriteRelativeImportExtensions` so `tsc` rewrites them to `.js` on emit.

---

## 30. Build pipelines

**Concept.** Split the two jobs from topic 1 across tools:

| Job | Tools |
|---|---|
| Type check | `tsc --noEmit` (TS 7: fast enough to run on every save) |
| Transpile / bundle apps | esbuild, swc, Vite (Rolldown), Bun, or just Node's type stripping for services |
| Emit `.d.ts` for libraries | `tsc --emitDeclarationOnly`, or a bundler using `isolatedDeclarations` |

**Example.**
```jsonc
// package.json
"scripts": {
  "typecheck": "tsc --noEmit",
  "build": "esbuild src/main.ts --bundle --platform=node --format=esm --outdir=dist --sourcemap",
  "start": "node --enable-source-maps dist/main.js",
  "dev": "node --watch src/main.ts"
}
```

**Architect's view.** A Node service does not need a bundler. Running `node src/main.ts` in a container is a legitimate production choice for erasable code, though bundling still helps cold starts on serverless platforms. Frontend apps always bundle.

**Pitfalls.** A CI pipeline that only runs the bundler ships type errors to production, because esbuild/swc never check types. Make `typecheck` a required CI step.

---

## 31. Declaration files and publishing libraries

**Concept.** A `.d.ts` file holds only types. Libraries ship JavaScript + `.d.ts`; the package.json `exports` map tells Node and TypeScript which file to load for each entry point.

**Example.**
```jsonc
{
  "name": "@acme/money",
  "type": "module",
  "exports": {
    ".": { "types": "./dist/index.d.ts", "default": "./dist/index.js" }
  },
  "files": ["dist"]
}
```
```jsonc
// tsconfig for a library
{ "compilerOptions": { "declaration": true, "declarationMap": true, "isolatedDeclarations": true } }
```

**Architect's view.** `isolatedDeclarations` requires explicit types on exports, so declarations can be emitted file by file, in parallel, by any tool. Check every published package with `@arethetypeswrong/cli` and `publint` in CI.

**Pitfalls.** Exporting internal types by accident makes them public API. A change to them becomes a semver major. Export the minimum.

---

## 32. Project references and monorepos

**Concept.** `references` split a codebase into projects (`composite: true`) that build incrementally in dependency order with `tsc --build`. Workspaces (npm, pnpm, Yarn) link the packages; Turborepo or Nx add caching and affected-only builds.

**Example.**
```
packages/
  domain/      tsconfig.json  { "compilerOptions": { "composite": true } }
  app-api/     tsconfig.json  { "references": [{ "path": "../domain" }] }
tsconfig.json  { "files": [], "references": [{ "path": "packages/domain" }, { "path": "packages/app-api" }] }
```
```bash
npx tsc --build            # builds domain first, then app-api; skips what has not changed
```

**Architect's view.** References enforce boundaries: `app-api` can only see what `domain` exports, and cyclic references are an error. That is the TypeScript equivalent of Maven modules. Use them when a single `tsc` run gets slow or when you need hard module boundaries.

**Pitfalls.** Too many tiny projects add config overhead. Start with packages per bounded context, not per folder.

---

## 33. Linting and formatting

**Concept.** `tsc` checks types; a linter checks patterns. `typescript-eslint` with type-aware rules catches what the compiler allows: floating promises, unsafe `any`, unnecessary conditions. Formatters (Prettier, Biome) end style debates.

**Example.**
```js
// eslint.config.js
import tseslint from "typescript-eslint";
export default tseslint.config(
  tseslint.configs.strictTypeChecked,
  { languageOptions: { parserOptions: { projectService: true } } },
  { rules: { "@typescript-eslint/no-floating-promises": "error" } },
);
```

**Architect's view.** The high-value rules for services: `no-floating-promises`, `no-misused-promises`, `no-explicit-any`, `no-unsafe-*`, `switch-exhaustiveness-check`, `consistent-type-imports`. Biome and Oxlint are much faster, with growing but partial support for type-aware rules.

**Pitfalls.** TypeScript 7 ships the compiler as a native binary; the JavaScript compiler API that tools like `typescript-eslint` and `ts-morph` use is still only "unstable" in the 7.0 package. Check each tool's TS 7 support before upgrading; some teams keep a TypeScript 6 install side by side for tooling during the transition.

---

## 34. Testing TypeScript

**Concept.** Test runtime behaviour with a test runner (`node:test`, Vitest, Jest). Test **types** with compile-time assertions that fail `tsc` when a type changes.

**Example.**
```ts
import { test } from "node:test";
import assert from "node:assert/strict";

test("lineTotal multiplies", () => { assert.equal(lineTotal(3, 250), 750); });

// Type tests: checked by tsc, free at runtime
type Equal<A, B> = (<T>() => T extends A ? 1 : 2) extends (<T>() => T extends B ? 1 : 2) ? true : false;
type Expect<T extends true> = T;
type _t1 = Expect<Equal<ReturnType<typeof lineTotal>, number>>;

// @ts-expect-error: a string is not a quantity
lineTotal("3", 250);
```
```bash
node --test "src/**/*.test.ts"      # Node 24 runs TS tests directly
```

**Architect's view.** For libraries, type tests are part of the public contract. For services, the useful layers are pure domain tests, contract tests at boundaries, and integration tests against real dependencies (Testcontainers exists for Node too).

**Pitfalls.** Heavy mocking of modules (`jest.mock`) couples tests to file layout. Injecting ports (topic 25) gives you simple in-memory fakes instead.

---

## 35. Type-check performance

**Concept.** Big codebases can spend minutes in `tsc`. TypeScript 7's native compiler removes most of the problem, but expensive types are still expensive.

**Example.**
```bash
npx tsc --extendedDiagnostics --noEmit     # time spent in check, memory, types created
npx tsc --generateTrace trace --noEmit     # open in a trace viewer to find the slow types
```

**Architect's view.** The usual culprits: huge unions, deep conditional/recursive types, large intersections, and inference through big generic chains (ORMs, router libraries). Mitigations: interfaces over intersections, explicit return types on exports, `skipLibCheck`, `isolatedDeclarations`, project references, and `incremental` builds.

**Pitfalls.** Editor slowness counts. If developers wait seconds for completions, they stop trusting the types. Measure editor latency, not just CI time.
