import { test } from "node:test";
import assert from "node:assert/strict";
import { z } from "zod";
import type { Equal, Expect } from "../shared/type-test.ts";
import {
  type Cancelled, type CustomerId, type Draft, type Order, type OrderId, type Paid, type Placed, type OrderRepository,
  add, addLine, cancel, httpStatusOf, makePlaceOrder, money, multiply, orderTotal, pay, place, PlaceOrderDto,
  RepositoryError, reserve, toCustomerId, toEmail, toOrderId, toSku,
} from "./domain.ts";

const OID = "7f9c2a51-3e2d-4a8b-9c1d-0b5e6f7a8b9c";
const CID = "0c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f";
const eur = (minor: bigint) => money(minor, "EUR");
const draft: Draft = { status: "draft", id: toOrderId(OID), customerId: toCustomerId(CID), lines: [{ sku: toSku("ABC-001"), quantity: 2, unitPrice: eur(1050n) }] };

test("3.1 illegal states do not compile", () => {
  // @ts-expect-error: a paid order must have a paymentRef
  const bad: Paid = { ...draft, status: "paid", placedAt: new Date() };
  // @ts-expect-error: a draft cannot carry a cancel reason
  const bad2: Draft = { ...draft, reason: "x" };
  assert.ok(bad && bad2);
});

test("3.2 brands keep IDs apart", () => {
  const orderId: OrderId = toOrderId(OID);
  const findCustomer = (id: CustomerId) => id;
  // @ts-expect-error: an OrderId is not a CustomerId, even though both are strings
  findCustomer(orderId);
  // @ts-expect-error: a raw string is not an Email
  const e: import("./domain.ts").Email = "a@b.io";
  assert.equal(toEmail("  Asha@Example.COM "), "asha@example.com");
  assert.throws(() => toEmail("nope"), TypeError);
  assert.throws(() => toOrderId("123"), TypeError);
  assert.ok(e);
});

test("3.3 money in minor units is exact", () => {
  assert.deepEqual(multiply(eur(10n), 3), eur(30n));             // 0.10 x 3 = 0.30 exactly
  assert.deepEqual(add(eur(1n), eur(2n)), eur(3n));
  assert.throws(() => add(eur(1n), money(1n, "USD")), /currency mismatch/);
  assert.deepEqual(orderTotal(draft), eur(2100n));
});

test("3.4 Result and exhaustive error mapping", () => {
  const stock = new Map([["ABC-001", 5]]);
  assert.deepEqual(reserve(stock, "ABC-001", 2), { ok: true, value: 3 });
  const r1 = reserve(stock, "ABC-001", 9);
  const r2 = reserve(stock, "ZZZ-999", 1);
  assert.equal(r1.ok ? 0 : httpStatusOf(r1.error), 409);
  assert.equal(r2.ok ? 0 : httpStatusOf(r2.error), 404);
});

test("3.5 parse, don't validate", () => {
  type _t = Expect<Equal<PlaceOrderDto, { customerId: string; lines: { sku: string; quantity: number }[] }>>;
  const good = PlaceOrderDto.safeParse({ customerId: CID, lines: [{ sku: "ABC-001", quantity: 1 }] });
  assert.equal(good.success, true);

  const bad = PlaceOrderDto.safeParse({ customerId: "x", lines: [{ sku: "abc", quantity: 0 }] });
  assert.equal(bad.success, false);
  if (!bad.success) {
    const paths = bad.error.issues.map(i => i.path.join("."));
    assert.deepEqual(paths.sort(), ["customerId", "lines.0.quantity", "lines.0.sku"]);   // all errors, not just the first
    assert.ok(z.flattenError(bad.error).fieldErrors.customerId);
  }

  const polluted = JSON.parse(`{"customerId":"${CID}","lines":[{"sku":"ABC-001","quantity":1}],"__proto__":{"isAdmin":true},"extra":1}`);
  const parsed = PlaceOrderDto.parse(polluted);
  assert.deepEqual(Object.keys(parsed), ["customerId", "lines"]);   // unknown keys stripped
  assert.equal(({} as Record<string, unknown>)["isAdmin"], undefined);
});

test("3.6 immutable updates", () => {
  const before: Draft = { ...draft, lines: [...draft.lines] };
  const after = addLine(before, { sku: toSku("XYZ-002"), quantity: 1, unitPrice: eur(500n) });
  assert.equal(before.lines.length, 1);
  assert.equal(after.lines.length, 2);
  // @ts-expect-error: lines is a readonly array...
  before.lines.push(after.lines[1]!);
  assert.equal(before.lines.length, 2);                      // ...but readonly is compile-time only
});

test("3.7 transitions only from allowed states", () => {
  const placed: Placed = place(draft, new Date("2026-12-01T10:00:00Z"));
  const paid = pay(placed, "pay-1");
  const cancelled: Cancelled = cancel(placed, "customer request");
  // @ts-expect-error: a cancelled order cannot be paid
  pay(cancelled, "pay-2");
  // @ts-expect-error: a paid order cannot be cancelled
  cancel(paid, "too late");
  assert.throws(() => place({ ...draft, lines: [] }, new Date()), /empty order/);

  const fromDb: Order = paid as Order;                       // a union, as loaded from storage
  if (fromDb.status === "placed") pay(fromDb, "x");          // narrowing is required first
  assert.equal(paid.paymentRef, "pay-1");
});

test("3.8 use case with in-memory adapters (no mocking library)", async () => {
  const saved = new Map<string, Order>();
  const orders: OrderRepository = {
    save: async o => { saved.set(o.id, o); },
    byId: async id => saved.get(id),
  };
  const placeOrder = makePlaceOrder({
    orders,
    clock: { now: () => new Date("2026-12-14T09:00:00Z") },
    prices: { priceOf: sku => (sku === "ABC-001" ? eur(1050n) : undefined) },
    newId: () => OID,
  });

  const r = await placeOrder({ customerId: CID, lines: [{ sku: "ABC-001", quantity: 3 }] });
  assert.equal(r.ok, true);
  assert.equal((await orders.byId(toOrderId(OID)))?.status, "placed");

  const r2 = await placeOrder({ customerId: CID, lines: [{ sku: "NOP-404", quantity: 1 }] });
  assert.deepEqual(r2, { ok: false, error: { code: "UNKNOWN_SKU", sku: "NOP-404" } });
});

test("3.9 error cause chain", () => {
  const root = new Error("connection reset");
  const e = new RepositoryError("load order failed", { cause: root });
  assert.ok(e instanceof RepositoryError && e instanceof Error);
  assert.equal(e.name, "RepositoryError");
  assert.equal(e.cause, root);
});
