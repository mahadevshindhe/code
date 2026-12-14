// Composition root (docs topics 25, 50): the only file that knows the concrete adapters.
//   node lab-06-service/src/main.ts       (from labs/)
import { randomUUID } from "node:crypto";
import { makePlaceOrder } from "../../lab-03-domain-modelling/domain.ts";
import { InMemoryOrderRepository, StaticPriceCatalog } from "./adapters.ts";
import { loadConfig } from "./config.ts";
import { createApp } from "./http.ts";

const config = loadConfig();
const levels = ["debug", "info", "warn", "error"] as const;
const log = (entry: Record<string, unknown>) => {
  if (levels.indexOf(entry["level"] as (typeof levels)[number]) >= levels.indexOf(config.LOG_LEVEL))
    console.log(JSON.stringify({ ts: new Date().toISOString(), ...entry }));
};

const orders = new InMemoryOrderRepository();
const prices = new StaticPriceCatalog({ "ABC-001": 1050n, "XYZ-002": 499n });
const placeOrder = makePlaceOrder({ orders, prices, clock: { now: () => new Date() }, newId: randomUUID });

const server = createApp({ placeOrder, orders, log, requestTimeoutMs: config.REQUEST_TIMEOUT_MS });
server.listen(config.PORT, () => log({ level: "info", msg: "listening", port: config.PORT }));

// Graceful shutdown: stop accepting, let in-flight requests finish, then exit.
for (const signal of ["SIGINT", "SIGTERM"] as const) {
  process.once(signal, () => {
    log({ level: "info", msg: "shutting down", signal });
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(1), 10_000).unref();
  });
}
