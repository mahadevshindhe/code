# 10 — Security, performance, observability

## Security baseline

- Validate and normalize untrusted input.
- Parameterize database queries.
- Encode output for its destination context.
- Prevent XSS, CSRF, SSRF, path traversal, and injection.
- Apply authentication and authorization at service boundaries.
- Use TLS, secure headers, least-privilege identities, and secret managers.
- Keep dependencies patched and scan the software supply chain.

## Performance

Understand event-loop delay, CPU profiles, heap snapshots, garbage collection, memory leaks, and payload size. Cache only with explicit freshness/invalidation semantics.

## Observability

Use structured logs, metrics, distributed traces, request/correlation IDs, and meaningful error taxonomies. Instrument outbound dependencies and async boundaries.
