# Lab 01 – Language foundations (topics 1–9)

Docs: [01-foundations.md](../../docs/01-foundations.md)

Try each exercise yourself first, in a scratch file such as `lab-01-foundations/my-answers.test.ts` (it is picked up by the type check). Then compare with `solutions.test.ts`, or run it:

```bash
node --test lab-01-foundations/solutions.test.ts     # runtime checks
npx tsc -p .                                         # type checks, including the @ts-expect-error lines
```

## Exercises

**1.1 Erasure (topic 1).** Write `total(prices: number[]): number`. Then show that a value typed `number[]` by an `as` cast can still hold strings at runtime, and what `total` returns for it. What does this say about trust boundaries?

**1.2 Structural typing (topic 2).** Define `interface Point { x: number; y: number }`. Show that a class with no `implements` clause is assignable to it, that an object literal with an extra property is rejected, and that the same object via a variable is accepted.

**1.3 Literal types (topic 3).**
- a. From `const CURRENCIES = ["EUR", "USD", "INR"] as const`, derive `type Currency` and write `isCurrency(s: string): s is Currency`.
- b. Show `0.1 + 0.2 !== 0.3`, then add `0.10` ten times in integer minor units with `bigint` and get exactly `100n`.
- c. Show that `2 ** 53 + 1` cannot be represented as a `number`.

**1.4 `unknown` and `never` (topic 4).** Write `getId(json: string): number | undefined` that parses JSON into `unknown` and narrows (no `as`, no `any`) to read a numeric `id`. Write `fail(msg): never`.

**1.5 Narrowing (topic 5).** Write `format(id: string | number | null): string`. Then write `describeCount(count?: number)` that treats `0` as a real value (the truthiness trap).

**1.6 Interfaces vs types (topic 6).** Model `Entity` and `Customer extends Entity` as interfaces, and `Result<T>` as a type alias union. Write a type test proving `Customer["id"]` is `string`.

**1.7 Functions (topic 7).** Write `parseAmount` with two overloads (`string` and `number`). Prove with `@ts-expect-error` that it rejects a `boolean`.

**1.8 Objects (topic 8).** With `noUncheckedIndexedAccess` on, read a missing key from a `Record<string, number>` and handle `undefined`. With `exactOptionalPropertyTypes` on, show that `{ retries: undefined }` is rejected for `retries?: number`.

**1.9 Classes (topic 9).** Write `Account` with a `#balanceMinor` bigint field, `deposit` that rejects non-positive amounts with `RangeError`, and a `balance` getter. Show that `#balanceMinor` is not reachable even through `any`. Replace an `enum OrderStatus` with an `as const` object and a derived type.

## Check yourself
- Why can't `tsc` errors protect you from a bad HTTP request body? (topic 1)
- When does an excess property check fire, and when not? (topic 2)
- Why does `erasableSyntaxOnly` ban `enum`? (topics 9, 29)
