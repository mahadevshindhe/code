# Node.js for Spring Boot architects

One runnable, self-checking example per module. Each one asserts what it prints, so a wrong claim fails the run.

```sh
npm ci
npm run typecheck
npm test                     # all modules, one at a time because some measure timing
node src/01-runtime.ts       # or run one and read its output
```

Needs Node 24.2+, which runs TypeScript directly: no build step, no `ts-node`.

| File | JVM / Spring equivalent | What it proves |
|---|---|---|
| `01-runtime.ts` | Netty event loop, `Semaphore`, `StructuredTaskScope` | Bounded fan-out, cancelled siblings, libuv pool saturation, a stalled loop |
| `02-streams.ts` | Reactive Streams `request(n)` | `readFile` runs out of heap where `pipeline()` does not; a stalled client pauses the producer |
| `03-context.ts` | `ThreadLocal` / MDC, `TaskDecorator` | Correlation IDs without passing them; how context leaks between tenants; loop lag |
| `04-lifecycle.ts` | Actuator probes, `server.shutdown=graceful` | Idempotent POST, validation, draining on SIGTERM |
| `05-workers.ts` | Bounded `ThreadPoolExecutor` + `AbortPolicy` | CPU work off the loop, saturation, crash recovery, why pods must be stateless |
| `06-boundaries.ts` | Jackson + Bean Validation, `@ConfigurationProperties` | `as T` checks nothing; strict inbound, tolerant upstream; a package loaded twice |
| `07-bff.ts` | Spring Cloud Gateway | Aggregation with a degraded mode, 502/504 mapping, strangler rollout and rollback |

Shared code: `map-bounded.ts` (modules 1 and 7) and `server.ts` (module 4 and the Docker image).

## Supply chain and container (module 6)

| Maven / Gradle | Here |
|---|---|
| BOM, pinned versions | `package-lock.json`, installed with `npm ci`, which fails if it disagrees with `package.json` |
| Plugins running at build time | `ignore-scripts=true` in `.npmrc` blocks dependency install scripts |
| OWASP dependency-check | `npm audit --omit=dev` |
| Artifact signature checks | `npm audit signatures` |

```sh
docker build -t node-demo .
docker run --rm --read-only --cap-drop=ALL --security-opt=no-new-privileges -p 3000:3000 node-demo
```

The service listens on `/livez`, `/readyz` and `POST /payments`. The payment provider is a stub, and idempotency keys
live in process memory, so move them to a database or Redis before running more than one pod.
