export type Currency = "EUR" | "USD" | "INR";
export interface Money { readonly amountMinor: bigint; readonly currency: Currency }

export function money(amountMinor: bigint, currency: Currency): Money {
  return { amountMinor, currency };
}

export function add(a: Money, b: Money): Money {
  if (a.currency !== b.currency) throw new RangeError(`currency mismatch: ${a.currency} + ${b.currency}`);
  return money(a.amountMinor + b.amountMinor, a.currency);
}

export function format(m: Money): string {
  const sign = m.amountMinor < 0n ? "-" : "";
  const abs = m.amountMinor < 0n ? -m.amountMinor : m.amountMinor;
  return `${sign}${abs / 100n}.${(abs % 100n).toString().padStart(2, "0")} ${m.currency}`;
}
