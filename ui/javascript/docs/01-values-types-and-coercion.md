# 01 — Values, types, and coercion

## Primitive values

`string`, `number`, `bigint`, `boolean`, `undefined`, `symbol`, and `null`.

Objects, arrays, functions, dates, maps, and sets are reference values.

Java comparison: Java has primitive types and references with a static declared type. JavaScript values carry runtime types and variables can be rebound to different types.

## Important edge cases

```js
typeof undefined;       // "undefined"
typeof null;            // "object" (historic language quirk)
Number.isNaN(NaN);      // true
0 === -0;               // true
Object.is(NaN, NaN);    // true
Boolean("");            // false
Boolean("false");       // true: non-empty string
```

Falsy values: `false`, `0`, `-0`, `0n`, `""`, `null`, `undefined`, `NaN`.

## Equality

Prefer strict equality (`===`, `!==`). `==` performs coercion and is usually avoided in application code.

## Conversion

Use explicit conversions at boundaries: `Number(input)`, `String(value)`, `Boolean(value)`. Validate results; `Number("abc")` returns `NaN`.

## Nullish coalescing

`x ?? fallback` uses the fallback only for `null` or `undefined`; `x || fallback` also replaces `0`, `false`, and empty strings.

## Number precision

JavaScript `number` uses IEEE-754 binary floating point. Do not use it naively for exact monetary arithmetic. Use integer minor units (paise/cents) or a decimal library with explicit rounding rules.
