# 11 — TypeScript for Java engineers

TypeScript adds static analysis and types that are erased during compilation. It does not change JavaScript runtime semantics.

Study:
- Type inference and annotations
- Interfaces vs type aliases
- Union/intersection types and narrowing
- Generics and constraints
- `unknown` vs `any`
- `strictNullChecks`
- Utility types (`Partial`, `Pick`, `Omit`, `Record`)
- Discriminated unions for state modeling
- Typed async functions and API DTOs

Recommended baseline: enable `"strict": true`; use `unknown` at untrusted boundaries and validate runtime data. A TypeScript type does not validate incoming JSON by itself.
