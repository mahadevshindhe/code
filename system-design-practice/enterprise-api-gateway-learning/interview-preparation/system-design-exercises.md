# System Design Exercises

Six exercises of 45 minutes. Suggested division: 5 min requirements, 5 min estimate, 15 min architecture, 15 min depth, 5 min risks.

```mermaid
flowchart LR
  A["Requirements"] --> B["Estimate"] --> C["Architecture"] --> D["Depth: failures and data"] --> E["Trade-offs and risks"]
```

## 1. Distributed rate limiter

**Task**: 50,000 requests/s, 2 million API keys, 20 gateway instances, at most 2 ms additional latency at p99.

- Estimate memory: two values per active key, about 200 bytes with overhead, gives roughly 400 MB if all keys are active.
- Discuss: atomicity, distribution across shards, hot keys, clock source, failure mode.
- **Extension**: one customer makes up 40% of the traffic. How do you prevent a hot shard?

## 2. API gateway for 200 teams

**Task**: self-service routes, uniform security, 1,500 routes, 99.99% availability.

- Discuss: configuration pipeline, validation, staged distribution, ownership, separation by traffic class.
- **Extension**: a team needs a custom plugin. Who reviews it, and how do you isolate it?

## 3. Payment API

**Task**: 500 payments/s, no duplicate charges, provider sometimes answers only after 30 s.

- Discuss: idempotency, state model, reconciliation, timeout budget, 202 with status query or webhook.
- **Extension**: a second provider is to be used as a fallback. When is switching dangerous?

## 4. Sale start in e-commerce

**Task**: 100,000 users at 10:00, 5,000 items, checkout must not fail.

- Discuss: CDN, waiting room, priority classes, reservation of stock, prior scaling.
- **Extension**: bots buy everything. Which signals and limits help without excluding real customers?

## 5. Multi-tenant SaaS API

**Task**: 5,000 tenants, three plans, EU data must remain in the EU.

- Discuss: determining the tenant from the token, regional routing, quotas, isolation of large tenants.
- **Extension**: a tenant moves from the US to the EU. What happens to data, URLs and tokens?

## 6. Gateway migration

**Task**: replace a commercial gateway with 400 routes and 80 partners within nine months, without downtime.

- Discuss: inventory, contract tests, parallel operation, migration of credentials, order of routes, way back.
- **Extension**: 30 partners cannot change their API keys. Hashes of the old keys are available. What do you do?

## Self-assessment

| Criterion | Weak | Strong |
|---|---|---|
| Requirements | Starts drawing immediately | Asks about consumers, load and failure tolerance |
| Estimate | None | Numbers lead to a decision |
| Failures | "We scale" | Behaviour stated for each dependency |
| Trade-offs | One solution without alternatives | Names the price and the time for a different choice |
| Communication | Lists products | Explains reasons |
