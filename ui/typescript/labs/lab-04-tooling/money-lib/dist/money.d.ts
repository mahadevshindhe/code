export type Currency = "EUR" | "USD" | "INR";
export interface Money {
    readonly amountMinor: bigint;
    readonly currency: Currency;
}
export declare function money(amountMinor: bigint, currency: Currency): Money;
export declare function add(a: Money, b: Money): Money;
export declare function format(m: Money): string;
//# sourceMappingURL=money.d.ts.map