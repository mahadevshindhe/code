# Level 1 – Language foundations

Topics 1–9. Goal: read and write everyday TypeScript fluently, and know where its type system differs from Java's.

---

## 1. What TypeScript is (and is not)

**Concept.** TypeScript is JavaScript plus a static type system. The compiler (`tsc`) does two independent jobs:

```
 source.ts ──► type check ──► diagnostics (errors)        job 1: checking
           └─► erase types ──► source.js (+ .d.ts, .map)    job 2: emitting
```

- Types are **erased**: the emitted JavaScript has no trace of them. Errors do not block emit unless you set `noEmitOnError`.
- TypeScript does not add a runtime. A `.ts` file runs on Node, Deno, Bun or a browser as the JavaScript it erases to.
- **TypeScript 7** is a rewrite of the compiler in Go ("Project Corsa"). It checks the same language roughly 10× faster, with shared-memory parallelism. TypeScript 6.0 was the last JavaScript-based compiler and the bridge release that deprecated what 7.0 removed.

**Example.**
```ts
function total(prices: number[]): number {
  return prices.reduce((sum, p) => sum + p, 0);
}
// emitted JS: function total(prices) { return prices.reduce((sum, p) => sum + p, 0); }
```

**Architect's view.** TypeScript is a design-time tool for large JavaScript codebases. It catches whole classes of errors and makes refactoring safe, but it gives **no runtime guarantees**. Plan runtime validation at every trust boundary (topic 22).

**Pitfalls.** Assuming a typed function cannot receive wrong data. A `JSON.parse` result cast to `Order` is a promise you made, not a check the compiler did.

**Java comparison.** Java's generics are erased too, but classes, fields and methods are all reflectable at runtime. In TypeScript, *everything* about types is erased.

---

## 2. Structural typing

**Concept.** TypeScript compares types by **shape**, not by name. A value is assignable to a type if it has at least the required members with compatible types.

**Example.**
```ts
interface Point { x: number; y: number }
class Pixel { x = 0; y = 0; color = "red" }

const p: Point = new Pixel();                // OK: Pixel has x and y, no 'implements' needed
const q: Point = { x: 1, y: 2, z: 3 };       // error: excess property check on a fresh object literal
const tmp = { x: 1, y: 2, z: 3 };
const r: Point = tmp;                        // OK: excess checks apply only to fresh literals
```

**Architect's view.** Structural typing makes adapters and test doubles cheap: any object with the right shape fits, with no `implements` needed. The cost is that two concepts with the same shape (`CustomerId` and `OrderId`, both `string`) are interchangeable. Use **branded types** (topic 20) where mixing them is a bug.

**Pitfalls.** Relying on excess property checks for safety. They only fire on fresh object literals.

**Java comparison.** Java is nominal: `class A` and `class B` with the same fields are unrelated. TypeScript's `class` declarations are still structural (except for `private`/`#private` members, which make classes behave nominally).

---

## 3. Primitives, literal types and widening

**Concept.** The primitives are `string`, `number` (IEEE-754 double), `bigint`, `boolean`, `symbol`, `null` and `undefined`. Every value of a primitive also has a **literal type**: `"EUR"`, `42`, `true`.

- `const` declarations keep the literal type; `let` **widens** to the primitive.
- `as const` freezes a whole expression to its narrowest readonly literal type.

**Example.**
```ts
const a = "EUR";              // type "EUR"
let b = "EUR";                // type string
const currencies = ["EUR", "USD", "INR"] as const;   // readonly ["EUR", "USD", "INR"]
type Currency = (typeof currencies)[number];         // "EUR" | "USD" | "INR"
```

**Architect's view.** Deriving types from one `as const` value keeps the runtime list and the compile-time union in sync. That is the TypeScript replacement for many uses of Java enums.

**Pitfalls.** Money as `number`: `0.1 + 0.2 !== 0.3`. Use integer minor units (`bigint` or a safe integer of cents) or a decimal library. `number` is exact only up to `Number.MAX_SAFE_INTEGER` (2^53 − 1), so 64-bit IDs from a database must travel as `string` or `bigint`.

---

## 4. `any`, `unknown`, `never`

**Concept.**

| Type | Meaning | Assign *to* it | Use *it* |
|---|---|---|---|
| `any` | Opt out of checking | anything | anything, unchecked |
| `unknown` | "Some value, not yet checked" | anything | only after narrowing |
| `never` | No value can exist | nothing (except `never`) | anywhere (it never happens) |

**Example.**
```ts
function parse(json: string): unknown { return JSON.parse(json); }

const data = parse('{"id":1}');
// data.id;                                     // error: 'data' is of type 'unknown'
if (typeof data === "object" && data !== null && "id" in data) {
  console.log(data.id);                         // OK after narrowing
}

function fail(message: string): never { throw new Error(message); }
```

**Architect's view.** Set a rule: `unknown` at boundaries, `any` banned by lint (`@typescript-eslint/no-explicit-any`, `no-unsafe-*`). One `any` spreads silently: every value derived from it is `any` too.

**Pitfalls.** `catch (e)` gives `unknown` under `strict` (`useUnknownInCatchVariables`). Something other than an `Error` can be thrown, so check before reading `e.message`.

---

## 5. Union types and narrowing

**Concept.** `A | B` means "one of these". The compiler **narrows** a union inside a branch based on control flow: `typeof`, `instanceof`, `in`, equality, truthiness, and user-defined type guards (topic 17).

**Example.**
```ts
function format(id: string | number | null): string {
  if (id === null) return "n/a";               // id: null
  if (typeof id === "number") return id.toFixed(0);  // id: number
  return id.toUpperCase();                     // id: string
}
```

**Architect's view.** Unions plus narrowing replace most class hierarchies in TypeScript code. The **discriminated union** (topic 16) is the workhorse for modelling domain states, events and API responses.

**Pitfalls.** Truthiness narrowing drops valid values: `if (count)` treats `0` as missing, and `if (name)` treats `""` the same. Compare with `!== undefined` when zero or empty is valid.

---

## 6. Interfaces vs type aliases

**Concept.** Both name an object shape. The differences:

| | `interface` | `type` |
|---|---|---|
| Object shapes | yes | yes |
| Unions, tuples, mapped/conditional types | no | yes |
| Declaration merging (re-opening) | yes | no |
| `extends` | yes, with clear errors | via `&` intersection |
| Compiler performance | interfaces are cached by name | large intersections are re-computed |

**Example.**
```ts
interface Entity { readonly id: string }
interface Customer extends Entity { name: string; email: string }

type Result<T> = { ok: true; value: T } | { ok: false; error: string };
```

**Architect's view.** A simple house rule works: `interface` for object contracts that others implement or extend, `type` for everything else. Declaration merging is how libraries let you extend their types (for example, adding fields to Express's `Request`); avoid it in application code.

**Pitfalls.** Deep `A & B & C` intersections of large types slow the checker and give unreadable errors. Prefer `interface X extends A, B`.

---

## 7. Functions

**Concept.** Function types describe parameters and return. TypeScript also supports optional and default parameters, rest parameters, overloads, and an explicit `this` parameter.

**Example.**
```ts
type Comparator<T> = (a: T, b: T) => number;

function greet(name: string, greeting = "Hello"): string { return `${greeting}, ${name}`; }

// Overloads: several call signatures, one implementation
function parseAmount(v: string): number;
function parseAmount(v: number): number;
function parseAmount(v: string | number): number { return typeof v === "string" ? Number(v) : v; }

// A return type annotation on exported functions is a contract, not noise
export function lineTotal(qty: number, unitMinor: number): number { return qty * unitMinor; }
```

**Architect's view.** Annotate return types on **exported** functions. It pins the public contract, gives better errors, and speeds up declaration emit (`isolatedDeclarations` requires it, topic 31). Let inference handle locals.

**Pitfalls.** Overloads are often a smell; a union parameter or a generic is usually simpler. Methods declared with method syntax (`m(x: T): void`) are checked bivariantly, which is unsound (topic 18); property syntax (`m: (x: T) => void`) is checked strictly.

---

## 8. Objects: optional, readonly, index signatures

**Concept.**
- `prop?: T`: the property may be missing. With `exactOptionalPropertyTypes`, "missing" and "present with `undefined`" are different.
- `readonly prop`: cannot be reassigned through this type. It is shallow and compile-time only.
- `Record<K, V>` / `{ [key: string]: V }`: dictionaries. With `noUncheckedIndexedAccess`, reading `dict[k]` gives `V | undefined`.

**Example.**
```ts
interface Settings { readonly region: string; retries?: number }
const prices: Record<string, number> = { A1: 100 };
const p = prices["B2"];        // number | undefined (with noUncheckedIndexedAccess)
const s: Settings = { region: "eu" };
// s.region = "us";            // error: read-only
```

**Architect's view.** `tsc --init` in TypeScript 7 turns on `noUncheckedIndexedAccess` and `exactOptionalPropertyTypes`. Keep them on: they catch the "key not found" and "undefined vs missing" bugs that are frequent in JSON-heavy code.

**Pitfalls.** `readonly` does not freeze anything at runtime; a cast removes it. Use `Object.freeze` or immutable data structures if you need runtime guarantees (topic 23).

---

## 9. Classes in TypeScript

**Concept.** JavaScript classes plus type annotations: fields, `implements`, `abstract`, access modifiers (`private`/`protected`/`public`, compile-time only), and ECMAScript private fields (`#field`, enforced at runtime).

**Example.**
```ts
interface Clock { now(): Date }

class SystemClock implements Clock {
  now(): Date { return new Date(); }
}

class Account {
  #balanceMinor = 0n;                         // truly private at runtime
  readonly id: string;
  constructor(id: string) { this.id = id; }   // no parameter properties: see below
  deposit(amountMinor: bigint): void {
    if (amountMinor <= 0n) throw new RangeError("amount must be positive");
    this.#balanceMinor += amountMinor;
  }
  get balance(): bigint { return this.#balanceMinor; }
}
```

**Architect's view.** Classes are fine for stateful objects with invariants (aggregates, connection pools). For stateless logic, plain functions and modules are simpler and tree-shake better. Prefer `#private` over `private` when the guarantee matters.

**Pitfalls.** `enum`, `namespace` and constructor **parameter properties** (`constructor(private x: number)`) are not "erasable": they generate JavaScript. They fail under `erasableSyntaxOnly` and when Node runs `.ts` directly (topic 29). New code can avoid all three: use `as const` objects instead of enums, ES modules instead of namespaces, and explicit fields.
