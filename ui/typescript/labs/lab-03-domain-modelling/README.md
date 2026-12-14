# Lab 03 – Domain modelling with types (topics 19–26)

Docs: [03-domain-modelling.md](../../docs/03-domain-modelling.md)

You build a small order domain: a state machine, branded IDs, `Result` errors, a Zod boundary, and a use case wired through ports. Reference answers: `domain.ts` (the model) and `solutions.test.ts` (the checks).

```bash
npx tsc -p .
node --test lab-03-domain-modelling/solutions.test.ts
```

## Exercises

**3.1 Illegal states (topic 19).** Model `Order` as a discriminated union of `draft | placed | paid | cancelled`, where only `paid` has a `paymentRef` and only `cancelled` has a `reason`. Prove with `@ts-expect-error` that a paid order without `paymentRef` does not compile.

**3.2 Branded types (topic 20).** Create `OrderId`, `CustomerId`, `Sku` and `Email` brands with smart constructors. Prove that an `OrderId` cannot be passed where a `CustomerId` is expected, and that a raw string cannot be passed as `Email`.

**3.3 Money (topics 3, 20).** `Money` holds `amountMinor: bigint` and a `currency`. Write `add` (rejects mixed currencies) and `multiply(money, qty)`. Show that `0.10 × 3` is exact.

**3.4 Result (topic 21).** Write `reserve(stock, sku, qty): Result<number, ReserveError>` where `ReserveError` is `OUT_OF_STOCK | UNKNOWN_SKU`, and map each error code to an HTTP status with an exhaustive `switch`.

**3.5 Parse, don't validate (topic 22).** Write a Zod schema `PlaceOrderDto` (UUID customer, 1–100 lines, positive integer quantities, SKU pattern `^[A-Z]{3}-\d{3}$`). Derive the static type from it. Parse a good body, a bad body (collect *all* errors), and a body with an extra `__proto__` key: is it stripped?

**3.6 Immutability (topic 23).** Write `addLine(order: DeepReadonly<Draft>, line)` that returns a new draft and leaves the old one untouched. Show that `order.lines.push` does not compile.

**3.7 State machine (topic 24).** Write `place`, `pay` and `cancel` so that `pay` only accepts a `Placed` order and `cancel` accepts `Draft | Placed`. Prove `pay(cancelledOrder)` fails to compile.

**3.8 Ports and adapters (topic 25).** Define `OrderRepository` and `Clock` ports. Write `makePlaceOrder({ orders, clock, ids })` returning a use case. Test it with an in-memory repository and a fixed clock: no mocking library.

**3.9 Error chain (topic 26).** Write `RepositoryError extends Error` that keeps the original error as `cause`. Show `instanceof` and the `cause` chain.

## Check yourself
- Where does a branded `Email` lose its brand, and how do you get it back? (topic 20)
- Which failures belong in `Result`, and which should still throw? (topic 21)
- Why is a factory with a `deps` object enough DI for most services? (topic 25)
