import { test } from "node:test";
import assert from "node:assert/strict";
import type { Equal, Expect } from "../shared/type-test.ts";

// 1.1 Erasure ---------------------------------------------------------------
function total(prices: number[]): number {
  return prices.reduce((sum, p) => sum + p, 0);
}

test("1.1 types are erased: a cast is not a check", () => {
  assert.equal(total([1, 2, 3]), 6);
  const fromTheWire = JSON.parse('[1, "2", 3]') as number[];   // compiles: 'as' is a promise, not a check
  assert.equal(total(fromTheWire), "123");                     // string concatenation at runtime
});

// 1.2 Structural typing ------------------------------------------------------
interface Point { x: number; y: number }
class Pixel { x = 1; y = 2; color = "red" }

test("1.2 structural typing", () => {
  const p: Point = new Pixel();                // no 'implements' needed
  // @ts-expect-error: excess property check on a fresh object literal
  const q: Point = { x: 1, y: 2, z: 3 };
  const tmp = { x: 1, y: 2, z: 3 };
  const r: Point = tmp;                        // accepted: not a fresh literal
  assert.deepEqual([p.x, q.x, r.x], [1, 1, 1]);
});

// 1.3 Literal types -----------------------------------------------------------
const CURRENCIES = ["EUR", "USD", "INR"] as const;
type Currency = (typeof CURRENCIES)[number];
type _c = Expect<Equal<Currency, "EUR" | "USD" | "INR">>;
const isCurrency = (s: string): s is Currency => (CURRENCIES as readonly string[]).includes(s);

test("1.3 literal types, floats, bigint", () => {
  assert.equal(isCurrency("EUR"), true);
  assert.equal(isCurrency("GBP"), false);

  assert.notEqual(0.1 + 0.2, 0.3);
  let sumMinor = 0n;
  for (let i = 0; i < 10; i++) sumMinor += 10n;              // 0.10 is 10 minor units
  assert.equal(sumMinor, 100n);

  assert.equal(2 ** 53 + 1, 2 ** 53);                        // precision lost above MAX_SAFE_INTEGER
  assert.equal(Number.isSafeInteger(2 ** 53), false);
});

// 1.4 unknown and never ------------------------------------------------------
function getId(json: string): number | undefined {
  const data: unknown = JSON.parse(json);
  if (typeof data === "object" && data !== null && "id" in data && typeof data.id === "number") return data.id;
  return undefined;
}
function fail(message: string): never { throw new Error(message); }

test("1.4 unknown is narrowed, never throws", () => {
  assert.equal(getId('{"id": 7}'), 7);
  assert.equal(getId('{"id": "7"}'), undefined);
  assert.equal(getId("null"), undefined);
  assert.throws(() => fail("boom"), /boom/);
});

// 1.5 Narrowing ---------------------------------------------------------------
function format(id: string | number | null): string {
  if (id === null) return "n/a";
  if (typeof id === "number") return id.toFixed(0);
  return id.toUpperCase();
}
const describeCountBuggy = (count?: number) => (count ? `${count} items` : "unknown");
const describeCount = (count?: number) => (count !== undefined ? `${count} items` : "unknown");

test("1.5 narrowing and the truthiness trap", () => {
  assert.deepEqual([format(null), format(4.2), format("ab")], ["n/a", "4", "AB"]);
  assert.equal(describeCountBuggy(0), "unknown");             // the bug
  assert.equal(describeCount(0), "0 items");
  assert.equal(describeCount(), "unknown");
});

// 1.6 Interfaces vs type aliases ---------------------------------------------
interface Entity { readonly id: string }
interface Customer extends Entity { name: string; email: string }
type Result<T> = { ok: true; value: T } | { ok: false; error: string };
type _id = Expect<Equal<Customer["id"], string>>;

test("1.6 a union type alias narrows on its discriminant", () => {
  const r: Result<Customer> = { ok: true, value: { id: "c1", name: "Asha", email: "a@x.io" } };
  assert.equal(r.ok ? r.value.name : r.error, "Asha");
});

// 1.7 Overloads ----------------------------------------------------------------
function parseAmount(v: string): number;
function parseAmount(v: number): number;
function parseAmount(v: string | number): number { return typeof v === "string" ? Number(v) : v; }

test("1.7 overloads", () => {
  assert.equal(parseAmount("12.5"), 12.5);
  assert.equal(parseAmount(3), 3);
  // @ts-expect-error: no overload takes a boolean
  parseAmount(true);
});

// 1.8 Objects -------------------------------------------------------------------
interface Settings { readonly region: string; retries?: number }

test("1.8 noUncheckedIndexedAccess and exactOptionalPropertyTypes", () => {
  const prices: Record<string, number> = { A1: 100 };
  const p = prices["B2"];
  type _p = Expect<Equal<typeof p, number | undefined>>;
  assert.equal(p ?? 0, 0);

  const ok: Settings = { region: "eu" };
  // @ts-expect-error: 'undefined' is not 'missing' under exactOptionalPropertyTypes
  const bad: Settings = { region: "eu", retries: undefined };
  assert.equal("retries" in ok, false);
  assert.equal("retries" in bad, true);                       // the runtime difference the flag protects
});

// 1.9 Classes ---------------------------------------------------------------------
class Account {
  #balanceMinor = 0n;
  readonly id: string;
  constructor(id: string) { this.id = id; }
  deposit(amountMinor: bigint): void {
    if (amountMinor <= 0n) throw new RangeError("amount must be positive");
    this.#balanceMinor += amountMinor;
  }
  get balance(): bigint { return this.#balanceMinor; }
}

const OrderStatus = { Draft: "draft", Placed: "placed", Paid: "paid" } as const;
type OrderStatus = (typeof OrderStatus)[keyof typeof OrderStatus];
type _s = Expect<Equal<OrderStatus, "draft" | "placed" | "paid">>;

test("1.9 #private is enforced at runtime; as-const replaces enum", () => {
  const a = new Account("acc-1");
  a.deposit(250n);
  assert.equal(a.balance, 250n);
  assert.throws(() => a.deposit(0n), RangeError);
  assert.equal((a as any)["#balanceMinor"], undefined);       // not a normal property
  assert.deepEqual(Object.keys(a), ["id"]);

  const s: OrderStatus = OrderStatus.Paid;
  assert.equal(s, "paid");
});
