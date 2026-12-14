# Level 3 – Domain modelling with types

Topics 19–26. Goal: use the type system to make wrong programs fail to compile, and keep the domain core free of framework and I/O concerns.

---

## 19. Make illegal states unrepresentable

**Concept.** If a combination of fields is invalid, design the type so it cannot be built. The usual move is to replace a bag of optional fields with a discriminated union.

**Example.**
```ts
// Before: 2^3 combinations, most of them invalid (paid but no paymentRef? cancelled and paid?)
interface OrderLoose { status: string; paymentRef?: string; cancelReason?: string; placedAt?: Date }

// After: only valid combinations exist
type Order =
  | { status: "draft" }
  | { status: "placed";    placedAt: Date }
  | { status: "paid";      placedAt: Date; paymentRef: string }
  | { status: "cancelled"; reason: string };
```

**Architect's view.** Every invalid state the type rules out is a branch nobody has to test and an `if` nobody has to write. This is the highest-leverage use of TypeScript in a domain model.

**Pitfalls.** Persisting the union. Relational tables are flat, so the mapping layer must convert rows to the union and validate (a row with `status='paid'` and a NULL `payment_ref` must fail loudly).

---

## 20. Branded types and value objects

**Concept.** Structural typing makes `CustomerId` and `OrderId` interchangeable if both are `string`. A **brand** adds a phantom property that exists only in the type, so the two no longer mix. A smart constructor is the only way to create one.

**Example.**
```ts
declare const brand: unique symbol;
type Brand<T, B extends string> = T & { readonly [brand]: B };

type Email   = Brand<string, "Email">;
type OrderId = Brand<string, "OrderId">;

function toEmail(raw: string): Email {
  const v = raw.trim().toLowerCase();
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(v)) throw new TypeError(`invalid email: ${raw}`);
  return v as Email;                       // the single sanctioned cast
}

function sendReceipt(to: Email, order: OrderId) { /* ... */ }
// sendReceipt("x@y.z", "o-1");            // error: string is not Email
```

**Architect's view.** Brand IDs, money, email addresses, and anything else where "it's a string" hides a rule. The brand is free at runtime: no wrapper object, no allocation, JSON-serializable as-is.

**Pitfalls.** Brands do not survive serialization: after `JSON.parse` you must run the smart constructor again (topic 22).

**Java comparison.** Similar to a Java `record OrderId(String value)`, without the object allocation.

---

## 21. Errors: exceptions vs `Result` values

**Concept.** TypeScript has no checked exceptions: a function's type says nothing about what it throws. Two styles:

- **Exceptions** for bugs and infrastructure failures (network down, invariant broken).
- **Result values** for expected business outcomes (insufficient stock, card declined) that the caller must handle.

**Example.**
```ts
type Result<T, E> = { ok: true; value: T } | { ok: false; error: E };
const ok  = <T>(value: T): Result<T, never> => ({ ok: true, value });
const err = <E>(error: E): Result<never, E> => ({ ok: false, error });

type ReserveError = { code: "OUT_OF_STOCK"; sku: string } | { code: "UNKNOWN_SKU"; sku: string };

function reserve(stock: Map<string, number>, sku: string, qty: number): Result<number, ReserveError> {
  const have = stock.get(sku);
  if (have === undefined) return err({ code: "UNKNOWN_SKU", sku });
  if (have < qty) return err({ code: "OUT_OF_STOCK", sku });
  stock.set(sku, have - qty);
  return ok(have - qty);
}
```

**Architect's view.** Expected failures in the return type are visible in signatures, exhaustively checkable (topic 16), and map cleanly to HTTP status codes at the edge. Pick one style per layer and write it down; mixing both randomly is the worst option.

**Pitfalls.** Wrapping everything in `Result`, including bugs. Programmer errors should still throw, crash the request, and page someone.

---

## 22. Parse, don't validate: runtime schemas at trust boundaries

**Concept.** At each boundary (HTTP body, queue message, env vars, DB JSON column, third-party API), turn `unknown` into a typed value **once**, with a runtime schema. Derive the static type from the schema so the two cannot drift.

**Example (Zod 4).**
```ts
import { z } from "zod";

const OrderLineDto = z.object({
  sku: z.string().min(1),
  quantity: z.number().int().positive(),
});
const PlaceOrderDto = z.object({
  customerId: z.uuid(),
  lines: z.array(OrderLineDto).min(1).max(100),
});
type PlaceOrderDto = z.infer<typeof PlaceOrderDto>;   // the static type, derived

const parsed = PlaceOrderDto.safeParse(JSON.parse(body));
if (!parsed.success) return badRequest(z.flattenError(parsed.error));
handle(parsed.data);                                   // typed and checked
```

**Architect's view.** This is the single most important runtime rule in a TypeScript system. Options: Zod, Valibot (smaller bundles), ArkType, TypeBox (emits JSON Schema, fast with AJV). Pick one per organization, and prefer one that can export **JSON Schema/OpenAPI** so the same schema documents the API (topic 40).

**Pitfalls.** Validating at the edge, then passing `any` inward. Or the opposite: re-validating in every layer. Parse once at the boundary, then trust the type inside.

---

## 23. Immutability

**Concept.** TypeScript offers compile-time immutability (`readonly`, `ReadonlyArray<T>`, `Readonly<T>`, `as const`). JavaScript offers runtime immutability (`Object.freeze`, shallow). Copy-on-write is done with spreads and the non-mutating array methods (`toSorted`, `toReversed`, `with`, `toSpliced`).

**Example.**
```ts
type DeepReadonly<T> = T extends (infer E)[] ? readonly DeepReadonly<E>[]
  : T extends object ? { readonly [K in keyof T]: DeepReadonly<T[K]> } : T;

function addLine(order: DeepReadonly<{ lines: { sku: string }[] }>, sku: string) {
  return { ...order, lines: [...order.lines, { sku }] };      // new object, old one untouched
}
const sorted = [3, 1, 2].toSorted();                          // [1, 2, 3], original kept
```

**Architect's view.** Immutable domain objects make concurrency reasoning, caching and change detection (React, Redux, Angular signals) trivial. Use compile-time `readonly` everywhere by default; use `Object.freeze` only for shared constants.

**Pitfalls.** `readonly` is shallow, and a `readonly` array can still be cast back to mutable. Spreads copy one level only, so nested objects are shared between the old and new values.

---

## 24. State machines in types

**Concept.** Encode which transitions are allowed, so that `pay()` on a cancelled order is a compile error, not a runtime check.

**Example.**
```ts
type Draft     = { status: "draft";     lines: string[] };
type Placed    = { status: "placed";    lines: string[]; placedAt: Date };
type Paid      = { status: "paid";      lines: string[]; placedAt: Date; paymentRef: string };
type Cancelled = { status: "cancelled"; lines: string[]; reason: string };

const place  = (o: Draft): Placed => ({ ...o, status: "placed", placedAt: new Date() });
const pay    = (o: Placed, paymentRef: string): Paid => ({ ...o, status: "paid", paymentRef });
const cancel = (o: Draft | Placed, reason: string): Cancelled => ({ status: "cancelled", lines: o.lines, reason });
// pay(cancelledOrder, "x")   // error: Cancelled is not assignable to Placed
```

**Architect's view.** Transition functions that take a specific state are cheap and readable. For complex workflows (timers, parallel states, persistence, visualisation), use a library such as XState, or keep the state machine in an orchestrator (Temporal, Step Functions).

**Pitfalls.** The state from storage is a union. You must narrow it first (`if (o.status === "placed") pay(o, ref)`), which forces you to handle the other states. That is the point.

---

## 25. Ports and adapters without a DI framework

**Concept.** Keep the domain and use cases free of I/O. Define **ports** (interfaces) in the core, implement **adapters** at the edge, and wire them in one **composition root**. Plain function arguments are enough for dependency injection.

**Example.**
```ts
// core/ports.ts
export interface OrderRepository { save(o: Order): Promise<void>; byId(id: OrderId): Promise<Order | undefined> }
export interface Clock { now(): Date }

// core/place-order.ts: a use case, created by a factory that takes its dependencies
export function makePlaceOrder(deps: { orders: OrderRepository; clock: Clock }) {
  return async function placeOrder(cmd: PlaceOrderDto): Promise<Result<OrderId, PlaceOrderError>> { /* ... */ };
}

// main.ts: the composition root, the only place that knows the concrete classes
const placeOrder = makePlaceOrder({ orders: new PgOrderRepository(pool), clock: { now: () => new Date() } });
```

**Architect's view.** Factories with explicit dependency objects give you everything Spring DI gives a typical service: testability, swapping adapters, one place for wiring. They need no decorators or reflection. Containers (NestJS, InversifyJS, tsyringe) pay off for large teams that want uniform module conventions.

**Pitfalls.** Ports that leak adapter types (`save(o: Order): Promise<PgQueryResult>`) defeat the purpose. Enforce the dependency direction with a lint rule (topic 44).

**Java comparison.** Hexagonal architecture is the same; constructor injection becomes "a factory function's parameter".

---

## 26. Error types and the `cause` chain

**Concept.** Subclass `Error` for infrastructure and programmer errors, keep the original with `{ cause }`, and narrow `unknown` in `catch`.

**Example.**
```ts
class RepositoryError extends Error {
  override readonly name = "RepositoryError";
  constructor(message: string, options?: ErrorOptions) { super(message, options); }
}

async function load(id: string) {
  try { return await db.query("select ...", [id]); }
  catch (e) { throw new RepositoryError(`load order ${id} failed`, { cause: e }); }
}

function messageOf(e: unknown): string {
  return e instanceof Error ? e.message : String(e);
}
```

**Architect's view.** Define a small error taxonomy for the whole system (validation, not-found, conflict, unauthorized, dependency-failure, bug) and map it to HTTP status codes and log levels in **one** place. `cause` keeps the full chain in logs without losing the original stack.

**Pitfalls.** `instanceof` across package copies: two copies of a library in `node_modules` mean two different `Error` classes, and `instanceof` fails. Checking a `code` or `name` string is more robust across package boundaries.
