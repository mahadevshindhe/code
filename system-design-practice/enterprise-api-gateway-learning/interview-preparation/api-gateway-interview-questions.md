# API Gateway Interview Questions

Forty questions with the core of a strong answer. Practise explaining the **reason** and the **trade-off**. Each concept document contains further questions on its topic.

## Fundamentals

1. **What is an API gateway?** A policy enforcement point for external API traffic: routing, identity, quotas, telemetry. No business logic.
2. **Gateway, reverse proxy or load balancer?** The load balancer selects an instance, the proxy forwards by HTTP attributes, the gateway additionally knows API consumers and their policy.
3. **When is a gateway unnecessary?** One application with one frontend, purely internal traffic with a mesh, or a managed load balancer that already covers the need.
4. **What does a gateway cost?** Latency, operation, a shared failure domain and possibly an organisational bottleneck.
5. **What is a BFF?** An API component for one client type, owned by its team. It aggregates; the edge gateway does not.
6. **Data plane and control plane?** One processes requests, the other distributes configuration. The first must work without the second.
7. **How do you recognise a gateway monolith?** Business terms in filters, database access, and a release queue of many teams.
8. **Gateway or service mesh?** Consumers and quotas externally, workload identity and telemetry internally. They complement each other.

## Spring Cloud Gateway

9. **How does it process a request?** Handler mapping finds a route, filters run before and after the Netty call, everything non-blocking.
10. **What happens with a blocking call in a filter?** It stops an event-loop thread and slows unrelated requests. Use reactive clients or a separate scheduler.
11. **How is the matching route determined?** By `order`; the first complete match wins.
12. **Global filter or gateway filter?** One applies to all routes, the other to configured routes. They are sorted together by order.
13. **Retry outside or inside the circuit breaker?** Inside, so that the breaker sees the final result and stops retries when open. Then its time limit must cover all attempts.
14. **Why is MDC empty?** Thread changes; activate Reactor context propagation.
15. **WebFlux or WebMVC variant?** WebFlux for many concurrent, long-lived connections and reactive knowledge; WebMVC with virtual threads for simpler blocking code.

## Security

16. **Where do you authenticate?** At gateway and service. Objects are authorised only in the service.
17. **What must be checked in a JWT?** Algorithm, signature, issuer, audience, expiry and not-before.
18. **How is a JWT revoked?** Short lifetime, block list in an emergency, or introspection for critical operations.
19. **Why PKCE?** It binds the authorisation code to the client that requested it.
20. **401 or 403?** Not or incorrectly authenticated, versus authenticated without permission.
21. **What happens if the identity provider fails?** Existing tokens work with cached keys; logins fail.
22. **What does a gateway not protect against?** Broken object-level authorisation and abuse of legitimate business flows.
23. **How do you secure the Admin API?** Private network, strong authentication, changes only through the pipeline.

## Traffic and resilience

24. **Which algorithm for rate limiting?** Token bucket: a defined rate with controlled bursts and little state.
25. **Why Redis?** Shared atomic counter across instances. Unnecessary with one instance or rough limits.
26. **What if Redis fails?** Define it for each endpoint: open for ordinary traffic, closed for abuse-critical operations.
27. **429 or 503?** The client exceeded its quota, versus the system is overloaded.
28. **Which requests may be retried?** Idempotent ones, or those with an idempotency key, with backoff, jitter and a budget.
29. **How do you choose timeouts?** From measured p99.9 values, decreasing from the outside to the inside.
30. **Bulkhead or circuit breaker?** One limits concurrent use, the other stops calls after detected errors. Use both.
31. **Canary or blue-green?** Gradual exposure with evidence, versus a fast complete switch with double capacity.
32. **How do you version APIs?** Additively for as long as possible; URI major version for external consumers, with announced retirement.

## Operation and architecture

33. **How do you make a gateway highly available?** Stateless, active-active across zones, staged configuration, defined dependency failures.
34. **Liveness or readiness?** Restart versus receive traffic. Liveness must not check dependencies.
35. **What do you measure?** Rate, errors, duration per route, plus pool saturation and limiter and breaker decisions.
36. **Why not average percentiles?** They are not additive; aggregate histogram buckets.
37. **How do you find the slow service?** By a trace, starting from the affected route.
38. **How do you choose a product?** Knock-out criteria, weighted criteria, prototype, ADR. Check OSS and commercial features separately.
39. **How do you migrate between gateways?** External contract tests, parallel operation, route by route, with weights and fallback.
40. **Which question do you ask first in a design?** Who are the consumers, and what must be uniform for all of them?
