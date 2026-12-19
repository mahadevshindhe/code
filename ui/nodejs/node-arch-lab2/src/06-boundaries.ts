// Module 6: Boundaries & governance. JVM map: Zod ~ Jackson + Bean Validation in one step. Types are erased
// at runtime (like generics, but ALL of them), so `as Order` is an unchecked cast that never throws.
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { z } from 'zod';

// 1. The lie: this compiles, and nothing fails until much later
type Order = { id: string; totalCents: number };
const wire = '{"id":"o-1","totalCents":"1999"}'; // upstream changed a number to a string
const cast = JSON.parse(wire) as Order;
console.log(`1. unchecked cast: totalCents + 100 = ${cast.totalCents + 100}`);
assert.equal(cast.totalCents + 100, '1999100');

// 2. The schema is the source of truth; derive the type from it with z.infer<typeof OrderSchema>
const OrderSchema = z.object({ id: z.string().min(1), totalCents: z.number().int().nonnegative() });
const checked = OrderSchema.safeParse(JSON.parse(wire));
assert.equal(checked.success, false);
console.log(`2. schema: rejected at the boundary: ${checked.error!.issues.map((i) => i.message).join('; ')}`);

// 3. Inbound: be strict, so mass assignment is an error. Upstream responses: strip unknown keys, so a
// new field in the Spring service does not break us.
const CreateUser = z.strictObject({ email: z.email(), name: z.string().min(1).max(100) });
assert.throws(() => CreateUser.parse({ email: 'a@example.com', name: 'A', role: 'admin' }), z.ZodError);
assert.deepEqual(OrderSchema.parse({ id: 'o-1', totalCents: 5, addedLater: true }), { id: 'o-1', totalCents: 5 });
console.log('3. inbound role=admin rejected; new upstream field ignored');

// 4. Config: @ConfigurationProperties + @Validated. Fail at startup, not on the first request.
const Env = z.object({
  PORT: z.coerce.number().int().min(1).max(65535).default(3000),
  DATABASE_URL: z.url(),
  FEATURE_X: z.stringbool().default(false), // z.coerce.boolean() would turn the string "false" into true
});
assert.deepEqual(Env.parse({ DATABASE_URL: 'postgres://db/app', FEATURE_X: 'false' }), {
  PORT: 3000,
  DATABASE_URL: 'postgres://db/app',
  FEATURE_X: false,
});
const badEnv = Env.safeParse({ PORT: 'abc' });
assert.deepEqual(badEnv.error?.issues.map((i) => i.path[0]), ['PORT', 'DATABASE_URL']);
console.log('4. config: all bad variables reported at once, before the server listens');

// 5. ESM/CJS: a dual package can load twice ~ the same class in two classloaders
const viaRequire = createRequire(import.meta.url)('zod') as typeof import('zod');
console.log(`5. zod loaded via import and require: same class=${viaRequire.ZodError === z.ZodError}`);
