// The published API contract (docs topic 40): DTO schemas, not domain types.
// A client package would import this file; z.toJSONSchema() turns it into JSON Schema for OpenAPI.
import { z } from "zod";
import { PlaceOrderDto } from "../../lab-03-domain-modelling/domain.ts";

export const PlaceOrderRequest = PlaceOrderDto;
export type PlaceOrderRequest = z.infer<typeof PlaceOrderRequest>;

export const OrderResponse = z.object({
  id: z.string(),
  status: z.enum(["draft", "placed", "paid", "cancelled"]),
  customerId: z.string(),
  lines: z.array(z.object({ sku: z.string(), quantity: z.number(), unitPriceMinor: z.string(), currency: z.string() })),
  totalMinor: z.string(),               // bigint travels as a string: JSON has no 64-bit integers
  currency: z.string(),
});
export type OrderResponse = z.infer<typeof OrderResponse>;

export const ProblemDetails = z.object({
  type: z.string(),
  title: z.string(),
  status: z.number(),
  detail: z.string().optional(),
  errors: z.record(z.string(), z.array(z.string())).optional(),
});
export type ProblemDetails = z.infer<typeof ProblemDetails>;
