# Node.js Architect Lab (Java/Spring Translation)

Hands-on reference service demonstrating how a Java Solution Architect translates
JVM patterns into production Node.js + TypeScript:

- **Request context**: `AsyncLocalStorage` (equivalent to `ThreadLocal` + MDC)
- **Bounded fan-out**: Semaphore/concurrency limiter + `AbortSignal.timeout`
- **Memory safety**: `stream.pipeline()` with backpressure
- **CPU isolation**: `Worker` threads for heavy compute
- **Lifecycle**: `SIGTERM` draining and `/healthz`

It uses only Node.js built-in modules at runtime. There is no database, no
authentication and no downstream service: order and payment data is simulated.

## Quick Start

Node.js 22 is the version the Dockerfile targets; the steps below were checked on 24.11.

```bash
npm ci
npm run build
npm start
```

The server listens on port 8080. In another terminal:

```bash
curl -i http://localhost:8080/healthz
```

Stop it with `Ctrl+C`, which drains in-flight requests first.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP listen port |

Other limits are constants in the source; see
[Limits](docs/ARCHITECTURE.md#limits).

## Scripts

| Command | What it does |
|---|---|
| `npm run build` | Compile `src/` to `dist/` |
| `npm start` | Run the compiled server with source maps |
| `npm run typecheck` | Type-check without writing files |
| `npm run dev` | Watch mode; **currently fails**, see [Known issues](#known-issues) |

There is no automated test suite. The Bruno collection doubles as a smoke test.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/healthz` | Event-loop delay and memory |
| `GET` | `/orders/{orderId}/summary` | Parallel order and payment lookup |
| `POST` | `/jobs/hash` | CPU-heavy job in a worker thread |
| `POST` | `/streams/normalize` | Normalize lines through a stream pipeline |

Full request, response and error details: [docs/API.md](docs/API.md).

## Bruno collection

In [Bruno](https://www.usebruno.com/), choose **Open Collection**, select the
`bruno/` folder, then select the **local** environment. To run it from the
command line with the server already running:

```bash
npm install -g @usebruno/cli
cd bruno
bru run --env local
```

To target another port, change `baseUrl` in `bruno/environments/local.bru`.

## Project layout

```text
src/server.ts    HTTP server, routing, error handling, shutdown
src/context.ts   Per-request trace context and JSON logging
src/limiter.ts   Concurrency limiter
src/worker.ts    Worker-thread hash job
src/streams.ts   Line-normalizing stream pipeline
bruno/           API collection
docs/            API reference and architecture
```

## Known issues

| Issue | Cause | Workaround |
|---|---|---|
| A request to `//` crashes the process | `new URL()` in `src/server.ts` runs outside the `try` block, so the error is an unhandled rejection | None; do not expose the service publicly |
| `npm run dev` fails with `ERR_MODULE_NOT_FOUND` | Type stripping does not map the `./context.js` imports to `.ts` files | `npm run build && npm start` |
| `docker build` fails at `npm ci --omit=dev` | The `node` user cannot write to the root-owned `/app` | Run without Docker |
| Malformed JSON returns `500` | Parse errors are not mapped to a client error | Send valid JSON |

## Further reading

- [API reference](docs/API.md)
- [Architecture](docs/ARCHITECTURE.md)
