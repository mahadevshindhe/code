// HTTP adapter (docs topics 22, 26, 37, 42, 50): parse unknown → DTO, call the use case,
// map Result/errors to status codes in ONE place, and keep request context for logs.
import { createServer, type IncomingMessage, type Server, type ServerResponse } from "node:http";
import { AsyncLocalStorage } from "node:async_hooks";
import { randomUUID } from "node:crypto";
import { z } from "zod";
import { makePlaceOrder, orderTotal, toOrderId, type Order, type OrderRepository } from "../../lab-03-domain-modelling/domain.ts";
import { TimeoutError, withTimeout } from "../../lab-05-async/async-tools.ts";
import { PlaceOrderRequest, type OrderResponse, type ProblemDetails } from "./contracts.ts";

export type LogFn = (entry: Record<string, unknown>) => void;
export interface HttpDeps {
  placeOrder: ReturnType<typeof makePlaceOrder>;
  orders: OrderRepository;
  log: LogFn;
  requestTimeoutMs: number;
}

const MAX_BODY_BYTES = 64 * 1024;
const requestContext = new AsyncLocalStorage<{ requestId: string }>();

class HttpError extends Error {
  readonly status: number;
  readonly errors: Record<string, string[]> | undefined;
  constructor(status: number, message: string, errors?: Record<string, string[]>) {
    super(message);
    this.status = status;
    this.errors = errors;
  }
}

async function readJson(req: IncomingMessage): Promise<unknown> {
  if (!req.headers["content-type"]?.startsWith("application/json")) throw new HttpError(415, "expected application/json");
  const chunks: Buffer[] = [];
  let size = 0;
  for await (const chunk of req as AsyncIterable<Buffer>) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) throw new HttpError(413, `body larger than ${MAX_BODY_BYTES} bytes`);
    chunks.push(chunk);
  }
  try { return JSON.parse(Buffer.concat(chunks).toString("utf8")) as unknown; }
  catch { throw new HttpError(400, "malformed JSON"); }
}

const toResponse = (o: Order): OrderResponse => {
  const total = orderTotal(o);
  return {
    id: o.id, status: o.status, customerId: o.customerId,
    lines: o.lines.map(l => ({ sku: l.sku, quantity: l.quantity, unitPriceMinor: l.unitPrice.amountMinor.toString(), currency: l.unitPrice.currency })),
    totalMinor: total.amountMinor.toString(), currency: total.currency,
  };
};

function send(res: ServerResponse, status: number, body: unknown, contentType = "application/json"): void {
  if (res.headersSent) return;              // a timed-out handler finishing late must not write again
  res.writeHead(status, { "content-type": contentType, "x-request-id": requestContext.getStore()?.requestId ?? "" });
  res.end(JSON.stringify(body));
}

function problem(status: number, title: string, errors?: Record<string, string[]>): ProblemDetails {
  return { type: "about:blank", title, status, ...(errors ? { errors } : {}) };
}

async function route(req: IncomingMessage, res: ServerResponse, deps: HttpDeps): Promise<void> {
  const url = new URL(req.url ?? "/", "http://localhost");
  if (req.method === "GET" && url.pathname === "/health") return send(res, 200, { status: "up" });

  if (req.method === "POST" && url.pathname === "/orders") {
    const parsed = PlaceOrderRequest.safeParse(await readJson(req));
    if (!parsed.success) {
      const fieldErrors = z.flattenError(parsed.error).fieldErrors as Record<string, string[]>;
      throw new HttpError(400, "validation failed", fieldErrors);
    }
    const result = await deps.placeOrder(parsed.data);
    if (!result.ok) throw new HttpError(422, `unknown sku ${result.error.sku}`);
    res.setHeader("location", `/orders/${result.value.id}`);
    return send(res, 201, toResponse(result.value));
  }

  const m = /^\/orders\/([^/]+)$/.exec(url.pathname);
  if (req.method === "GET" && m) {
    let id;
    try { id = toOrderId(decodeURIComponent(m[1]!)); } catch { throw new HttpError(404, "order not found"); }
    const order = await deps.orders.byId(id);
    if (!order) throw new HttpError(404, "order not found");
    return send(res, 200, toResponse(order));
  }

  throw new HttpError(404, "no such route");
}

export function createApp(deps: HttpDeps): Server {
  return createServer((req, res) => {
    const requestId = typeof req.headers["x-request-id"] === "string" ? req.headers["x-request-id"] : randomUUID();
    void requestContext.run({ requestId }, async () => {
      const started = performance.now();
      try {
        await withTimeout(() => route(req, res, deps), deps.requestTimeoutMs);
      } catch (e) {
        if (e instanceof HttpError) send(res, e.status, problem(e.status, e.message, e.errors), "application/problem+json");
        else if (e instanceof TimeoutError) send(res, 503, problem(503, "request timed out"), "application/problem+json");
        else {
          // A bug or an infrastructure failure: log everything, tell the client nothing internal.
          deps.log({ level: "error", requestId, msg: "unhandled error", err: e instanceof Error ? e.stack : String(e) });
          send(res, 500, problem(500, "internal error"), "application/problem+json");
        }
      } finally {
        deps.log({ level: "info", requestId, method: req.method, path: req.url, status: res.statusCode, ms: Math.round(performance.now() - started) });
      }
    });
  });
}
