// The public API: only what is re-exported here is reachable through package.json "exports".
export { type Currency, type Money, money, add, format } from "./money.ts";
