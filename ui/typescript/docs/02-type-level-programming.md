# Level 2 – Type-level programming

Topics 10–18. Goal: build types from other types so that one source of truth drives the rest, and know where the type system is unsound.

---

## 10. Generics and constraints

**Concept.** Generics are type parameters. Constraints (`T extends X`) limit what can be passed, and `const` type parameters keep literal types.

**Example.**
```ts
function first<T>(items: readonly T[]): T | undefined { return items[0]; }

function byId<T extends { id: string }>(items: readonly T[]): Map<string, T> {
  return new Map(items.map(i => [i.id, i]));
}

function tuple<const T extends readonly unknown[]>(...xs: T): T { return xs; }
const t = tuple("a", 1);            // readonly ["a", 1], not (string | number)[]
```

**Architect's view.** A generic earns its place when it links two positions: input to output, or one parameter to another. `function log<T>(x: T): void` gains nothing over `(x: unknown)`. Keep public generic signatures small; they are the hardest part of an API to change.

**Pitfalls.** No runtime type information: you cannot write `new T()` or `x instanceof T`. Pass a constructor or a schema value instead (the same trick as Java's `Class<T>` token).

---

## 11. `keyof`, `typeof` and indexed access

**Concept.** Three operators that read types from other types and values:
- `keyof T`: union of T's keys.
- `typeof value`: the type of a value (in a type position).
- `T[K]`: the type of property K in T.

**Example.**
```ts
const defaults = { region: "eu-west-1", retries: 3, debug: false };
type Config = typeof defaults;               // { region: string; retries: number; debug: boolean }
type ConfigKey = keyof Config;               // "region" | "retries" | "debug"

function get<T, K extends keyof T>(obj: T, key: K): T[K] { return obj[key]; }
const r = get(defaults, "retries");          // number
```

**Architect's view.** Derive, do not duplicate. Write the runtime value once (a defaults object, a route table, a schema) and read its type with `typeof`. Two hand-written copies drift apart.

**Pitfalls.** `keyof` of a type with a string index signature is `string | number`, since numeric keys are converted to strings in JavaScript.

---

## 12. Conditional types and `infer`

**Concept.** `T extends U ? X : Y` chooses a type. `infer` captures part of a matched type. A conditional on a naked type parameter **distributes** over a union.

**Example.**
```ts
type ElementOf<T> = T extends readonly (infer E)[] ? E : never;
type A = ElementOf<string[]>;                         // string

type AwaitedValue<T> = T extends Promise<infer V> ? AwaitedValue<V> : T;
type B = AwaitedValue<Promise<Promise<number>>>;       // number (the built-in is Awaited<T>)

type NonNull<T> = T extends null | undefined ? never : T;   // distributes
type C = NonNull<string | null>;                       // string

type IsString<T> = [T] extends [string] ? true : false;     // brackets stop distribution
type D = IsString<string | number>;                    // false
```

**Architect's view.** Conditional types power library APIs (ORMs, routers, validators) that infer result types from input. In application code, use them sparingly: each one makes errors harder to read and slows the checker.

**Pitfalls.** Unexpected distribution over unions, and `never` distributing to `never`. Wrap both sides in `[ ]` when you want to test the union as a whole.

---

## 13. Mapped types and key remapping

**Concept.** `{ [K in Keys]: ... }` builds an object type by iterating over keys. Modifiers `readonly`/`?` can be added or removed with `+`/`-`, and `as` remaps key names.

**Example.**
```ts
type Mutable<T> = { -readonly [K in keyof T]: T[K] };

type Getters<T> = { [K in keyof T as `get${Capitalize<string & K>}`]: () => T[K] };
type G = Getters<{ name: string; age: number }>;      // { getName: () => string; getAge: () => number }

type PickByValue<T, V> = { [K in keyof T as T[K] extends V ? K : never]: T[K] };
type Nums = PickByValue<{ a: number; b: string; c: number }, number>;   // { a: number; c: number }
```

**Architect's view.** Mapped types keep parallel structures in sync: a DTO and its validation errors, an entity and its patch type, an event map and its handler map.

**Pitfalls.** Mapped types over `keyof T` are homomorphic (they keep the `?` and `readonly` modifiers). Over an arbitrary union of keys they are not. That difference surprises people.

---

## 14. Template literal types

**Concept.** String types built with template syntax, plus intrinsic helpers `Uppercase`, `Lowercase`, `Capitalize`, `Uncapitalize`.

**Example.**
```ts
type Entity = "order" | "customer";
type Action = "created" | "updated";
type EventName = `${Entity}.${Action}`;   // "order.created" | "order.updated" | "customer.created" | ...

type RouteParams<P extends string> =
  P extends `${string}:${infer Param}/${infer Rest}` ? Param | RouteParams<Rest>
  : P extends `${string}:${infer Param}` ? Param : never;
type R = RouteParams<"/orders/:orderId/lines/:lineId">;   // "orderId" | "lineId"
```

**Architect's view.** Good for naming conventions that are otherwise only documented: event topics, metric names, feature-flag keys, route parameters.

**Pitfalls.** Cross products explode: 3 unions of 50 members is 125,000 strings and a slow build. The compiler caps union size at 100,000 members and reports an error.

---

## 15. Built-in utility types

**Concept.** The standard library ships many type helpers. The ones you will use weekly:

| Utility | Does |
|---|---|
| `Partial<T>` / `Required<T>` | all props optional / required |
| `Readonly<T>` | all props readonly (shallow) |
| `Pick<T, K>` / `Omit<T, K>` | keep / drop keys |
| `Record<K, V>` | object with keys K |
| `Exclude<U, X>` / `Extract<U, X>` | filter a union |
| `NonNullable<T>` | drop `null` and `undefined` |
| `ReturnType<F>` / `Parameters<F>` | read a function's types |
| `Awaited<T>` | unwrap promises |
| `NoInfer<T>` | stop a position from driving inference |

**Example.**
```ts
interface Customer { id: string; name: string; email: string; createdAt: Date }
type NewCustomer   = Omit<Customer, "id" | "createdAt">;
type CustomerPatch = Partial<Pick<Customer, "name" | "email">>;

function createFsm<S extends string>(initial: NoInfer<S>, states: readonly S[]) { return { initial, states }; }
createFsm("idle", ["idle", "running"]);     // OK
// createFsm("oops", ["idle", "running"]);  // error: "oops" is not "idle" | "running"
```

**Architect's view.** Derive request/response DTOs from the domain type with these utilities. Then a domain change shows up as compile errors in every DTO that depends on it.

**Pitfalls.** `Omit<T, K>` does not check that K exists in T, so a typo silently omits nothing. Some teams define a strict `OmitStrict<T, K extends keyof T>`.

---

## 16. Discriminated unions and exhaustiveness

**Concept.** A union of object types that share a literal **discriminant** property (`status`, `type`, `kind`). Checking the discriminant narrows to one member. Assigning the leftover to `never` proves every case is handled.

**Example.**
```ts
type PaymentEvent =
  | { type: "authorized"; amountMinor: bigint }
  | { type: "captured";   amountMinor: bigint; captureId: string }
  | { type: "failed";     reason: string };

function describe(e: PaymentEvent): string {
  switch (e.type) {
    case "authorized": return `authorized ${e.amountMinor}`;
    case "captured":   return `captured ${e.captureId}`;
    case "failed":     return `failed: ${e.reason}`;
    default: {
      const unhandled: never = e;                // compile error here when a new event is added
      throw new Error(`unhandled event ${JSON.stringify(unhandled)}`);
    }
  }
}
```

**Architect's view.** This is the TypeScript equivalent of Java's sealed interfaces with pattern matching. Use it for domain states, events, commands, and API result types. Adding a variant turns every unhandled `switch` in the codebase into a compile error: a refactoring tool for free.

**Pitfalls.** The check is compile-time only. Data from outside may carry a `type` your code has never seen; keep the runtime `throw` (or a log-and-ignore policy for events from newer producers).

---

## 17. Type guards, assertion functions and `satisfies`

**Concept.**
- **Type guard**: `function isX(v): v is X` narrows in the caller when it returns true. Since TypeScript 5.5, simple guards are inferred, so `arr.filter(x => x !== null)` narrows on its own.
- **Assertion function**: `function assertX(v): asserts v is X` narrows after the call, or throws.
- **`satisfies`**: checks a value against a type **without** widening the value's own inferred type.

**Example.**
```ts
interface Money { amountMinor: bigint; currency: string }
function isMoney(v: unknown): v is Money {
  return typeof v === "object" && v !== null
    && typeof (v as Record<string, unknown>).amountMinor === "bigint"
    && typeof (v as Record<string, unknown>).currency === "string";
}

function assertDefined<T>(v: T, msg: string): asserts v is NonNullable<T> {
  if (v == null) throw new Error(msg);
}

const routes = {
  home:  { path: "/",           auth: false },
  admin: { path: "/admin",      auth: true  },
} satisfies Record<string, { path: string; auth: boolean }>;
routes.admin.path;      // still known keys: 'home' | 'admin'. With ': Record<...>' you'd lose them
```

**Architect's view.** A hand-written guard is trusted, not verified: a wrong guard is worse than none. For anything beyond trivial shapes, generate guards from a schema (topic 22). Use `satisfies` for config tables.

**Pitfalls.** `as` (a type assertion) is not a check. `x as Order` tells the compiler to believe you. Lint for `as` outside tests and boundary code.

---

## 18. Soundness holes and variance

**Concept.** TypeScript is deliberately **unsound** in a few places, for convenience. Know them, because the compiler will not warn you:

| Hole | Example |
|---|---|
| Array covariance | `const dogs: Dog[] = []; const animals: Animal[] = dogs; animals.push(cat);` |
| Method parameter bivariance | methods declared with method syntax accept narrower parameter types |
| Index access without the flag | `arr[99]` is `T`, not `T \| undefined` unless `noUncheckedIndexedAccess` |
| `any` and `as` | opt out entirely |
| Non-null assertion `x!` | asserts without checking |
| Optional properties and spreads | `{...partial}` can overwrite with `undefined` unless `exactOptionalPropertyTypes` |

Variance annotations (`in`, `out`) on type parameters document and enforce how a generic type varies:

```ts
interface Producer<out T> { get(): T }
interface Consumer<in T>  { accept(value: T): void }
```

**Architect's view.** Set `strict`, `noUncheckedIndexedAccess` and `exactOptionalPropertyTypes` (TypeScript 7's `tsc --init` already does), ban `any`, and lint `as` and `!`. That closes most holes and leaves array covariance as the one to remember.

**Pitfalls.** Teams turning `strict` off "temporarily" during a migration and never turning it back on. In TypeScript 6+ `strict` is the default; turning it off is now an explicit, reviewable line.
