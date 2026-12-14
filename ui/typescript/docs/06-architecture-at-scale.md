# Level 6 – Architecture at scale

Topics 43–50. Goal: make and defend the organization-level decisions: migration, boundaries, security, performance, governance, and when TypeScript is the right choice at all.

---

## 43. Migrating JavaScript to TypeScript

**Concept.** Migrate incrementally. TypeScript can check JavaScript files (`allowJs`, `checkJs`, JSDoc types), so the codebase compiles at every step.

**Plan.**
1. Add `tsconfig.json` with `allowJs: true`, `checkJs: false`, `strict: true`. Get the build and CI green.
2. Convert leaf modules first (utilities, domain), then work inward toward entry points. Rename `.js` → `.ts` one file per commit.
3. Type the boundaries early: API DTOs, config, DB rows (topic 22). That is where most bugs are.
4. Allow temporary escapes, but track them: count `any`, `@ts-expect-error` and `as` in CI and make the number only go down.
5. Turn on `checkJs` for the remaining JavaScript, then remove `allowJs`.

**Architect's view.** Strict from day one, with escapes counted, beats "loose now, strict later". Later rarely comes, and turning on `strict` across a big codebase at once produces thousands of errors.

**Pitfalls.** Mass auto-conversion tools that add `any` everywhere give you TypeScript files with JavaScript safety.

---

## 44. Module boundaries and dependency rules

**Concept.** Types do not stop one module from importing another's internals. Enforce boundaries with:
- package.json `exports` (only exported entry points can be imported from a package),
- project references (topic 32),
- lint rules: `eslint-plugin-boundaries`, `import/no-restricted-paths`, or `dependency-cruiser`; Nx has module-boundary tags.

**Example (dependency-cruiser rule).**
```js
// .dependency-cruiser.cjs
module.exports = { forbidden: [
  { name: "domain-is-pure", severity: "error",
    from: { path: "^src/domain" },
    to:   { path: "^(src/(adapters|http)|node_modules/(pg|express|fastify))" } },
  { name: "no-cycles", severity: "error", from: {}, to: { circular: true } },
]};
```

**Architect's view.** The rule set mirrors ArchUnit tests in Java: domain depends on nothing, application depends on domain, adapters depend on both, and only `main` wires them. Run it in CI.

**Pitfalls.** Barrel files (`index.ts` re-exporting everything) hide the dependency graph, create cycles, and slow bundlers and test runners. Prefer explicit entry points.

---

## 45. Security in TypeScript systems

**Concept.** Types prevent none of the classic web vulnerabilities by themselves. The Node/TypeScript-specific risks:

| Risk | Mitigation |
|---|---|
| Unvalidated input typed by `as` | runtime schema at every boundary (topic 22) |
| Prototype pollution (`obj[userKey] = v`, deep merge of user JSON) | validate keys, use `Map` or `Object.create(null)`, schema-strip unknown keys |
| Injection (SQL, shell, template) | parameterized queries / query builders (Kysely, Drizzle, Prisma); never build commands from strings |
| Supply chain (npm) | lockfile, `npm ci`, pin + review updates (Renovate), `npm audit`/OSV, provenance, block install scripts where possible |
| Secrets in the bundle | only `PUBLIC_`/`VITE_`-prefixed env vars reach browser code; review what the bundler inlines |
| ReDoS | avoid nested quantifiers on user input; set input length limits |

**Example.**
```ts
// prototype pollution: a user-controlled key on a plain object
const settings: Record<string, unknown> = {};
const key = "__proto__";                    // from a request body
// settings[key] = { isAdmin: true };       // pollutes Object.prototype in naive merge code
const safe = new Map<string, unknown>();    // Map keys cannot touch prototypes
safe.set(key, { isAdmin: true });
```

**Architect's view.** The npm dependency graph is the largest attack surface of a TypeScript system; a typical service pulls in hundreds of transitive packages. Treat dependency intake as a governed process, use Node's permission model (`--permission`) for untrusted scripts, and keep the dependency count low.

**Pitfalls.** Trusting `@types/*` packages as if they describe runtime behaviour. They are written separately from the library and can be wrong.

---

## 46. Performance of TypeScript at runtime

**Concept.** TypeScript does not change runtime performance: V8 runs the erased JavaScript. What matters:
- **Object shapes**: V8 optimizes objects that keep the same "hidden class". Initialise all fields in the same order; avoid `delete` on hot objects.
- **Allocation and GC**: large heaps mean long GC pauses; stream big payloads instead of buffering them.
- **JSON**: `JSON.parse`/`stringify` of large payloads is synchronous and blocks the event loop (topic 36).
- **`number` vs `bigint`**: `bigint` arithmetic is much slower; use it for money correctness, not in tight numeric loops.

**Example.**
```bash
node --cpu-prof src/main.ts              # writes a .cpuprofile you can open in Chrome DevTools
node --heapsnapshot-signal=SIGUSR2 src/main.ts
```

**Architect's view.** For most services, latency comes from I/O and data access, not from JavaScript execution. Profile before optimizing. Scale horizontally with stateless processes; use worker threads or a service in another language (Go, Rust, Java) for sustained CPU-heavy work.

**Pitfalls.** Memory leaks from module-level caches, listeners added per request, and closures held by timers. Watch heap growth over hours in a soak test.

---

## 47. TypeScript across the stack

**Concept.** One language for browser, server, edge functions and infrastructure code (AWS CDK, Pulumi) lets you share contracts, validation and domain logic. Frontend frameworks (React, Angular, Vue, Svelte) are all TypeScript-first.

**Example (shared validation, typed React props).**
```tsx
import { PlaceOrderRequest } from "@acme/contracts";   // the same schema the API uses

type Props = { initial: PlaceOrderRequest; onSubmit: (req: PlaceOrderRequest) => Promise<void> };
export function OrderForm({ initial, onSubmit }: Props) { /* ... */ }
```

**Architect's view.** Share **contracts and validation**, not domain internals or server-only code. Keep the shared package free of Node-only APIs so it runs in the browser too. Full-stack frameworks (Next.js, Remix/React Router, Nuxt, SvelteKit) blur the client/server line; review what crosses it, since server code can leak into client bundles.

**Pitfalls.** A shared package that grows into a "commons" monolith every service depends on. Version and scope it like any public API.

---

## 48. Governance and upgrade policy

**Concept.** At organization scale, consistency is worth more than any individual choice. Standardise:

| Area | Standard |
|---|---|
| Compiler | shared base `tsconfig` package; strict flags mandatory |
| Lint/format | shared `typescript-eslint` + formatter config package |
| Runtime | one Node LTS line; upgrade within 6 months of the next LTS |
| Libraries | one validator, one HTTP framework, one logger, one test runner |
| Contracts | OpenAPI/AsyncAPI in a registry, generated clients |
| Escapes | budgets for `any`/`as`/`@ts-expect-error`, tracked in CI |
| Decisions | ADRs for every item above |

**Architect's view.** **TypeScript does not follow semver.** Minor versions (5.4 → 5.5) can add errors. Pin the exact version, upgrade deliberately, and fix new errors in the same PR. For **6 → 7**: first make the code compile on 6.0 with no deprecation warnings (`ignoreDeprecations` off), then switch the compiler; check your linters, codegen and framework tooling for TS 7 support.

**Pitfalls.** Letting each team pick its own validator, logger and framework. Five stacks multiply the cost of security patches and moving engineers between teams.

---

## 49. When to choose TypeScript (vs Java, Kotlin, Go)

**Concept.** A decision guide, not a ranking:

| Choose TypeScript/Node when | Prefer Java/Kotlin when | Prefer Go/Rust when |
|---|---|---|
| I/O-bound APIs, BFFs, GraphQL gateways | complex transactional domains with heavy JPA/Spring ecosystem use | CPU-bound or latency-critical services |
| one team owns frontend + backend | large teams with mature JVM tooling and ops | small static binaries, low memory per instance |
| fast iteration, serverless and edge functions | long-running services needing mature profiling and threads | infrastructure tooling, proxies |
| sharing contracts and validation with a TS frontend | strong need for multithreaded CPU work in-process | |

**Architect's view.** Polyglot is fine when contracts are language-neutral (OpenAPI, AsyncAPI, Protobuf). The real cost is operations: each runtime needs its own build images, observability setup, security scanning and on-call knowledge. Two runtimes is common; four is usually too many.

**Pitfalls.** Choosing Node for a CPU-heavy service because the frontend team knows TypeScript, then fighting the event loop (topic 36).

---

## 50. Reference architecture: a TypeScript service

**Concept.** Everything in this track, assembled:

```
 ┌──────────────────────────── service ─────────────────────────────┐
 │ main.ts         composition root: loadConfig() → build adapters  │
 │                 → build use cases → start HTTP server            │
 │ http/           routes: parse(unknown → DTO) → use case → map    │
 │                 Result/errors → status codes (one error mapper)  │
 │ application/    use cases: makePlaceOrder({ orders, clock })     │
 │ domain/         pure types + functions: Order union, Money,      │
 │                 branded IDs, state transitions. No I/O imports.  │
 │ adapters/       Postgres repo, payment client (timeouts, retry), │
 │                 message publisher; each implements a port        │
 │ contracts/      Zod/OpenAPI schemas shared with clients          │
 └──────────────────────────────────────────────────────────────────┘
 Cross-cutting: AsyncLocalStorage request context · pino logs · OpenTelemetry
 CI: tsc --noEmit · eslint (type-aware) · dependency rules · tests · type tests
     · npm audit · build · container image
```

**Architect's view.** The structure is the same hexagonal shape as a well-built Spring Boot service; what changes is the mechanics: factories instead of a DI container, discriminated unions instead of class hierarchies, runtime schemas instead of bean validation, and one event-loop thread instead of a thread pool. Lab 06 builds a small version of exactly this.

**Pitfalls.** Copying Java patterns one-to-one: abstract base classes, getters/setters everywhere, and interfaces with one implementation "for testability". In TypeScript, structural typing already makes any object with the right shape a test double.
