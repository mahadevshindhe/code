# 09 — Testing and quality

Use the built-in Node test runner (`node:test`) for lightweight tests. Jest and Vitest are popular alternatives with richer ecosystems.

Test layers:
1. Unit tests for pure domain logic.
2. Integration tests for databases, queues, and HTTP adapters.
3. Contract tests for service boundaries.
4. End-to-end tests for critical user journeys.

Use dependency injection through function parameters or module boundaries to replace external systems in tests. Avoid excessive mocking of internal implementation details.

Quality gates: formatting, linting, type checking (if TypeScript), tests, dependency audit, build, and security scans.
