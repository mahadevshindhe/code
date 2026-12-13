# 08 — Node.js backend

Node.js runs JavaScript outside the browser and provides filesystem, networking, process, streams, and server APIs.

## Core modules

`node:fs`, `node:path`, `node:http`, `node:crypto`, `node:stream`, `node:events`, `node:process`.

## Streams

Streams process data incrementally and support backpressure. Prefer streams for large files and network payloads instead of loading everything into memory.

## CPU vs I/O

Node is effective for I/O-heavy workloads. CPU-heavy work can block the event loop; move it to worker threads, separate services, or job workers as appropriate.

## Service design

Separate transport, application/use-case, domain, and infrastructure concerns. Validate requests, centralize error mapping, use structured logs, graceful shutdown, and health/readiness endpoints.
