# Lab 02 – Type-level programming (topics 10–18)

Docs: [02-type-level-programming.md](../../docs/02-type-level-programming.md)

Most answers in this lab are **types**, so most checks are compile-time: `Expect<Equal<A, B>>` (from `shared/type-test.ts`) and `@ts-expect-error`. Run both kinds:

```bash
npx tsc -p .                                       # type tests
node --test lab-02-type-level/solutions.test.ts    # runtime tests
```

## Exercises

**2.1 Generics (topic 10).** Write `byId<T extends { id: string }>(items): Map<string, T>`, and a `const` type-parameter `tuple(...)` that keeps literal types. Show `byId` rejects items without `id`.

**2.2 keyof / typeof / indexed access (topic 11).** From a runtime `defaults` object, derive `Config` and `ConfigKey`, and write a typed `get(obj, key)` whose return type follows the key.

**2.3 Conditional types (topic 12).** Write `ElementOf<T>`, a recursive `UnwrapPromise<T>`, and `IsString<T>` that does **not** distribute (`IsString<string | number>` is `false`).

**2.4 Mapped types (topic 13).** Write `Mutable<T>`, `Getters<T>` (`name` → `getName`), and `PickByValue<T, V>`. Then write a runtime `makeGetters(obj)` whose return type is `Getters<typeof obj>`.

**2.5 Template literal types (topic 14).** Build `EventName` = `` `${Entity}.${Action}` `` and `RouteParams<"/orders/:orderId/lines/:lineId">` = `"orderId" | "lineId"`. Write `buildPath(template, params)` that requires exactly those params.

**2.6 Utility types (topic 15).** From `Customer`, derive `NewCustomer` (no `id`, `createdAt`) and `CustomerPatch`. Write a strict `OmitStrict<T, K extends keyof T>` and show plain `Omit` accepts a typo while yours does not. Use `NoInfer` so `createFsm("oops", ["idle", "running"])` fails.

**2.7 Discriminated unions (topic 16).** Write `describe(e: PaymentEvent)` with a `never` exhaustiveness check. Add a `"refunded"` event in your head: where would the compiler stop you?

**2.8 Guards, assertions, satisfies (topic 17).** Write `isMoney(v: unknown): v is Money`, `assertDefined`, and a `routes` table with `satisfies` that still knows its exact keys. Show that `filter(x => x !== null)` narrows on its own (inferred type predicates).

**2.9 Soundness holes (topic 18).** Demonstrate array covariance letting a `Cat` into a `Dog[]` at runtime. Then show that `readonly Dog[]` blocks the same bug.

## Check yourself
- When does a conditional type distribute over a union? How do you stop it? (topic 12)
- Why can't a generic function do `new T()`? (topic 10)
- What does `satisfies` give you that a type annotation does not? (topic 17)
