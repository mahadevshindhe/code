import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import type { AddressInfo } from "node:net";
import { z } from "zod";
import { makePlaceOrder } from "../lab-03-domain-modelling/domain.ts";
import { InMemoryOrderRepository, StaticPriceCatalog } from "./src/adapters.ts";
import { loadConfig } from "./src/config.ts";
import { OrderResponse, PlaceOrderRequest, ProblemDetails } from "./src/contracts.ts";
import { createApp } from "./src/http.ts";

const CID = "0c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f";
const logs: Record<string, unknown>[] = [];
const orders = new InMemoryOrderRepository();
const placeOrder = makePlaceOrder({
  orders,
  prices: new StaticPriceCatalog({ "ABC-001": 1050n, "XYZ-002": 499n }),
  clock: { now: () => new Date("2026-12-14T09:00:00Z") },
  newId: () => crypto.randomUUID(),
});
const server = createApp({ placeOrder, orders, log: e => logs.push(e), requestTimeoutMs: 500 });
let base = "";

before(async () => {
  await new Promise<void>(r => server.listen(0, r));             // port 0: a free port, so tests can run in parallel
  base = `http://localhost:${(server.address() as AddressInfo).port}`;
});
after(() => new Promise<void>(r => server.close(() => r())));

const post = (body: string, contentType = "application/json") =>
  fetch(`${base}/orders`, { method: "POST", headers: { "content-type": contentType, "x-request-id": "test-req-1" }, body });

test("6.1 place an order, then read it back (contract-checked response)", async () => {
  const res = await post(JSON.stringify({ customerId: CID, lines: [{ sku: "ABC-001", quantity: 2 }, { sku: "XYZ-002", quantity: 1 }] }));
  assert.equal(res.status, 201);
  const body = OrderResponse.parse(await res.json());          // the client validates too: contract test
  assert.equal(body.status, "placed");
  assert.equal(body.totalMinor, "2599");                         // 2 x 10.50 + 4.99, exact
  assert.equal(res.headers.get("x-request-id"), "test-req-1");

  const again = await fetch(`${base}${res.headers.get("location")}`);
  assert.equal(again.status, 200);
  assert.deepEqual(OrderResponse.parse(await again.json()), body);
});

test("6.2 boundary errors map to problem details", async () => {
  const cases: [Response, number][] = [
    [await post(JSON.stringify({ customerId: "nope", lines: [] })), 400],
    [await post("{not json"), 400],
    [await post("{}", "text/plain"), 415],
    [await post(JSON.stringify({ customerId: CID, lines: [{ sku: "ABC-001", quantity: 1 }], pad: "x".repeat(70_000) })), 413],
    [await post(JSON.stringify({ customerId: CID, lines: [{ sku: "NOP-404", quantity: 1 }] })), 422],
    [await fetch(`${base}/orders/not-a-uuid`), 404],
    [await fetch(`${base}/orders/${crypto.randomUUID()}`), 404],
    [await fetch(`${base}/nowhere`), 404],
  ];
  for (const [res, status] of cases) {
    assert.equal(res.status, status);
    assert.equal(res.headers.get("content-type"), "application/problem+json");
    ProblemDetails.parse(await res.json());
  }
  const first = await post(JSON.stringify({ customerId: "nope", lines: [] }));
  const details = ProblemDetails.parse(await first.json());
  assert.deepEqual(Object.keys(details.errors ?? {}).sort(), ["customerId", "lines"]);   // every field error at once
});

test("6.3 slow handler → 503, unexpected error → 500 without leaking internals", async () => {
  const slowRepo = new InMemoryOrderRepository();
  const slow = createApp({
    placeOrder: async () => { await new Promise(r => setTimeout(r, 300)); throw new Error("SELECT * FROM secret_table failed"); },
    orders: slowRepo, log: e => logs.push(e), requestTimeoutMs: 50,
  });
  const broken = createApp({
    placeOrder: async () => { throw new Error("SELECT * FROM secret_table failed"); },
    orders: slowRepo, log: e => logs.push(e), requestTimeoutMs: 500,
  });
  for (const [app, status] of [[slow, 503], [broken, 500]] as const) {
    await new Promise<void>(r => app.listen(0, r));
    const url = `http://localhost:${(app.address() as AddressInfo).port}/orders`;
    const res = await fetch(url, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ customerId: CID, lines: [{ sku: "ABC-001", quantity: 1 }] }) });
    assert.equal(res.status, status);
    assert.doesNotMatch(await res.text(), /secret_table/);
    await new Promise<void>(r => app.close(() => r()));
  }
  assert.ok(logs.some(l => l["level"] === "error" && String(l["err"]).includes("secret_table")));   // the detail is in the logs
});

test("6.4 every request is logged with its request id", () => {
  const access = logs.filter(l => l["requestId"] === "test-req-1" && l["status"] === 201);
  assert.equal(access.length, 1);
  assert.equal(typeof access[0]!["ms"], "number");
});

test("6.5 config fails fast", () => {
  assert.equal(loadConfig({}).PORT, 3000);
  assert.throws(() => loadConfig({ PORT: "http", LOG_LEVEL: "loud" }), /invalid configuration[\s\S]*PORT[\s\S]*LOG_LEVEL/);
});

test("6.6 the contract exports as JSON Schema (for OpenAPI)", () => {
  const schema = z.toJSONSchema(PlaceOrderRequest) as { required?: string[]; properties?: Record<string, unknown> };
  assert.deepEqual(schema.required?.sort(), ["customerId", "lines"]);
  assert.ok(schema.properties?.["lines"]);
});

test("6.7 dependency rule: the domain imports no adapters, HTTP or Node I/O", () => {
  // shortcut: a regex over one file; use dependency-cruiser or eslint-plugin-boundaries in a real repo (docs topic 44)
  const src = readFileSync(new URL("../lab-03-domain-modelling/domain.ts", import.meta.url), "utf8");
  const imports = [...src.matchAll(/^import .* from "([^"]+)"/gm)].map(m => m[1]);
  assert.deepEqual(imports, ["zod"]);
});
