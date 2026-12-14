# TypeScript for Solution Architects — Reading Notes

A TypeScript learning track for architects who already know a statically typed language (examples compare with Java where it helps). It runs from the type system up to architecture decisions for TypeScript codebases at scale.
Target versions: **TypeScript 7.0** (the native Go compiler) and **Node.js 24 LTS**. Almost everything also applies to TypeScript 5.x/6.x; where 7.0 differs, the notes say so.
Hands-on coding labs are in a separate folder: [`../labs/`](../labs/README.md).

## How each topic is written

Every topic follows the same shape:

- **Concept**: what it is and how it works.
- **Example**: TypeScript you can paste into a file and check with `tsc`.
- **Architect's view**: trade-offs, when to use it, how it affects system design.
- **Pitfalls**: what breaks in production.

## Levels

| Level | File | Topics |
|-------|------|--------|
| 1 – Language foundations | [01-foundations.md](01-foundations.md) | 1–9 |
| 2 – Type-level programming | [02-type-level-programming.md](02-type-level-programming.md) | 10–18 |
| 3 – Domain modelling with types | [03-domain-modelling.md](03-domain-modelling.md) | 19–26 |
| 4 – Modules, compiler and tooling | [04-modules-compiler-tooling.md](04-modules-compiler-tooling.md) | 27–35 |
| 5 – Runtime, async and service design | [05-runtime-async-services.md](05-runtime-async-services.md) | 36–42 |
| 6 – Architecture at scale | [06-architecture-at-scale.md](06-architecture-at-scale.md) | 43–50 |

## The one idea to hold on to

TypeScript types exist **only at compile time**. The compiler checks them, then erases them, and plain JavaScript runs. That one fact explains most of this track:

- There is no runtime type information, no reflection on generics, and no `instanceof` for interfaces (topics 1, 17).
- Data that crosses a trust boundary (HTTP, queues, files, env vars, `JSON.parse`) is `unknown` until you validate it at runtime (topic 22).
- Build tools can drop types without type-checking, so "it compiled" and "it type-checks" are two separate CI steps (topics 29, 30).

## Running example domain

Most examples use one small order-management domain, so each level builds on the one before:

```ts
type CustomerId = string & { readonly __brand: "CustomerId" };
type OrderId    = string & { readonly __brand: "OrderId" };

interface Money { readonly amountMinor: bigint; readonly currency: "EUR" | "USD" | "INR" }

interface OrderLine { readonly sku: string; readonly quantity: number; readonly unitPrice: Money }

type Order =
  | { status: "draft";     id: OrderId; customerId: CustomerId; lines: OrderLine[] }
  | { status: "placed";    id: OrderId; customerId: CustomerId; lines: OrderLine[]; placedAt: Date }
  | { status: "paid";      id: OrderId; customerId: CustomerId; lines: OrderLine[]; placedAt: Date; paymentRef: string }
  | { status: "cancelled"; id: OrderId; customerId: CustomerId; lines: OrderLine[]; reason: string };
```

Quick start:

```bash
node -v                    # 24.x
npm i -D typescript        # 7.x
npx tsc --init             # strict, nodenext, verbatimModuleSyntax by default
node order.ts              # Node 24 runs erasable TypeScript directly (topic 29)
npx tsc --noEmit           # the type check is a separate step
```
