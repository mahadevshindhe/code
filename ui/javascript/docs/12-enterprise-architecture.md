# 12 — Enterprise JavaScript architecture

## Suggested service structure

```text
src/
  domain/          entities, value objects, domain rules
  application/     use cases, ports, orchestration
  infrastructure/  database, messaging, external APIs
  interfaces/      HTTP routes, controllers, schemas
  config/          environment parsing and configuration
```

## Architecture mapping

| Java enterprise concept | JavaScript/Node equivalent or consideration |
|---|---|
| JVM | Runtime + JS engine (e.g. Node.js + V8) |
| Maven/Gradle | npm/pnpm/yarn + package manifest/lockfile |
| Spring MVC | Express/Fastify/NestJS or built-in HTTP |
| CompletableFuture | Promise / async-await |
| ExecutorService | Worker threads or job queue; not a direct equivalent |
| Bean/DI container | Framework DI or explicit composition |
| JUnit | node:test, Jest, Vitest |
| JAR/WAR | npm package, container image, deployment artifact |
| JFR/Micrometer | Node profiling + metrics/tracing libraries |

## Design principles

- Prefer modular monolith first unless independent scaling/ownership justifies services.
- Keep domain logic runtime-agnostic.
- Define ports for persistence, messaging, and external APIs.
- Apply bounded concurrency and downstream protection.
- Use idempotency for retried commands.
- Use outbox/inbox patterns when database updates and message publication must be coordinated.
- Treat event-loop saturation as a capacity and reliability risk.
- Make shutdown, readiness, and deployment rollback explicit.
