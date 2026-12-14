# Lab 04 – Modules, compiler and tooling (topics 27–35)

Docs: [04-modules-compiler-tooling.md](../../docs/04-modules-compiler-tooling.md)

This lab is shell-driven. `money-lib/` is a tiny published-style library: ESM, `exports` map, declarations, `isolatedDeclarations`, `composite`. Run the reference answers from `labs/`:

```bash
bash lab-04-tooling/solutions.sh        # or: npm run lab04
```

## Exercises

**4.1 Strip vs check (topics 1, 29).** Write a `.ts` file with a type error and run it with `node`. Does it run? Now run `tsc --noEmit` on it. What does this mean for a CI pipeline that only runs a bundler (topic 30)?

**4.2 Erasable syntax (topic 29).** Run a file containing an `enum` with `node`. Then check it with `tsc --erasableSyntaxOnly`. Rewrite it with an `as const` object.

**4.3 TypeScript 7 removals (topic 28).** Try `--baseUrl`, `--target es5`, `--moduleResolution node10` and `--outFile`. Note each error code. What would you replace each one with?

**4.4 Build a library (topics 28, 31).** Read `money-lib/tsconfig.json`. Build it with `tsc --build money-lib`. Check that `dist/index.js` imports `./money.js` although the source imports `./money.ts` (`rewriteRelativeImportExtensions`). Read the generated `.d.ts`: is it the API you meant to publish?

**4.5 Package exports (topics 27, 31).** From `money-lib/`, run `examples/consumer.mjs` (ESM) and `examples/consumer.cjs` (CJS `require` of an ES module). Then try `examples/deep-import.mjs`. Why is blocking deep imports good for the library author?

**4.6 `isolatedDeclarations` (topic 31).** Remove the return type from `add` in `money-lib/src/money.ts` and rebuild. Read the error, then put it back. Why does this flag help build tools?

**4.7 Incremental builds (topics 32, 35).** Run `tsc --build --verbose money-lib` twice. What does the second run do, and what file makes that possible?

**4.8 Measure (topic 35).** Run `npx tsc -p . --extendedDiagnostics` on the whole labs folder and on `--generateTrace trace`. Which numbers would you track in CI for a large codebase?

## Check yourself
- Why do relative imports say `./money.js` (or `./money.ts` with rewriting), not `./money`? (topic 27)
- Why does Node ignore `paths` in `tsconfig.json`? What would you use instead? (topic 28)
- What breaks if `"types"` is missing from an `exports` entry? (topic 31)
