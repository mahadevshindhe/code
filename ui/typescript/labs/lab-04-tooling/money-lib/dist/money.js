export function money(amountMinor, currency) {
    return { amountMinor, currency };
}
export function add(a, b) {
    if (a.currency !== b.currency)
        throw new RangeError(`currency mismatch: ${a.currency} + ${b.currency}`);
    return money(a.amountMinor + b.amountMinor, a.currency);
}
export function format(m) {
    const sign = m.amountMinor < 0n ? "-" : "";
    const abs = m.amountMinor < 0n ? -m.amountMinor : m.amountMinor;
    return `${sign}${abs / 100n}.${(abs % 100n).toString().padStart(2, "0")} ${m.currency}`;
}
//# sourceMappingURL=money.js.map