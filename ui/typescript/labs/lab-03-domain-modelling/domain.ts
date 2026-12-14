import { z } from "zod";

// 3.2 Brands (topic 20) ---------------------------------------------------------------
declare const brand: unique symbol;
export type Brand<T, B extends string> = T & { readonly [brand]: B };

export type OrderId = Brand<string, "OrderId">;
export type CustomerId = Brand<string, "CustomerId">;
export type Sku = Brand<string, "Sku">;
export type Email = Brand<string, "Email">;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export function toOrderId(raw: string): OrderId {
  if (!UUID.test(raw)) throw new TypeError(`invalid order id: ${raw}`);
  return raw as OrderId;
}
export function toCustomerId(raw: string): CustomerId {
  if (!UUID.test(raw)) throw new TypeError(`invalid customer id: ${raw}`);
  return raw as CustomerId;
}
export const SKU_PATTERN = /^[A-Z]{3}-\d{3}$/;
export function toSku(raw: string): Sku {
  if (!SKU_PATTERN.test(raw)) throw new TypeError(`invalid sku: ${raw}`);
  return raw as Sku;
}
export function toEmail(raw: string): Email {
  const v = raw.trim().toLowerCase();
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(v)) throw new TypeError(`invalid email: ${raw}`);
  return v as Email;
}

// 3.3 Money -----------------------------------------------------------------------------
export type Currency = "EUR" | "USD" | "INR";
export interface Money { readonly amountMinor: bigint; readonly currency: Currency }

export const money = (amountMinor: bigint, currency: Currency): Money => ({ amountMinor, currency });
export function add(a: Money, b: Money): Money {
  if (a.currency !== b.currency) throw new RangeError(`currency mismatch: ${a.currency} + ${b.currency}`);
  return money(a.amountMinor + b.amountMinor, a.currency);
}
export function multiply(m: Money, qty: number): Money {
  if (!Number.isSafeInteger(qty) || qty < 0) throw new RangeError(`invalid quantity: ${qty}`);
  return money(m.amountMinor * BigInt(qty), m.currency);
}

// 3.1 / 3.7 Order states and transitions (topics 19, 24) -----------------------------------
export interface OrderLine { readonly sku: Sku; readonly quantity: number; readonly unitPrice: Money }
interface OrderBase { readonly id: OrderId; readonly customerId: CustomerId; readonly lines: readonly OrderLine[] }

export interface Draft extends OrderBase { readonly status: "draft" }
export interface Placed extends OrderBase { readonly status: "placed"; readonly placedAt: Date }
export interface Paid extends OrderBase { readonly status: "paid"; readonly placedAt: Date; readonly paymentRef: string }
export interface Cancelled extends OrderBase { readonly status: "cancelled"; readonly reason: string }
export type Order = Draft | Placed | Paid | Cancelled;

export function place(o: Draft, at: Date): Placed {
  if (o.lines.length === 0) throw new RangeError("cannot place an empty order");
  return { ...o, status: "placed", placedAt: at };
}
export const pay = (o: Placed, paymentRef: string): Paid => ({ ...o, status: "paid", paymentRef });
export const cancel = (o: Draft | Placed, reason: string): Cancelled =>
  ({ id: o.id, customerId: o.customerId, lines: o.lines, status: "cancelled", reason });

export function orderTotal(o: Order): Money {
  const [first, ...rest] = o.lines;
  if (!first) return money(0n, "EUR");
  return rest.reduce((sum, l) => add(sum, multiply(l.unitPrice, l.quantity)), multiply(first.unitPrice, first.quantity));
}

// 3.6 Immutability (topic 23) -----------------------------------------------------------------
export type DeepReadonly<T> = T extends (infer E)[] ? readonly DeepReadonly<E>[]
  : T extends object ? { readonly [K in keyof T]: DeepReadonly<T[K]> } : T;

export const addLine = (order: DeepReadonly<Draft>, line: OrderLine): Draft =>
  ({ ...order, lines: [...order.lines, line] }) as Draft;

// 3.4 Result (topic 21) --------------------------------------------------------------------------
export type Result<T, E> = { ok: true; value: T } | { ok: false; error: E };
export const ok = <T>(value: T): Result<T, never> => ({ ok: true, value });
export const err = <E>(error: E): Result<never, E> => ({ ok: false, error });

export type ReserveError = { code: "OUT_OF_STOCK"; sku: string } | { code: "UNKNOWN_SKU"; sku: string };

export function reserve(stock: Map<string, number>, sku: string, qty: number): Result<number, ReserveError> {
  const have = stock.get(sku);
  if (have === undefined) return err({ code: "UNKNOWN_SKU", sku });
  if (have < qty) return err({ code: "OUT_OF_STOCK", sku });
  stock.set(sku, have - qty);
  return ok(have - qty);
}

export function httpStatusOf(e: ReserveError): 404 | 409 {
  switch (e.code) {
    case "UNKNOWN_SKU": return 404;
    case "OUT_OF_STOCK": return 409;
    default: { const x: never = e; throw new Error(`unmapped ${JSON.stringify(x)}`); }
  }
}

// 3.5 Boundary schema (topic 22) ------------------------------------------------------------------
export const PlaceOrderDto = z.object({
  customerId: z.uuid(),
  lines: z.array(z.object({
    sku: z.string().regex(SKU_PATTERN),
    quantity: z.number().int().positive(),
  })).min(1).max(100),
});
export type PlaceOrderDto = z.infer<typeof PlaceOrderDto>;

// 3.8 Ports and a use case (topic 25) ---------------------------------------------------------------
export interface OrderRepository {
  save(o: Order): Promise<void>;
  byId(id: OrderId): Promise<Order | undefined>;
}
export interface Clock { now(): Date }
export interface PriceCatalog { priceOf(sku: Sku): Money | undefined }

export type PlaceOrderError = { code: "UNKNOWN_SKU"; sku: string };

export function makePlaceOrder(deps: { orders: OrderRepository; clock: Clock; prices: PriceCatalog; newId: () => string }) {
  return async function placeOrder(dto: PlaceOrderDto): Promise<Result<Placed, PlaceOrderError>> {
    const lines: OrderLine[] = [];
    for (const l of dto.lines) {
      const sku = toSku(l.sku);
      const unitPrice = deps.prices.priceOf(sku);
      if (!unitPrice) return err({ code: "UNKNOWN_SKU", sku });
      lines.push({ sku, quantity: l.quantity, unitPrice });
    }
    const draft: Draft = { status: "draft", id: toOrderId(deps.newId()), customerId: toCustomerId(dto.customerId), lines };
    const placed = place(draft, deps.clock.now());
    await deps.orders.save(placed);
    return ok(placed);
  };
}

// 3.9 Error chain (topic 26) ---------------------------------------------------------------------------
export class RepositoryError extends Error {
  override readonly name = "RepositoryError";
  constructor(message: string, options?: ErrorOptions) { super(message, options); }
}
