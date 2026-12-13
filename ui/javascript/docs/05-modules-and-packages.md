# 05 — Modules and packages

## ESM

```js
// math.js
export const add = (a, b) => a + b;

// app.js
import { add } from "./math.js";
```

Use explicit file extensions in Node ESM relative imports. `package.json` with `"type": "module"` treats `.js` files as ESM.

## CommonJS

Legacy Node.js uses `require()` and `module.exports`. Know how to read it; prefer ESM for new code unless a dependency or environment requires otherwise.

## npm hygiene

- Commit `package-lock.json` for reproducible installs.
- Understand direct vs transitive dependencies.
- Pin or constrain versions deliberately.
- Review dependency provenance and vulnerabilities.
- Do not commit credentials or `.env` files.
