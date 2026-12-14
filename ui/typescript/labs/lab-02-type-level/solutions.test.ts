import { test } from "node:test";
import assert from "node:assert/strict";
import type { Equal, Expect } from "../shared/type-test.ts";

// 2.1 Generics ----------------------------------------------------------------------
function byId<T extends { id: string }>(items: readonly T[]): Map<string, T> {
  return new Map(items.map(i => [i.id, i]));
}
function tuple<const T extends readonly unknown[]>(...xs: T): T { return xs; }

test("2.1 generics and const type parameters", () => {
  const m = byId([{ id: "a", n: 1 }, { id: "b", n: 2 }]);
  assert.equal(m.get("b")?.n, 2);                     // T is inferred, so .n is known
  // @ts-expect-error: items must have an 'id: string'
  byId([{ n: 1 }]);
  const t = tuple("a", 1);
  type _t = Expect<Equal<typeof t, readonly ["a", 1]>>;
  assert.deepEqual(t, ["a", 1]);
});

// 2.2 keyof / typeof / indexed access ----------------------------------------------
const defaults = { region: "eu-west-1", retries: 3, debug: false };
type Config = typeof defaults;
type ConfigKey = keyof Config;
type _k = Expect<Equal<ConfigKey, "region" | "retries" | "debug">>;
function get<T, K extends keyof T>(obj: T, key: K): T[K] { return obj[key]; }

test("2.2 derive types from values", () => {
  const r = get(defaults, "retries");
  type _r = Expect<Equal<typeof r, number>>;
  assert.equal(r, 3);
  // @ts-expect-error: not a key of Config
  get(defaults, "timeout");
});

// 2.3 Conditional types --------------------------------------------------------------
type ElementOf<T> = T extends readonly (infer E)[] ? E : never;
type UnwrapPromise<T> = T extends Promise<infer V> ? UnwrapPromise<V> : T;
type IsString<T> = [T] extends [string] ? true : false;
type IsStringDistributive<T> = T extends string ? true : false;

type _c1 = Expect<Equal<ElementOf<string[]>, string>>;
type _c2 = Expect<Equal<UnwrapPromise<Promise<Promise<number>>>, number>>;
type _c3 = Expect<Equal<IsString<string | number>, false>>;
type _c4 = Expect<Equal<IsStringDistributive<string | number>, boolean>>;   // true | false
type _c5 = Expect<Equal<UnwrapPromise<Promise<number>>, Awaited<Promise<number>>>>;

// 2.4 Mapped types ----------------------------------------------------------------------
type Mutable<T> = { -readonly [K in keyof T]: T[K] };
type Getters<T> = { [K in keyof T as `get${Capitalize<string & K>}`]: () => T[K] };
type PickByValue<T, V> = { [K in keyof T as T[K] extends V ? K : never]: T[K] };

type _m1 = Expect<Equal<Mutable<{ readonly a: 1 }>, { a: 1 }>>;
type _m2 = Expect<Equal<Getters<{ name: string; age: number }>, { getName: () => string; getAge: () => number }>>;
type _m3 = Expect<Equal<PickByValue<{ a: number; b: string; c: number }, number>, { a: number; c: number }>>;

function makeGetters<T extends Record<string, unknown>>(obj: T): Getters<T> {
  const out: Record<string, () => unknown> = {};
  for (const [k, v] of Object.entries(obj)) out[`get${k[0]!.toUpperCase()}${k.slice(1)}`] = () => v;
  return out as Getters<T>;          // shortcut: one cast where runtime and type-level mapping meet
}

test("2.4 runtime mapping matches the mapped type", () => {
  const g = makeGetters({ name: "Asha", age: 41 });
  assert.equal(g.getName(), "Asha");
  assert.equal(g.getAge(), 41);
});

// 2.5 Template literal types ---------------------------------------------------------------
type Entity = "order" | "customer";
type Action = "created" | "updated";
type EventName = `${Entity}.${Action}`;
type _e = Expect<Equal<EventName, "order.created" | "order.updated" | "customer.created" | "customer.updated">>;

type RouteParams<P extends string> =
  P extends `${string}:${infer Param}/${infer Rest}` ? Param | RouteParams<Rest>
  : P extends `${string}:${infer Param}` ? Param : never;
type _rp = Expect<Equal<RouteParams<"/orders/:orderId/lines/:lineId">, "orderId" | "lineId">>;

function buildPath<P extends string>(template: P, params: Record<RouteParams<P>, string>): string {
  return template.replace(/:(\w+)/g, (_, name: string) => encodeURIComponent((params as Record<string, string>)[name]!));
}

test("2.5 typed route parameters", () => {
  assert.equal(buildPath("/orders/:orderId/lines/:lineId", { orderId: "o 1", lineId: "7" }), "/orders/o%201/lines/7");
  // @ts-expect-error: lineId is missing
  buildPath("/orders/:orderId/lines/:lineId", { orderId: "o1" });
});

// 2.6 Utility types --------------------------------------------------------------------------
interface Customer { id: string; name: string; email: string; createdAt: Date }
type NewCustomer = Omit<Customer, "id" | "createdAt">;
type CustomerPatch = Partial<Pick<Customer, "name" | "email">>;
type OmitStrict<T, K extends keyof T> = Omit<T, K>;

type _u1 = Expect<Equal<NewCustomer, { name: string; email: string }>>;
type _u2 = Expect<Equal<CustomerPatch, { name?: string; email?: string }>>;
type _u3 = Omit<Customer, "createdat">;                // typo accepted: omits nothing
// @ts-expect-error: OmitStrict rejects keys that do not exist
type _u4 = OmitStrict<Customer, "createdat">;

function createFsm<S extends string>(initial: NoInfer<S>, states: readonly S[]) { return { initial, states }; }

test("2.6 NoInfer", () => {
  assert.equal(createFsm("idle", ["idle", "running"]).initial, "idle");
  // @ts-expect-error: "oops" is not one of the states
  createFsm("oops", ["idle", "running"]);
});

// 2.7 Discriminated unions ------------------------------------------------------------------
type PaymentEvent =
  | { type: "authorized"; amountMinor: bigint }
  | { type: "captured"; amountMinor: bigint; captureId: string }
  | { type: "failed"; reason: string };

function describe(e: PaymentEvent): string {
  switch (e.type) {
    case "authorized": return `authorized ${e.amountMinor}`;
    case "captured": return `captured ${e.captureId}`;
    case "failed": return `failed: ${e.reason}`;
    default: {
      const unhandled: never = e;      // adding "refunded" to PaymentEvent makes this line fail to compile
      throw new Error(`unhandled event ${JSON.stringify(unhandled)}`);
    }
  }
}

test("2.7 exhaustive switch, with a runtime guard for unknown data", () => {
  assert.equal(describe({ type: "captured", amountMinor: 5n, captureId: "c-9" }), "captured c-9");
  const fromNewerProducer = { type: "refunded" } as unknown as PaymentEvent;
  assert.throws(() => describe(fromNewerProducer), /unhandled event/);
});

// 2.8 Guards, assertion functions, satisfies -------------------------------------------------
interface Money { amountMinor: bigint; currency: string }
function isMoney(v: unknown): v is Money {
  return typeof v === "object" && v !== null
    && "amountMinor" in v && typeof v.amountMinor === "bigint"
    && "currency" in v && typeof v.currency === "string";
}
function assertDefined<T>(v: T, msg: string): asserts v is NonNullable<T> {
  if (v == null) throw new Error(msg);
}
const routes = {
  home: { path: "/", auth: false },
  admin: { path: "/admin", auth: true },
} satisfies Record<string, { path: string; auth: boolean }>;
type _r1 = Expect<Equal<keyof typeof routes, "home" | "admin">>;

test("2.8 guards and satisfies", () => {
  const v: unknown = { amountMinor: 10n, currency: "EUR" };
  assert.equal(isMoney(v) ? v.currency : "no", "EUR");
  assert.equal(isMoney({ amountMinor: 10, currency: "EUR" }), false);

  const maybe: string | undefined = process.env["HOME_NOT_SET_IN_LAB"];
  assert.throws(() => assertDefined(maybe, "missing"), /missing/);

  const xs = [1, null, 2].filter(x => x !== null);   // inferred type predicate (TS 5.5+)
  type _x = Expect<Equal<typeof xs, number[]>>;
  assert.deepEqual(xs, [1, 2]);
  assert.equal(routes.admin.path, "/admin");
});

// 2.9 Soundness: array covariance ------------------------------------------------------------
interface Animal { name: string }
interface Dog extends Animal { bark(): string }
interface Cat extends Animal { meow(): string }

test("2.9 array covariance is unsound; readonly arrays close the hole", () => {
  const dogs: Dog[] = [{ name: "Rex", bark: () => "woof" }];
  const animals: Animal[] = dogs;                         // allowed (covariant arrays)
  const cat: Cat = { name: "Tom", meow: () => "meow" };
  animals.push(cat);                                      // compiles...
  assert.throws(() => dogs.map(d => d.bark()), TypeError);   // ...and fails at runtime

  const safeDogs: readonly Dog[] = [{ name: "Rex", bark: () => "woof" }];
  const safeAnimals: readonly Animal[] = safeDogs;
  // @ts-expect-error: readonly arrays have no push
  safeAnimals.push(cat);
});
