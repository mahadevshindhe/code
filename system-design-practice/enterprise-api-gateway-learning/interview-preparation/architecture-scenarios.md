# Architecture Scenarios

Eight situations for discussion. First write your own answer in ten minutes, then compare. There are other good solutions; the reasoning counts.

## 1. Latency without CPU load

**Situation**: gateway p95 rises from 60 ms to 2 s. CPU is at 25%. All routes are affected.

- **Clarify**: did one upstream slow down first? How large is the connection-pool queue?
- **Likely cause**: a slow service occupies shared connections and memory.
- **Immediate**: limit or switch off the affected route.
- **Permanent**: timeout, bulkhead per route, alert on pool saturation.
- **Weak answer**: more gateway instances.

## 2. Duplicate payments

**Situation**: customers are charged twice, always after a 504.

- **Clarify**: who repeats the call: client, gateway or service?
- **Cause**: automatic retry of a non-idempotent request with an unknown result.
- **Solution**: no POST retry at the gateway, idempotency key in the payment database, status `PENDING` with reconciliation.
- **Weak answer**: increase the timeout.

## 3. A partner overloads the platform

**Situation**: a partner sends ten times the agreed load. The app becomes slow.

- **Immediate**: quota for this partner, contact the partner.
- **Permanent**: quota by contract, separate gateway or reserved capacity, `Retry-After`, metrics by consumer.
- **Discussion**: legally and commercially, may the partner be throttled?

## 4. Gateway change causes an outage

**Situation**: a faulty route was active on all six instances within seconds.

- **Insight**: redundancy does not protect against shared configuration.
- **Solution**: validation, test of public URLs, staged rollout with automatic return.
- **Discussion**: how fast must an emergency change be?

## 5. Access to other customers' data

**Situation**: by changing the ID, a customer sees another customer's invoice. The gateway validates tokens correctly.

- **Immediate**: switch off or correct the endpoint, evaluate access logs, involve data protection.
- **Cause**: missing ownership check in the service.
- **Permanent**: check in the query, test with two users for each endpoint.
- **Weak answer**: a rule in the gateway or random IDs alone.

## 6. Eleven teams wait for the gateway team

**Situation**: a route change takes two weeks.

- **Cause**: manual review and central ownership.
- **Solution**: teams own route files; CI checks mandatory rules; the platform team maintains templates and handles exceptions.
- **Metric**: time from pull request to production.

## 7. Replace a monolith

**Situation**: a 15-year-old order system is to be replaced without interruption.

- **Approach**: gateway in front of it, contract tests, first a read function with low risk, mirror traffic, then percentages.
- **Hard part**: data ownership and synchronisation, not routing.
- **End condition**: a date and a metric for remaining old traffic.

## 8. OSS or commercial?

**Situation**: management wants "a free gateway". OIDC, a developer portal and 24/7 support are required.

- **Clarify**: which features are truly mandatory? What does internal operation cost?
- **Approach**: compare total cost over three years, including staff, updates and on-call duty.
- **Possible results**: APISIX plus own portal, commercial product, or managed gateway.
- **Weak answer**: compare license cost only.
