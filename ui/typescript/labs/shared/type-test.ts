// Compile-time assertions (docs topic 34). They cost nothing at runtime; `tsc` fails if one is false.
export type Equal<A, B> = (<T>() => T extends A ? 1 : 2) extends (<T>() => T extends B ? 1 : 2) ? true : false;
export type Expect<T extends true> = T;
