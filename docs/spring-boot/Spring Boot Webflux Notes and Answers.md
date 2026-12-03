# Java Solution Architect Interview Questions: Spring Boot WebFlux

**Audience:** Senior Java Developers, Technical Leads, Solution
Architects\
**Focus:** Architecture, design trade-offs, implementation, operations,
security, testing, and production readiness\
**Baseline:** Java 21+ concepts with Spring Boot WebFlux and Project
Reactor. Verify exact framework and JDK compatibility against the
versions selected for a real project.

------------------------------------------------------------------------

## How to use this guide

-   **Foundation:** Explain the concept and its purpose.
-   **Implementation:** Describe how you would implement it in a Spring
    Boot service.
-   **Architecture:** Explain when you would choose it, its trade-offs,
    and alternatives.
-   **Production:** Discuss failure modes, observability, capacity, and
    operational controls.

For each topic, prepare a concise definition, a practical example, a
design decision, and at least one failure scenario.

## 1. Reactive programming fundamentals

1.  What is reactive programming, and what problems is it designed to
    solve?
2.  Explain the Reactive Streams specification and its four main
    interfaces: `Publisher`, `Subscriber`, `Subscription`, and
    `Processor`.
3.  What are the key differences between imperative, asynchronous,
    non-blocking, and reactive programming?
4.  What is the difference between concurrency and parallelism?
5.  What does non-blocking I/O mean? Does it mean that no thread ever
    blocks?
6.  What is event-driven programming, and how does it relate to reactive
    programming?
7.  Explain the end-to-end lifecycle of a WebFlux HTTP request.
8.  What is backpressure, and why is it important?
9.  What is demand in Reactive Streams? Explain `request(n)`.
10. What is the difference between push-based and pull-based data flow?
11. What are the benefits and costs of adopting a reactive programming
    model?
12. Which workloads are good candidates for WebFlux? Which are not?
13. How would you decide between Spring MVC and Spring WebFlux for a new
    service?
14. Can Spring MVC and WebFlux coexist in one organization or
    application? What should be considered?
15. What common misconceptions do teams have about reactive programming?

## 2. Project Reactor: Mono and Flux

1.  What are `Mono<T>` and `Flux<T>`?
2.  Compare `Mono.empty()`, `Mono.just(value)`, `Mono.error(error)`, and
    `Mono.never()`.
3.  How do you create a `Flux` from a collection, range, iterable, or
    another publisher?
4.  What is the difference between `map` and `flatMap`?
5.  Compare `flatMap`, `concatMap`, and `flatMapSequential`.
6.  When would you use `switchIfEmpty`?
7.  Explain `defaultIfEmpty` versus `switchIfEmpty`.
8.  What do `filter`, `handle`, `take`, `skip`, and `distinct` do?
9.  Explain `zip`, `merge`, `concat`, and `combineLatest`.
10. What is the difference between `then`, `thenReturn`, and `thenMany`?
11. How do `doOnNext`, `doOnSuccess`, `doOnError`, `doFinally`, and
    `doOnEach` differ?
12. Why should side effects generally not be used as a substitute for
    operators that transform a pipeline?
13. What does `defer` do, and when is it useful?
14. Compare `fromCallable`, `fromSupplier`, and `defer`.
15. What are cold and hot publishers? Give practical examples.
16. What are `share`, `publish`, `replay`, and `cache` used for?
17. What is operator fusion at a high level?
18. How do you handle a sequence that can emit zero, one, or many
    values?
19. How do you combine three independent asynchronous service calls?
20. How would you preserve ordering while processing a stream?
21. How do you avoid unbounded concurrency in `flatMap`?
22. What happens when a subscriber cancels its subscription?
23. How do errors propagate through a Reactor pipeline?
24. How would you write a reusable reactive service method without
    accidentally creating work before subscription?

## 3. Reactor operators and error handling

1.  Compare `onErrorReturn`, `onErrorResume`, `onErrorMap`, and
    `doOnError`.
2.  When is an error a terminal signal in a reactive stream?
3.  How would you recover from a downstream service timeout?
4.  How do you distinguish an empty result from an error?
5.  What is the difference between retrying and resubscribing?
6.  Explain `retry`, `retryWhen`, and bounded retry with backoff.
7.  Why can retrying a non-idempotent operation be dangerous?
8.  How do you prevent retry storms and cascading failures?
9.  How should errors be mapped to HTTP status codes in WebFlux?
10. What is the difference between local error handling and a global
    `WebExceptionHandler` or controller advice approach?
11. How would you attach correlation information to an error response?
12. How do you ensure resources are released when a pipeline completes,
    errors, or is cancelled?
13. What is the role of `doFinally`?
14. How would you handle partial success when several independent calls
    are combined?
15. How do you prevent sensitive data from leaking into logs or error
    payloads?

## 4. Spring WebFlux architecture

1.  What is Spring WebFlux, and how does it differ from Spring MVC?
2.  Explain the WebFlux request-processing architecture.
3.  What are the roles of `DispatcherHandler`, `HandlerMapping`,
    `HandlerAdapter`, and `HandlerResultHandler`?
4.  What is the role of Reactor Netty?
5.  Can WebFlux run on servlet containers? What changes when it does?
6.  Compare annotated controllers and functional endpoints.
7.  When would you choose `@RestController` over `RouterFunction`?
8.  What are `RouterFunction`, `RequestPredicate`, and
    `HandlerFunction`?
9.  How do you compose and nest functional routes?
10. How do you implement request validation in WebFlux?
11. How do you handle content negotiation and codecs?
12. What are `HttpMessageReader` and `HttpMessageWriter`?
13. How do you configure Jackson serialization for reactive endpoints?
14. What is the role of `WebFilter`?
15. Compare `WebFilter`, `HandlerFilterFunction`, `HandlerInterceptor`,
    and servlet filters.
16. How do you implement request/response logging without consuming a
    body?
17. How would you implement API versioning?
18. How do you configure CORS in WebFlux?
19. How do you serve static resources or files reactively?
20. What is the role of `WebClient` in a WebFlux application?

## 5. Netty, event loops, and threading model

1.  What is Reactor Netty?
2.  Explain the event-loop model.
3.  Why should event-loop threads not be blocked?
4.  What happens if a blocking database driver is called on an
    event-loop thread?
5.  How would you identify event-loop starvation?
6.  What is the difference between `Schedulers.parallel()`,
    `Schedulers.boundedElastic()`, and `Schedulers.single()`?
7.  When should you use `publishOn` versus `subscribeOn`?
8.  How do scheduler boundaries affect execution and context?
9.  Why is `boundedElastic` not a universal fix for blocking code?
10. How do you isolate unavoidable blocking operations?
11. How would you size event-loop and worker resources?
12. What are the risks of creating custom schedulers for every request?
13. How do you detect accidental blocking calls?
14. What is BlockHound, and how can it help during development and
    testing?
15. How would you troubleshoot high CPU, high latency, or thread
    saturation in a reactive service?

## 6. Backpressure, buffering, and streaming flow control

1.  Explain backpressure with a real-world example.
2.  How does Reactor implement demand management?
3.  What do `onBackpressureBuffer`, `onBackpressureDrop`,
    `onBackpressureLatest`, and `onBackpressureError` do?
4.  What are the risks of buffering without a bound?
5.  How do prefetch and concurrency settings affect throughput and
    memory?
6.  How do you handle a fast producer and a slow consumer?
7.  How do you design a streaming endpoint for clients with different
    consumption rates?
8.  What is the relationship between backpressure and TCP flow control?
9.  Does backpressure automatically solve every overload problem in a
    distributed system?
10. How would you load-shed requests when the service is at capacity?
11. How do you choose between buffering, dropping, rejecting, and
    slowing production?
12. What metrics would you monitor to detect backpressure-related
    issues?

## 7. Reactive REST APIs and streaming protocols

1.  How do you design a REST endpoint that returns
    `Mono<ResponseEntity<T>>`?
2.  When should a controller return `Flux<T>`?
3.  What is the difference between a JSON array response and streaming
    JSON?
4.  Explain Server-Sent Events (SSE). When would you use them?
5.  Compare SSE and WebSocket.
6.  When would you use WebSocket instead of REST?
7.  What are the trade-offs of long-lived connections?
8.  How do you implement heartbeats and connection timeouts?
9.  How do you handle client disconnects and cancellation?
10. How do you secure SSE and WebSocket connections?
11. How do you scale WebSocket connections across multiple instances?
12. How do you handle reconnects, missed events, and replay?
13. How would you implement a streaming AI response endpoint?
14. How do you support file upload and download without loading the
    entire file into memory?
15. How do you set response headers and status codes for streaming
    responses?

## 8. WebClient and service-to-service communication

1.  What is `WebClient`, and why is it suitable for reactive
    applications?
2.  Compare `WebClient` and `RestClient`/`RestTemplate`.
3.  How do you configure connection pooling?
4.  Explain connection timeout, response timeout, read timeout, and
    write timeout.
5.  How do you configure TLS, trust stores, and mutual TLS?
6.  How do you configure default headers, filters, and codecs?
7.  How do you propagate authentication tokens and correlation IDs?
8.  How do you handle 4xx and 5xx responses?
9.  Compare `retrieve()` and `exchangeToMono()` / `exchangeToFlux()`.
10. How do you consume a large response body safely?
11. How do you avoid leaking or failing to release response resources?
12. How do you implement retries and timeouts for outbound calls?
13. How do you apply circuit breakers and bulkheads to WebClient calls?
14. How do you prevent retrying non-retryable status codes?
15. How do you implement fan-out/fan-in calls to multiple downstream
    services?
16. How do you enforce an overall request deadline across multiple
    downstream calls?
17. How do you avoid cascading latency when one downstream service is
    slow?
18. How do you test WebClient integrations?
19. What is the difference between a connection pool limit and an
    application concurrency limit?
20. How would you handle DNS changes, connection resets, and stale
    pooled connections?

## 9. Reactive persistence and data access

1.  What does it mean for a database driver to be reactive?
2.  What is R2DBC?
3.  Compare JDBC/JPA and R2DBC.
4.  Can JPA be used safely in a WebFlux application?
5.  What happens if blocking JPA calls run on event-loop threads?
6.  How do you isolate a legacy blocking repository?
7.  What are the limitations and trade-offs of R2DBC compared with
    mature ORM stacks?
8.  How do you implement reactive CRUD operations?
9.  How do you implement pagination and sorting reactively?
10. How do you manage database connection pools?
11. How do you handle transaction boundaries in reactive code?
12. What is `TransactionalOperator`?
13. Why does reactive transaction management use Reactor Context rather
    than relying only on thread-local state?
14. How do you handle transaction rollback on an error signal?
15. What are the implications of a transaction spanning multiple
    asynchronous operations?
16. How do you implement optimistic locking?
17. How do you handle database timeouts and transient failures?
18. How do you prevent N+1 query patterns in reactive data access?
19. How would you implement reactive access to MongoDB?
20. How do you decide between R2DBC, reactive MongoDB, Redis, and a
    blocking data source?
21. What are the consistency implications of combining multiple data
    stores?
22. How would you design an outbox pattern when the database and message
    broker must stay consistent?

## 10. Reactive messaging and event-driven architecture

1.  How does reactive messaging differ from an HTTP request/response
    interaction?
2.  How do you integrate Kafka with a reactive Spring application?
3.  What is Reactor Kafka, and what should be checked before choosing
    it?
4.  Explain producer and consumer backpressure.
5.  How do you manage Kafka consumer offsets and acknowledgements?
6.  What delivery semantics do Kafka systems provide?
7.  Explain at-most-once, at-least-once, and effectively-once
    processing.
8.  How do you make message handlers idempotent?
9.  How do you handle duplicate messages?
10. How do you manage retries and dead-letter topics?
11. How do you preserve ordering per business key?
12. How do partitions affect parallelism and ordering?
13. How do you handle poison messages?
14. How do you coordinate database updates and event publication?
15. Explain the transactional outbox pattern.
16. When would you use Saga orchestration or choreography?
17. How do you handle eventual consistency across microservices?
18. How do you evolve event schemas safely?
19. How do you handle consumer lag and broker outages?
20. How do you trace a business transaction across HTTP and messaging
    boundaries?

## 11. Spring Security for WebFlux

1.  How does Spring Security differ between WebFlux and Spring MVC?
2.  What is `SecurityWebFilterChain`?
3.  Explain the reactive security filter chain.
4.  How do you configure endpoint authorization?
5.  How do you implement JWT resource-server security?
6.  How do you validate token signature, issuer, audience, and expiry?
7.  How do you map claims and scopes to authorities?
8.  How do you implement method-level security in reactive services?
9.  What is `ReactiveAuthenticationManager`?
10. What is `ReactiveUserDetailsService`?
11. How do you implement OAuth 2.0 login or client credentials for
    downstream calls?
12. How do you propagate a user identity or service identity?
13. How do you handle CSRF for browser-based applications and stateless
    APIs?
14. How do CORS and CSRF differ?
15. How do you secure WebSocket and SSE endpoints?
16. How do you implement multi-tenant authorization?
17. How do you prevent insecure direct object reference (IDOR)
    vulnerabilities?
18. How do you avoid logging credentials, tokens, or personal data?
19. How do you test authorization rules reactively?
20. What security risks arise from trusting client-supplied tenant or
    identity headers?

## 12. Reactor Context and request context propagation

1.  What is Reactor Context?
2.  Why is `ThreadLocal` not a reliable request-context mechanism in
    reactive pipelines?
3.  How do you store and retrieve a correlation ID in Reactor Context?
4.  Explain `contextWrite` and `deferContextual`.
5.  How does context propagation work across operators and scheduler
    boundaries?
6.  How do you propagate security context?
7.  How do you integrate tracing and logging context with Reactor?
8.  What is the difference between subscriber context and execution
    thread?
9.  How would you debug missing context in a nested reactive chain?
10. What are the risks of manually copying context into every method?

## 13. Resilience and fault tolerance

1.  What resilience patterns are essential for a reactive microservice?
2.  Explain timeout, retry, circuit breaker, bulkhead, rate limiter, and
    fallback.
3.  What is the difference between a timeout and a circuit breaker?
4.  How do you configure Resilience4j with Reactor?
5.  What do circuit breaker states closed, open, and half-open mean?
6.  How do you select retry count, backoff, and jitter?
7.  Why should retries be bounded by an end-to-end deadline?
8.  How do you avoid retry multiplication across service layers?
9.  How do you implement bulkheads for separate downstream dependencies?
10. How do you apply rate limiting to inbound and outbound traffic?
11. What is graceful degradation? Give an example.
12. How do you design fallbacks without hiding data integrity failures?
13. How do you handle partial failure in a fan-out request?
14. How do you prevent a thundering herd after a dependency recovers?
15. How would you test resilience behavior under dependency failure?

## 14. Observability, logging, and diagnostics

1.  What does observability mean for a reactive service?
2.  Explain the three pillars: logs, metrics, and traces.
3.  How do you enable Spring Boot Actuator endpoints securely?
4.  How do you instrument a WebFlux application with Micrometer?
5.  What is Micrometer Observation?
6.  How do you use OpenTelemetry for distributed tracing?
7.  How do you propagate trace context through WebClient and Kafka?
8.  What is the difference between a trace, span, and log correlation
    ID?
9.  Which metrics are important for Reactor Netty?
10. Which metrics would you expose for connection pools and R2DBC?
11. How do you monitor request rate, error rate, latency, saturation,
    and availability?
12. What are RED and USE metrics?
13. How do you avoid high-cardinality metric labels?
14. How do you log reactive pipelines without logging sensitive
    payloads?
15. How would you troubleshoot a latency increase that occurs only under
    load?
16. How do you identify slow downstream dependencies?
17. How do you use thread dumps and heap dumps in a reactive
    application?
18. What are Reactor checkpoints and operator debugging tools?
19. How would you build dashboards and alerts for a production WebFlux
    service?
20. What should be included in a production incident runbook?

## 15. Testing reactive applications

1.  How do you unit-test a method returning `Mono` or `Flux`?
2.  What is `StepVerifier`?
3.  How do you verify emitted values, completion, and errors?
4.  How do you test cancellation and backpressure?
5.  How do you test time-based operators without waiting in real time?
6.  What is `VirtualTimeScheduler`?
7.  How do you test WebFlux controllers with `WebTestClient`?
8.  How do you test functional endpoints?
9.  How do you test security in WebFlux?
10. How do you test WebClient integrations with mock servers?
11. How do you test R2DBC repositories?
12. How do you test reactive transactions?
13. How do you test Kafka consumers and producers?
14. How do you test timeout, retry, circuit breaker, and fallback
    behavior?
15. How do you test that code does not block event-loop threads?
16. What is the role of integration tests and contract tests?
17. How would you build a performance test for a streaming endpoint?
18. Which load-test metrics matter beyond requests per second?
19. How do you make reactive tests deterministic and avoid flaky timing
    assumptions?
20. What should be tested at unit, integration, contract, and end-to-end
    levels?

## 16. Performance, scalability, and capacity planning

1.  Does WebFlux automatically make an application faster?
2.  How do you compare throughput, latency, concurrency, and resource
    utilization?
3.  How would you size a WebFlux service for a target request rate?
4.  How do connection pools, event loops, database capacity, and
    downstream limits interact?
5.  What is Little's Law, and how can it inform capacity planning?
6.  How do you identify whether the bottleneck is CPU, network,
    database, or downstream service?
7.  How do you prevent memory pressure from large `Flux` streams?
8.  How do you stream large payloads without buffering them entirely?
9.  What are the trade-offs of increasing concurrency?
10. How do you apply admission control and load shedding?
11. How do you scale horizontally when connections are long-lived?
12. How do sticky sessions affect WebSocket or SSE deployments?
13. How do you plan graceful shutdown and connection draining?
14. How do you set resource requests and limits in Kubernetes?
15. What performance tests are required before production rollout?

## 17. Configuration, deployment, and cloud-native operations

1.  What configuration is needed for a production WebFlux service?
2.  How do you externalize configuration and secrets?
3.  How do you configure profiles without embedding environment-specific
    values?
4.  How do you build a container image for a Spring Boot WebFlux
    service?
5.  What are readiness, liveness, and startup probes?
6.  How should health checks treat downstream dependencies?
7.  How do you implement graceful shutdown?
8.  What is the impact of terminating a pod with active streaming
    connections?
9.  How do you deploy WebFlux on Kubernetes or Azure App Service?
10. How do ingress and API gateway timeouts affect streaming endpoints?
11. How do you configure TLS termination and end-to-end encryption?
12. How do you manage secrets using a cloud secret manager?
13. How do you implement blue/green, canary, or rolling deployments?
14. How do you handle backward compatibility during deployment?
15. How do you plan autoscaling for I/O-heavy reactive workloads?
16. What should be included in a CI/CD pipeline for a WebFlux service?
17. How do you manage database schema migrations safely?
18. How do you design disaster recovery and multi-region failover?

## 18. API and microservice architecture decisions

1.  How would you decide whether a capability should be a separate
    microservice?
2.  When is a modular monolith a better choice than microservices?
3.  How do you define service boundaries around business capabilities?
4.  How do you design an API gateway for reactive services?
5.  How do you choose synchronous REST versus asynchronous messaging?
6.  How do you avoid chatty service-to-service communication?
7.  How do you design idempotent APIs?
8.  How do you implement optimistic concurrency using ETags or version
    fields?
9.  How do you manage API compatibility and deprecation?
10. How do you design pagination, filtering, sorting, and bulk APIs?
11. How do you handle distributed transactions?
12. Explain Saga, Outbox, CQRS, and event sourcing. When would you use
    each?
13. How do you ensure data ownership across microservices?
14. How do you design tenant isolation?
15. How do you balance consistency, availability, latency, and
    operational complexity?

## 19. Architecture scenarios and design exercises

For each scenario, explain assumptions, architecture, request flow,
failure handling, security, observability, scaling, and trade-offs.

1.  **High-throughput order API:** Design an order service that handles
    bursts of concurrent requests, persists orders, and publishes
    events.
2.  **Product aggregation API:** Aggregate inventory, pricing, and
    customer data from three services. Define timeout budgets and
    partial-failure behavior.
3.  **Live tracking:** Design an SSE or WebSocket service that streams
    delivery updates to a large number of clients.
4.  **Large file processing:** Accept large uploads, validate them,
    process asynchronously, and provide progress updates without
    exhausting memory.
5.  **Legacy integration:** Integrate a blocking JDBC/JPA-based legacy
    system into a reactive edge service. Explain isolation and migration
    strategy.
6.  **Payment workflow:** Design an idempotent payment flow with
    retries, duplicate protection, outbox, and Saga compensation.
7.  **Kafka event processing:** Process high-volume events while
    preserving per-customer ordering and controlling consumer lag.
8.  **Multi-tenant SaaS:** Design tenant-aware authentication,
    authorization, data isolation, rate limits, and audit trails.
9.  **Dependency outage:** A downstream service becomes slow and
    intermittently returns 503. Explain timeout, circuit breaker, retry,
    fallback, and alerting.
10. **Production latency incident:** p99 latency rises while CPU remains
    low. Explain your investigation path.
11. **Memory growth:** A streaming endpoint causes heap growth over
    several hours. Identify likely causes and diagnostic steps.
12. **Regional failure:** Design recovery when a region or database
    becomes unavailable.
13. **Reactive migration:** Migrate a Spring MVC service to WebFlux
    incrementally. Define success criteria and rollback strategy.
14. **Real-time notifications:** Design notification fan-out with
    replay, reconnect, authorization, and horizontal scaling.
15. **AI response streaming:** Stream generated content to clients,
    handle cancellation, enforce quotas, and record usage safely.

## 20. Code review and debugging questions

1.  What is wrong with calling `.block()` inside a WebFlux controller?
2.  What is wrong with calling `.subscribe()` inside a service method?
3.  Why is returning `null` instead of `Mono.empty()` or `Flux.empty()`
    incorrect?
4.  What can go wrong when a `map` callback performs blocking I/O?
5.  How would you refactor nested `flatMap` calls that are difficult to
    understand?
6.  What is wrong with an unbounded `flatMap` over millions of items?
7.  Why can `collectList()` be dangerous for an unbounded stream?
8.  What is wrong with using `onErrorContinue` as a general
    error-handling strategy?
9.  How can a retry operator accidentally repeat a payment or order
    creation?
10. What is wrong with caching a publisher that contains user-specific
    data?
11. Why should you avoid mutable shared state inside reactive operators?
12. How can a response body be consumed twice accidentally?
13. What can cause a reactive transaction to end earlier than expected?
14. Why can ThreadLocal-based MDC values disappear or become incorrect?
15. How would you identify and remove a hidden blocking call?

## 21. Leadership and solution-architect questions

1.  How would you assess whether a team is ready to adopt WebFlux?
2.  How would you explain the operational and debugging complexity of
    reactive systems to business stakeholders?
3.  What criteria would you use to approve WebFlux for a critical
    business service?
4.  How would you define coding standards for Reactor pipelines?
5.  How would you prevent teams from mixing blocking and non-blocking
    APIs incorrectly?
6.  What reusable platform capabilities would you provide: security,
    tracing, error handling, resilience, and client configuration?
7.  How would you establish architecture decision records (ADRs) for
    reactive technology choices?
8.  How would you measure whether a WebFlux migration delivered business
    value?
9.  How would you plan training, code reviews, and production readiness
    reviews?
10. How would you handle disagreement between a team that prefers Spring
    MVC and one that prefers WebFlux?
11. What technical debt can reactive adoption introduce?
12. How would you define service-level indicators and objectives for a
    reactive API?
13. How would you create a phased migration plan with measurable exit
    criteria?
14. How would you assess vendor, library, and framework maturity before
    selecting reactive integrations?
15. What would make you reject WebFlux for a proposed solution?

## 22. Quick comparison checklist

  -----------------------------------------------------------------------
  Topic                   Compare                 Decision to be able to
                                                  explain
  ----------------------- ----------------------- -----------------------
  Web stack               Spring MVC vs WebFlux   Workload, ecosystem,
                                                  team skills

  Endpoint style          Annotation vs           Conventions,
                          functional              composition, complexity

  Reactive types          Mono vs Flux            Cardinality and
                                                  streaming

  Operators               map vs flatMap          Synchronous transform
                                                  vs async composition

  Ordering                flatMap vs concatMap    Throughput vs ordered
                                                  processing

  Scheduling              publishOn vs            Execution boundaries
                          subscribeOn             

  Scheduler               parallel vs             CPU-bound vs blocking
                          boundedElastic          work

  Client                  WebClient vs RestClient Reactive composition vs
                                                  synchronous call

  Persistence             JDBC/JPA vs R2DBC       Driver behavior,
                                                  ecosystem, transaction
                                                  needs

  Streaming               SSE vs WebSocket        One-way event stream vs
                                                  bidirectional messaging

  Messaging               HTTP vs Kafka           Request/response vs
                                                  durable asynchronous
                                                  events

  Resilience              Retry vs circuit        Transient retry vs
                          breaker                 dependency protection

  Consistency             Saga vs Outbox          Distributed workflow vs
                                                  reliable event
                                                  publication

  Context                 ThreadLocal vs Reactor  Thread-bound vs
                          Context                 subscriber-context
                                                  propagation

  Testing                 StepVerifier vs         Publisher behavior vs
                          WebTestClient           HTTP behavior
  -----------------------------------------------------------------------

## 23. Practical coding exercises

1.  Build a reactive CRUD API using Spring WebFlux and R2DBC.
2.  Implement the same endpoint using both annotated controllers and
    functional routing.
3.  Create a `Mono` pipeline that calls two services concurrently and
    combines their results.
4.  Implement ordered processing of a `Flux` with controlled
    concurrency.
5.  Build an SSE endpoint that emits periodic events and stops cleanly
    on cancellation.
6.  Implement a WebClient with connection pooling, timeout,
    authentication, and error mapping.
7.  Add a circuit breaker and bounded retry with exponential backoff and
    jitter.
8.  Implement a global reactive exception handler with consistent error
    payloads.
9.  Add JWT authentication and role-based authorization.
10. Implement a reactive transaction using R2DBC.
11. Create a Kafka consumer with idempotent processing and dead-letter
    handling.
12. Add correlation IDs and distributed tracing across WebClient calls.
13. Write StepVerifier tests for success, empty, error, retry, and
    cancellation paths.
14. Demonstrate how to isolate a blocking legacy call safely.
15. Profile and fix a deliberately blocking WebFlux endpoint.

## 24. Sample answer framework for senior interviews

Use this structure when answering architecture questions:

1.  **Context:** Clarify the business workload, traffic, latency,
    availability, and consistency requirements.
2.  **Options:** Identify viable approaches such as MVC, WebFlux,
    messaging, or a hybrid model.
3.  **Decision:** State the selected approach and why it fits the
    requirements.
4.  **Design:** Explain components, data flow, contracts, and
    boundaries.
5.  **Failure handling:** Cover timeout, retry, circuit breaker,
    idempotency, and recovery.
6.  **Security:** Cover identity, authorization, secrets, transport
    security, and data protection.
7.  **Operations:** Cover metrics, logs, traces, health checks,
    deployment, and scaling.
8.  **Trade-offs:** Explain costs, limitations, and what would cause you
    to revisit the decision.

## 25. Final preparation checklist

-   [ ] Explain Reactive Streams and backpressure without relying on
    buzzwords.
-   [ ] Use Mono, Flux, and common Reactor operators confidently.
-   [ ] Explain WebFlux internals, Netty event loops, and scheduler
    boundaries.
-   [ ] Identify and isolate blocking code.
-   [ ] Design reactive REST, SSE, and WebSocket APIs.
-   [ ] Configure WebClient with safe timeouts, pooling, and error
    handling.
-   [ ] Understand R2DBC, reactive transactions, and persistence
    trade-offs.
-   [ ] Design Kafka consumers, idempotency, Outbox, and Saga workflows.
-   [ ] Implement reactive security and context propagation.
-   [ ] Apply resilience patterns with bounded retries and deadlines.
-   [ ] Test with StepVerifier and WebTestClient.
-   [ ] Define observability, capacity, and production runbooks.
-   [ ] Explain cloud deployment, graceful shutdown, and horizontal
    scaling.
-   [ ] Justify when not to use WebFlux.
-   [ ] Present at least two end-to-end architecture scenarios.

------------------------------------------------------------------------

## Version and documentation note

This question bank is intentionally framework-concept focused. Spring
Boot, Spring Framework, Reactor, Reactor Netty, Spring Security, Spring
Data R2DBC, and messaging integrations evolve independently. Before an
interview or implementation, verify APIs, supported JDK versions, and
dependency compatibility against the official documentation for the
exact versions selected. Do not assume that a framework release
automatically supports a newly released JDK.



---

# Part II – Model Answers and Architect-Level Discussion

These are concise model answers for interview preparation. Strong architect-level responses should add a real project example, measurable constraints, and the trade-offs behind the decision. API names and configuration details can vary by Spring/Reactor release.

## 1. Reactive programming fundamentals – answers

1. Reactive programming models asynchronous data flows and the propagation of changes. It helps services handle many concurrent I/O operations efficiently, especially when work spends time waiting on networks or databases.
2. `Publisher` emits signals; `Subscriber` receives them; `Subscription` controls demand and cancellation; `Processor` is both a subscriber and publisher. Reactive Streams standardizes asynchronous streams with non-blocking backpressure.
3. Imperative code describes sequential commands; asynchronous code allows work to finish later; non-blocking I/O does not tie up a thread while waiting; reactive programming composes asynchronous streams with demand and signal semantics.
4. Concurrency means multiple tasks make progress during overlapping periods. Parallelism means tasks execute simultaneously on multiple cores.
5. Non-blocking I/O lets a thread initiate I/O and continue while the operating system/runtime reports completion later. It does not prevent blocking elsewhere; blocking database calls, locks, or file operations can still stall a thread.
6. Event-driven systems react to events rather than requiring every component to poll or call another synchronously. Reactive streams provide a composable, demand-aware way to process event/data flows.
7. Netty accepts the connection; WebFlux routes the request through filters and handler mappings/adapters; controller or functional handler composes a publisher; reactive clients/repositories perform I/O; codecs serialize the result; the response is written asynchronously. Errors and cancellation propagate through the chain.
8. Backpressure lets a consumer signal how much data it can process. It prevents a fast producer from overwhelming a slower consumer and helps bound memory and work.
9. Demand is the number of elements a subscriber is prepared to receive. `request(n)` adds demand; a compliant publisher must not emit more elements than requested.
10. Push systems emit when data is available; pull systems let consumers request data. Reactive Streams combines asynchronous production with explicit consumer demand.
11. Benefits include efficient I/O concurrency, streaming, and composable asynchronous workflows. Costs include a learning curve, harder debugging, ecosystem constraints, and the need to avoid blocking APIs.
12. Good candidates include I/O-heavy APIs, aggregation services, streaming, and high-concurrency gateways. CPU-bound workloads or applications dominated by blocking libraries may gain little and may be simpler with MVC.
13. Choose WebFlux when the complete path is non-blocking and concurrency/streaming needs justify it. Choose MVC when the stack is blocking, throughput is adequate, and simplicity or mature imperative integrations matter more.
14. Teams can choose different stacks per service. A single application can use WebFlux with care, but avoid mixing incompatible programming models and understand runtime selection, dependencies, and server configuration.
15. Common myths: WebFlux is always faster; it eliminates threads; every database is reactive; more concurrency is always better; and `boundedElastic` makes any blocking design scalable. All are false without workload-specific evidence.

## 2. Project Reactor: Mono and Flux – answers

1. `Mono<T>` represents zero or one value followed by completion or error. `Flux<T>` represents zero to many values followed by completion or error.
2. `empty()` completes without a value; `just(v)` emits one value; `error(e)` terminates with an error; `never()` emits no signal and never terminates, so it is mainly useful for tests/composition edge cases.
3. Use `Flux.fromIterable`, `fromStream` (carefully, because streams are single-use), `range`, `just`, `fromArray`, or `from(publisher)`. Prefer lazy sources when values or work must be created at subscription time.
4. `map` transforms a value synchronously. `flatMap` transforms each value into a publisher and merges the inner publishers asynchronously.
5. `flatMap` allows interleaving; `concatMap` subscribes to inner publishers sequentially and preserves order; `flatMapSequential` subscribes concurrently but emits results in source order.
6. Use `switchIfEmpty` when absence is a valid result and an alternative publisher should run, such as loading from a fallback source or returning a not-found error.
7. `defaultIfEmpty` supplies a fixed value. `switchIfEmpty` switches to another publisher, which can perform asynchronous work.
8. `filter` retains matching values; `handle` conditionally emits zero or one result per input; `take` limits items; `skip` ignores initial items; `distinct` removes duplicates according to a key/equality rule.
9. `zip` combines corresponding values; `merge` interleaves concurrent publishers; `concat` subscribes sequentially; `combineLatest` emits combinations whenever any source changes after all have emitted once.
10. `then` waits for completion and returns `Mono<Void>`; `thenReturn` emits a supplied value after completion; `thenMany` continues with another publisher after completion.
11. `doOnNext` observes each value; `doOnSuccess` observes Mono success (including empty completion with a null value); `doOnError` observes failure; `doFinally` observes completion/error/cancel; `doOnEach` observes all signal types.
12. Side-effect callbacks do not transform the stream and can obscure control flow. Use operators such as `map`, `flatMap`, and `then` for business transformations; reserve `doOn...` for observation and narrowly scoped effects.
13. `defer` creates a publisher separately for each subscription. It is useful for lazy evaluation, per-subscriber state, and ensuring a fallback or timestamp is computed at subscription time.
14. `fromCallable` adapts a value-returning callable and captures thrown exceptions; `fromSupplier` adapts a supplier; `defer` lazily obtains a publisher. None automatically makes blocking work non-blocking—schedule blocking calls appropriately.
15. Cold publishers start work for each subscriber (for example, a database query). Hot publishers can emit independently of a particular subscriber (for example, a shared live event feed).
16. `publish` allows sharing a source; `share` is a convenient shared/ref-counted form; `replay` replays prior signals to late subscribers; `cache` stores signals for later subscribers. Consider lifecycle, memory, staleness, and user-specific data before sharing/caching.
17. Operator fusion is an optimization that can reduce intermediate allocations and callback overhead by allowing compatible operators to cooperate internally. It should not be relied on for correctness.
18. Use `Mono<T>` for zero-or-one and `Flux<T>` for zero-to-many. Convert deliberately with operators such as `single`, `next`, or `collectList`, noting their semantics and memory costs.
19. Compose independent calls with `Mono.zip(callA, callB, callC)` and map the tuple to a response. Apply per-call and overall timeouts and define behavior for partial failure.
20. Use `concatMap` for sequential work, or `flatMapSequential` for concurrent work with ordered output. Ordering may reduce throughput, so preserve it only where business semantics require it.
21. Set `flatMap` concurrency and prefetch explicitly where necessary, and bound upstream demand. Also enforce downstream capacity and external resource limits.
22. Cancellation signals that the subscriber no longer wants data. Operators and compliant sources should stop work and release resources where possible; cancellation is not necessarily rollback of an already committed external operation.
23. Errors travel downstream as terminal signals unless handled by recovery operators. An error terminates that subscription; recovery creates or switches to another publisher.
24. Return a composed publisher and avoid calling `subscribe()` or `block()` in service code. Put side effects inside deferred operators so work starts when the caller subscribes.

## 3. Reactor operators and error handling – answers

1. `onErrorReturn` replaces an error with a fixed value; `onErrorResume` switches to a fallback publisher; `onErrorMap` transforms the exception; `doOnError` observes it without recovering.
2. An error is terminal for that subscription: no more `onNext` signals follow it. Recovery operators can replace the failed sequence with a new sequence.
3. Apply a bounded timeout, map the timeout to a domain/service exception, and use a safe fallback only if the business contract permits it. Retry only transient failures and only when the operation is safe to repeat.
4. Empty completion has no value and no error; failure emits `onError`. Use `switchIfEmpty` for absence and `onErrorResume` for failures.
5. Retry means resubscribing to the upstream publisher after a failure. That repeats upstream work, so the operation must be repeatable or protected by idempotency.
6. `retry` retries a specified number of times; `retryWhen` provides a retry policy. Use bounded attempts, exponential backoff, jitter, exception filtering, and a total deadline.
7. A retry can repeat a side effect if the first attempt succeeded remotely but its response was lost. Use idempotency keys, deduplication, or a query-before-retry workflow.
8. Use bounded retries with jitter, circuit breakers, bulkheads, rate limits, deadlines, and retry budgets. Avoid retries at multiple layers that multiply attempts.
9. Map validation failures to 400, authentication to 401, authorization to 403, missing resources to 404, conflicts to 409, rate limits to 429, and unexpected failures to 500. Use 503 for temporary service unavailability where appropriate; do not expose internal details.
10. Local handling is close to the operation and can provide domain-specific recovery. Global handling centralizes consistent HTTP mapping, response formats, and logging; use both at appropriate boundaries.
11. Put trace/correlation IDs in Reactor Context and include them in structured logs and error response metadata. Never trust a client-provided ID without validation or overwrite protection.
12. Use resource-aware operators such as `using`/`usingWhen`, ensure cancellation cleanup, and use `doFinally` for observation. Avoid unmanaged resources captured outside the publisher.
13. `doFinally` observes completion, error, or cancellation and is useful for metrics and cleanup that is safe for all terminal paths.
14. Return an explicit result type that represents per-call outcomes, or use carefully scoped error recovery for each branch before combining. Do not silently convert critical failures into success.
15. Return stable error codes and safe messages; log stack traces internally with restricted access; redact tokens, personal data, and request bodies; and avoid returning exception messages to clients.

## 4. Spring WebFlux architecture – answers

1. WebFlux is Spring's reactive web framework for asynchronous, non-blocking request processing. MVC is the traditional servlet-based, imperative model, typically using a thread-per-request approach.
2. Requests enter a reactive server, pass through WebFilters, are mapped to a handler, executed by an adapter, and rendered through a result handler and codecs. The response is written asynchronously.
3. `DispatcherHandler` coordinates dispatch; `HandlerMapping` finds a handler; `HandlerAdapter` invokes it; `HandlerResultHandler` writes or otherwise handles the result.
4. Reactor Netty provides a non-blocking network server/client runtime and event-loop infrastructure. WebFlux can also run on supported servlet containers.
5. Yes. WebFlux supports reactive runtimes including Reactor Netty and supported servlet containers. Verify the chosen server, threading model, dependencies, and deployment behavior rather than assuming identical runtime characteristics.
6. Annotated controllers use familiar annotations and are approachable for CRUD APIs. Functional endpoints use explicit route and handler composition and can be attractive for modular routing or functional style.
7. Use `@RestController` for conventional resource APIs and team familiarity. Use `RouterFunction` when explicit routing composition, route grouping, or functional handlers improve clarity.
8. `RouterFunction` maps requests to handlers; `RequestPredicate` describes matching conditions; `HandlerFunction` processes a matched request and returns a reactive response.
9. Compose routes with `andRoute`, `andOther`, and nested route predicates. Keep route definitions cohesive and avoid giant routing methods.
10. Use Bean Validation annotations with `@Valid`/`@Validated` where supported, plus explicit reactive validation for asynchronous rules. Return consistent field-level validation errors.
11. Content negotiation selects a representation based on request headers and supported media types. Codecs encode/decode bodies and should be configured with safe memory limits.
12. `HttpMessageReader` decodes incoming data; `HttpMessageWriter` encodes outgoing data. They support formats such as JSON and streaming media types.
13. Configure the WebFlux codec/Jackson mapper centrally with agreed modules, naming, date/time, and security settings. Avoid per-controller serialization differences.
14. `WebFilter` is a reactive filter around WebFlux exchanges, suitable for cross-cutting concerns such as authentication, correlation IDs, and request policy.
15. `WebFilter` applies to WebFlux exchanges; `HandlerFilterFunction` wraps functional handlers; `HandlerInterceptor` belongs to the servlet MVC model; servlet filters operate in the servlet container chain.
16. Prefer metadata logging and tracing. If body logging is essential, use bounded, non-sensitive, carefully designed buffering; do not consume a one-shot body and leave nothing for the handler.
17. Use URI versioning, headers, or media types consistently. Prefer additive compatible changes and a deprecation policy over frequent breaking versions.
18. Configure allowed origins, methods, headers, and credentials explicitly. Avoid wildcard origins with credentials and enforce security at the appropriate edge and application layers.
19. Use reactive resource handling or `DataBuffer` streaming and release buffers correctly. Avoid loading large files fully into heap memory.
20. `WebClient` is the reactive HTTP client used to compose outbound calls with Reactor publishers, connection management, filters, and codecs.

## 5. Netty, event loops, and threading model – answers

1. Reactor Netty integrates Project Reactor with Netty's asynchronous network engine and supplies reactive HTTP server/client implementations.
2. Event-loop threads handle many connections by reacting to readiness/completion events rather than dedicating a thread to each waiting connection.
3. Blocking an event loop delays unrelated connections assigned to it, causing latency spikes, low throughput, and possible service-wide stalls.
4. A blocking call occupies the event-loop thread while waiting, preventing it from processing other events. Under load this can cause thread starvation and timeouts.
5. Look for event-loop pending tasks, rising latency, blocked-thread stack traces, low throughput despite available CPU, and BlockHound or profiler findings.
6. `parallel` is intended for CPU-bound work; `boundedElastic` is for unavoidable blocking tasks with bounded resources; `single` provides a single sequential worker. Choose based on task characteristics.
7. `subscribeOn` influences where subscription and upstream source work execute; `publishOn` shifts downstream signal processing from that point. Neither makes an inherently blocking API non-blocking.
8. They introduce scheduling/queue boundaries, affect ordering and latency, and can change which thread executes callbacks. Reactor Context is designed to carry subscriber context across these boundaries.
9. It has finite capacity and can become saturated; using it indiscriminately hides blocking design and can exhaust threads/queues. Prefer native reactive drivers.
10. Wrap the blocking operation in `Mono.fromCallable(...)` and schedule it on a bounded elastic scheduler, with timeouts and concurrency limits. Keep the blocking boundary explicit and measured.
11. Start with runtime defaults, load test, and tune based on CPU, connection count, latency, and workload. Avoid arbitrary thread multiplication.
12. They add lifecycle, queueing, and resource complexity; too many can cause context switching and leaks. Reuse a small number of well-defined schedulers.
13. Use BlockHound in tests, thread dumps, profiling, code review, and metrics. Search for `.block()`, synchronous clients, JDBC calls, file I/O, and blocking locks.
14. BlockHound detects known blocking calls made on threads marked as non-blocking. It is useful in tests/development but is not a substitute for profiling or architectural review.
15. Correlate latency and saturation metrics with thread dumps, CPU profiles, heap/GC, connection-pool metrics, and downstream timings. Reproduce under controlled load and isolate one bottleneck at a time.

## 6. Backpressure, buffering, and streaming flow control – answers

1. A consumer asks for only the number of messages it can process, like a conveyor belt slowing when the packing station is full. This protects memory and downstream capacity.
2. Subscribers request demand through `Subscription`; Reactor propagates demand upstream where possible and provides operators to handle sources that cannot honor it directly.
3. Buffer stores excess values; drop discards excess values; latest retains only the newest value; error terminates when demand cannot be satisfied. Each policy has business implications.
4. Unbounded buffers can exhaust heap and trigger long GC pauses or crashes. Use bounded capacity, metrics, and an explicit overflow policy.
5. Higher prefetch/concurrency can improve throughput but increases in-flight work and memory. Tune against downstream limits and payload size.
6. Apply demand-aware operators, bounded queues, concurrency limits, and explicit overflow handling. If the producer cannot slow down, choose drop, buffer, or reject based on business semantics.
7. Stream incrementally, honor cancellation, bound buffers, set connection/idle timeouts, and monitor slow consumers. Define whether events may be dropped or replayed.
8. TCP flow control manages bytes between network endpoints; Reactive Streams manages elements and demand within an application. Both help regulate flow but operate at different layers.
9. No. Backpressure is local to a stream boundary; distributed queues, databases, thread pools, and remote producers still need quotas, limits, and overload policies.
10. Reject early with 429/503, use bounded queues, concurrency limits, and rate limits, and prioritize critical traffic. Avoid accepting work that cannot finish within its deadline.
11. Buffer when every item matters and capacity is bounded; drop when freshness matters more than completeness; reject when capacity is exhausted; slow production when upstream honors demand.
12. Monitor queue depth, dropped/rejected counts, demand, in-flight work, heap, consumer lag, processing latency, and cancellation rates.

## 7. Reactive REST APIs and streaming protocols – answers

1. Return a `Mono<ResponseEntity<T>>` when status/headers/body are determined asynchronously. Use `ResponseEntity` to make HTTP semantics explicit.
2. Return `Flux<T>` when multiple values are naturally streamed or encoded as a collection. Choose the media type and buffering behavior deliberately.
3. A JSON array may be aggregated before writing depending on codecs and usage; streaming JSON emits elements incrementally with a streaming media type such as NDJSON. Test actual client and server behavior.
4. SSE is a server-to-client event stream over HTTP, suitable for notifications, progress, and live updates. It is one-way and benefits from HTTP infrastructure compatibility.
5. SSE is one-way server-to-client over HTTP; WebSocket is bidirectional over a persistent connection. Choose based on interaction pattern, infrastructure, and operational cost.
6. Use WebSocket for low-latency bidirectional interactions such as collaborative editing or chat. For ordinary request/response or one-way updates, REST/SSE may be simpler.
7. Long-lived connections consume connection state, file descriptors, memory, and load-balancer capacity. They require heartbeats, idle timeouts, reconnect design, and graceful draining.
8. Emit periodic heartbeat events, configure server/proxy idle timeouts consistently, and release resources on cancellation. Avoid heartbeats that create unnecessary load.
9. Cancellation should propagate upstream and stop expensive work. Use `doFinally`/resource cleanup and do not assume the client received the last event.
10. Authenticate the connection, authorize each subscription/channel, validate origins where relevant, use TLS, and avoid exposing tokens in URLs. Revalidate permissions for long-lived sessions when necessary.
11. Use a shared broker/pub-sub layer or connection-aware routing, externalize session/event state, and design reconnect/replay. Sticky sessions alone are not a complete scaling strategy.
12. Give events IDs, support `Last-Event-ID` or an equivalent cursor, retain events for a defined window, and make clients tolerate duplicates and gaps.
13. Return a streaming media type, emit chunks as they arrive, propagate cancellation to the generation provider, enforce per-user quotas/timeouts, and record usage without storing sensitive content unnecessarily.
14. Use multipart streaming and `DataBuffer`/resource abstractions, enforce size limits, stream to object storage, and release buffers. Avoid `collectList` or byte-array aggregation for large files.
15. Set status and headers before committing the response. Once streaming starts, a later error cannot reliably change the HTTP status; define in-band error semantics or terminate the stream.

## 8. WebClient and service-to-service communication – answers

1. `WebClient` is a non-blocking HTTP client that returns Reactor publishers and composes naturally with WebFlux.
2. `WebClient` is reactive; `RestClient` is synchronous and suitable for imperative code. `RestTemplate` is the older synchronous client and is generally not the preferred choice for new imperative code.
3. Configure a bounded connection provider with maximum connections, pending-acquire limits/timeouts, idle/lifetime limits, and metrics. Match limits to downstream capacity.
4. Connection timeout bounds establishing a connection; response timeout bounds waiting for a response; read/write timeouts bound socket operations. Use the correct layer and an overall request deadline.
5. Configure trusted certificates and TLS versions securely; use mutual TLS when service identity requires it. Rotate certificates and avoid disabling hostname verification.
6. Configure a shared builder/client with default headers, filters, codecs, and limits. Avoid mutable per-request global configuration and ensure secrets are not logged.
7. Use filters or gateway/token relay patterns to forward trace IDs and appropriate credentials. Do not blindly forward user tokens to unrelated services.
8. Inspect status and map error bodies to typed exceptions or domain outcomes. Avoid treating every non-2xx response as an indistinguishable generic error.
9. `retrieve()` is concise for common status handling; `exchangeToMono/Flux` gives explicit access to the response and lets code choose body decoding by status. Consume or release bodies correctly.
10. Decode incrementally where possible, enforce maximum in-memory sizes, and avoid collecting unbounded responses into lists or byte arrays.
11. Consume the response body exactly once or release/discard it appropriately. Use `exchangeTo...` lifecycle patterns and test error paths.
12. Set connection and response timeouts, retry only transient safe failures, and use an overall deadline. Cancellation and timeout must release in-flight resources.
13. Apply Resilience4j operators around the publisher, isolate dependencies with bulkheads, and use bounded connection pools. Place policies at a clear boundary to avoid duplication.
14. Filter by exception/status and retry only transient failures such as selected 5xx or connection errors. Usually do not retry validation, authorization, or other permanent 4xx responses.
15. Use `Mono.zip` for independent calls, cap concurrency, apply per-call timeouts, and define partial failure/fallback behavior. Avoid unbounded fan-out.
16. Propagate a deadline or remaining time budget and ensure nested calls fit within it. A request should not outlive the caller's useful response window.
17. Use timeouts, circuit breakers, bulkheads, caching where valid, and graceful degradation. Monitor each dependency separately.
18. Use MockWebServer/WireMock or a controlled test server to verify request shape, headers, status mapping, timeout, retry, and body consumption.
19. A pool limit caps transport connections; an application concurrency limit caps in-flight business operations. They solve different resource constraints and should be coordinated.
20. Configure DNS refresh and connection lifetimes appropriately, handle transient resets with bounded retries, and monitor pool health. Do not rely on stale connections indefinitely.

## 9. Reactive persistence and data access – answers

1. A reactive driver exposes asynchronous, non-blocking operations and integrates with publishers rather than blocking a thread for each database call.
2. R2DBC is a reactive relational database connectivity specification and driver ecosystem for non-blocking SQL access.
3. JDBC/JPA are blocking and mature with broad ORM features; R2DBC supports reactive I/O but has a different feature set and less uniform database/ORM support. Choose based on driver maturity and workload.
4. JPA can be used in a WebFlux application only behind a deliberate blocking boundary, typically scheduled off event loops. It does not become reactive merely because the controller returns `Mono`.
5. Blocking JPA on event loops stalls unrelated requests and can starve the server. Isolate it or use a reactive data access technology.
6. Wrap calls in `Mono.fromCallable`, schedule on bounded elastic, bound concurrency, set timeouts, and measure. Prefer a separate adapter/service boundary so blocking does not spread.
7. R2DBC may lack some ORM conveniences, database features, and mature tooling available in JPA. Evaluate driver support, transaction semantics, query complexity, and team capability.
8. Use Spring Data R2DBC repositories or `DatabaseClient`, return `Mono`/`Flux`, validate inputs, and keep transaction boundaries explicit.
9. Use keyset pagination for large/changing datasets where appropriate; offset pagination can become expensive. Return a bounded page and avoid loading the entire dataset.
10. Size the pool based on database capacity, query latency, and concurrency. Set acquire/idle/lifetime limits and monitor pending acquisitions and timeouts.
11. Use reactive transaction operators and keep all participating database work in the same reactive transaction context. Avoid detached subscriptions and blocking calls.
12. `TransactionalOperator` wraps a reactive publisher in a transaction, committing on successful completion and rolling back on error/cancellation according to transaction-manager semantics.
13. Reactive execution can move between threads, so ThreadLocal is not a reliable transaction carrier. Reactor Context associates transaction state with the subscriber chain.
14. An error in the transactional publisher normally triggers rollback. Ensure errors are not swallowed inside the transaction if rollback is required.
15. Long transactions hold connections/locks and increase contention. Keep them short, avoid remote calls inside them, and do not assume a reactive transaction spans multiple independent systems.
16. Use a version column and conditional update; if the version does not match, report a conflict and let the application retry or resolve the conflict.
17. Classify transient versus permanent failures, use bounded retry only when safe, apply query/transaction timeouts, and expose database health metrics.
18. Fetch required relationships efficiently with deliberate queries or joins; avoid per-row reactive lookups. Batch operations where supported.
19. Use Spring Data Reactive MongoDB or the reactive MongoDB driver, return publishers, and account for document modeling, indexes, and transaction limitations.
20. Choose based on data model, driver support, query needs, consistency, operational maturity, and workload. A blocking source can still be isolated if migration is not justified.
21. Multiple stores introduce synchronization and consistency challenges. Define the source of truth, ownership, replication/event flow, and recovery behavior.
22. Commit business data and an outbox record in one local database transaction; publish outbox records asynchronously and mark them delivered. Consumers must be idempotent because delivery is generally at least once.

## 10. Reactive messaging and event-driven architecture – answers

1. HTTP usually couples a caller to an immediate response; messaging decouples producers and consumers through durable or transient events and asynchronous processing.
2. Use a supported Kafka integration/driver and expose records as publishers where appropriate. Verify project maintenance, transaction semantics, backpressure behavior, and compatibility before selecting Reactor Kafka or Spring Kafka.
3. Reactor Kafka offers reactive producer/consumer APIs integrated with Reactor. Assess current maintenance status, ecosystem fit, operational features, and whether Spring Kafka better meets the project needs.
4. Consumer demand and bounded processing control how quickly records are requested/processed. Bound concurrency and coordinate offset commits with completed processing.
5. Commit offsets only after the corresponding processing is safely complete. Understand at-least-once behavior, rebalance effects, and the possibility of duplicates.
6. Kafka commonly provides at-most-once or at-least-once depending on configuration; idempotent producers and transactions support exactly-once processing within defined Kafka boundaries. End-to-end business effects still need idempotency.
7. At-most-once may lose messages; at-least-once may duplicate; effectively-once business outcomes use idempotent processing/deduplication and carefully scoped transactions.
8. Use a stable event/business key, persist processed-event IDs or enforce unique constraints, and make side effects repeat-safe.
9. Detect duplicates using event IDs or business keys and atomically record processing with the business update where possible.
10. Retry transient failures with bounded backoff; route exhausted or poison records to a dead-letter topic with original metadata and operational replay controls.
11. Partition by the business key so related events share a partition. Ordering is guaranteed within a partition, not globally.
12. A partition is the unit of ordering and consumer parallelism. More partitions can increase parallelism but add operational overhead and may affect key distribution.
13. Identify invalid/non-retryable records, capture diagnostic metadata safely, route to a DLQ, alert, and provide a controlled repair/replay process.
14. Write business data and an outbox record atomically, then publish asynchronously. Avoid a dual write directly to database and broker without a consistency mechanism.
15. The outbox stores events in the same transaction as business changes. A relay publishes them later; duplicate publication is possible, so consumers should be idempotent.
16. Saga coordinates a multi-service business transaction through steps and compensations. Orchestration centralizes workflow control; choreography uses events and decentralized reactions.
17. Model eventual consistency explicitly with states, events, retries, reconciliation, and user-visible pending status. Define acceptable consistency windows.
18. Use schema registry or schema governance, backward/forward-compatible changes, additive evolution, versioning policies, and consumer contract tests.
19. Monitor lag, processing duration, rebalance, broker errors, and retry/DLQ rates. Use bounded retries, pause/backoff, capacity controls, and recovery runbooks.
20. Propagate trace context in message headers, record trace/span IDs, and correlate event IDs and business IDs across producer and consumer traces.

## 11. Spring Security for WebFlux – answers

1. WebFlux uses a reactive security filter chain and reactive authentication/authorization APIs rather than servlet security filters.
2. `SecurityWebFilterChain` defines the reactive web security configuration and ordered filters for authentication, authorization, CSRF, and related protections.
3. Requests pass through security WebFilters; authentication establishes a security context; authorization evaluates access; the handler runs only when permitted.
4. Define explicit matchers and least-privilege rules, permit only intended public endpoints, and deny by default where practical.
5. Configure the OAuth2 resource server JWT support, issuer/JWK settings, and validators; verify signature and required claims before trusting the token.
6. Validate cryptographic signature plus issuer, audience, expiry/not-before, and accepted algorithms. Key rotation and clock skew should be handled safely.
7. Map trusted claims/scopes to authorities through a converter and keep authorization policy centralized and testable.
8. Enable reactive method security and use supported annotations such as `@PreAuthorize`; ensure expressions and service methods respect reactive return types.
9. `ReactiveAuthenticationManager` authenticates credentials/tokens asynchronously and returns a `Mono<Authentication>`.
10. `ReactiveUserDetailsService` loads user details as a `Mono`, allowing authentication without blocking the request thread.
11. Use OAuth2 client support with authorized-client management and appropriate grant types. Store client secrets securely and scope tokens to intended audiences.
12. Prefer service identity for service-to-service calls and token exchange/on-behalf-of patterns where user delegation is required. Propagate only credentials needed by the target.
13. CSRF protects browser sessions using ambient credentials; stateless bearer-token APIs may have different exposure. Decide based on how credentials are sent and browser behavior, not by disabling CSRF universally.
14. CORS controls which browser origins may make/read cross-origin requests; CSRF protects against forged state-changing requests using a user's credentials. They solve different problems.
15. Authenticate the handshake/connection, authorize subscriptions and messages, validate origins, use TLS, and account for token expiry and long-lived authorization.
16. Derive tenant identity from a validated identity/claim, enforce it server-side in every data access path, and prevent client-controlled tenant IDs from bypassing policy.
17. Check object ownership/tenant permissions on every access, not just endpoint roles. Use repository/service-level authorization and negative tests.
18. Redact authorization headers, cookies, tokens, passwords, and personal data from logs/traces. Apply access controls and retention limits.
19. Use WebTestClient with security test support to verify unauthenticated, forbidden, valid role/scope, invalid token, and tenant isolation cases.
20. Client-supplied identity headers can be spoofed unless trusted proxies strip and inject them. Authenticate the source and validate claims at the service boundary.

## 12. Reactor Context and request context propagation – answers

1. Reactor Context is an immutable key/value context associated with a subscriber, designed to carry metadata across reactive operator chains.
2. ThreadLocal is attached to a thread, but reactive execution may hop threads. A value can be missing or belong to another request after a scheduler switch.
3. Add the ID with `contextWrite(ctx -> ctx.put(key, value))` and retrieve it with `deferContextual`. Prefer standardized tracing/MDC integrations where available.
4. `contextWrite` enriches the context flowing upstream from a subscriber; `deferContextual` reads the context at subscription time and can create a publisher based on it.
5. Reactor Context follows the subscriber chain rather than a particular thread, so it can survive scheduler changes. Integrations may be required for libraries that depend on ThreadLocal.
6. Use Spring Security's reactive context integration and avoid manually copying authentication through every method. Ensure asynchronous boundaries preserve the subscriber context.
7. Use Micrometer Context Propagation/Observation or OpenTelemetry integrations supported by the stack, and validate propagation across HTTP, messaging, and executor boundaries.
8. Subscriber context is metadata bound to a subscription; execution thread is where a callback happens. They are related only through runtime context propagation, not identity.
9. Add checkpoints, inspect context keys at boundaries with `deferContextual`, and test scheduler hops and nested publishers. Check for context loss at non-Reactor integrations.
10. Manual copying is repetitive and error-prone. Establish a standard context contract and use framework-supported propagation.

## 13. Resilience and fault tolerance – answers

1. Essential patterns include deadlines/timeouts, bounded retry, circuit breaker, bulkhead, rate limiting, fallback, idempotency, and load shedding.
2. Timeout bounds waiting; retry repeats transient work; circuit breaker stops calls to a failing dependency; bulkhead isolates capacity; rate limiter caps request rate; fallback provides an alternate outcome.
3. Timeout limits one operation's wait; circuit breaker tracks failures and temporarily blocks calls to protect the system and dependency.
4. Decorate Reactor publishers using supported Resilience4j Reactor operators or Spring integration. Configure thresholds, windows, permitted half-open calls, and metrics based on observed behavior.
5. Closed allows calls and records outcomes; open rejects calls; half-open allows limited probes to determine whether recovery occurred.
6. Base retry count and delay on dependency behavior and total deadline. Exponential backoff with jitter reduces synchronized retry bursts.
7. A retry must fit inside the caller's deadline; otherwise it consumes resources after the result is no longer useful and amplifies latency.
8. Define one retry owner per operation, propagate deadlines, and avoid retrying at gateway, service, client, and messaging layers simultaneously.
9. Use separate concurrency limits/timeouts for each dependency so a slow dependency cannot consume all request capacity.
10. Apply token-bucket or leaky-bucket controls at gateway/application/client boundaries, with per-tenant or per-client quotas where needed.
11. Graceful degradation returns reduced but valid functionality, such as cached non-critical product recommendations while preserving checkout correctness.
12. Fallback must not invent success or conceal failed writes/payments. Use it only for optional data and clearly label stale or partial results.
13. Give each branch a timeout and explicit outcome; recover optional branches independently, but fail the request when required data is missing.
14. Use jitter, bounded retries, circuit breakers, concurrency caps, and gradual recovery probes to avoid synchronized bursts.
15. Simulate latency, timeouts, connection resets, 5xx, and recovery. Assert fallback, retry limits, open/half-open behavior, and resource cleanup.

## 14. Observability, logging, and diagnostics – answers

1. Observability is the ability to infer internal system behavior from outputs such as telemetry, particularly under unknown failure conditions.
2. Logs capture discrete events; metrics quantify behavior over time; traces show causal paths across components. Together they support diagnosis.
3. Expose only required Actuator endpoints, secure sensitive endpoints, restrict network access, and avoid publishing environment/configuration details.
4. Use Micrometer instruments/Observation for request and dependency metrics, with consistent tags and histograms for latency percentiles.
5. Micrometer Observation provides a common abstraction for instrumentation that can produce metrics and tracing signals through configured handlers.
6. Instrument inbound/outbound boundaries with OpenTelemetry-compatible libraries/exporters and propagate W3C trace context. Sample thoughtfully and protect telemetry data.
7. Use supported instrumentation for WebClient and Kafka headers; ensure trace context is injected/extracted and test asynchronous consumer boundaries.
8. A trace represents an end-to-end operation; spans represent timed operations within it; correlation IDs are application identifiers used to link logs/events.
9. Monitor active connections, connection errors, request rate/latency, event-loop behavior, bytes, pending acquisitions, and pool saturation.
10. Monitor active/idle/pending connections, acquire wait, timeouts, query latency, errors, pool saturation, and database-side utilization.
11. Track request volume, error percentage, latency distributions, resource saturation, and availability. Segment by route/dependency without creating excessive label cardinality.
12. RED: Rate, Errors, Duration for request-driven services. USE: Utilization, Saturation, Errors for resources.
13. Do not use user IDs, request IDs, raw URLs, or unbounded tenant identifiers as metric labels. Put high-cardinality details in traces/logs.
14. Use structured logs, redact secrets and personal data, log metadata rather than full payloads, and include trace/correlation IDs from context.
15. Compare p50/p95/p99, inspect traces for slow spans, check pools/queues/GC/event loops, and isolate dependencies. Reproduce with representative load.
16. Break down client, gateway, service, database, and downstream timings using traces and dependency metrics. Compare latency distributions and error rates.
17. Thread dumps show blocked/starved threads; heap dumps reveal retained objects and memory leaks. Pair them with GC logs, profiles, and runtime metrics.
18. Checkpoints annotate a pipeline to improve error stack diagnostics; operator debugging tools can expose assembly/execution context but may add overhead.
19. Dashboards should cover RED/USE, dependencies, pools, JVM, event loops, consumer lag, and SLOs. Alerts should be actionable and tied to user impact.
20. Include symptoms, impact, dashboards, recent changes, mitigation/rollback steps, dependency contacts, safe restart guidance, and post-incident evidence capture.

## 15. Testing reactive applications – answers

1. Use StepVerifier to subscribe and assert expected signals, values, errors, completion, and cancellation.
2. `StepVerifier` is Reactor's declarative test utility for verifying publisher behavior and signal sequences.
3. Use `expectNext`, `expectNextMatches`, `expectError`, `verifyComplete`, and `verify` with appropriate timeouts.
4. Use `thenRequest(n)` to control demand and `thenCancel()` to assert cancellation behavior. Test bounded operators and overflow policies explicitly.
5. Use virtual time for delays, intervals, and retry backoff; avoid real sleeps that make tests slow and flaky.
6. `VirtualTimeScheduler` advances a simulated clock so time-based publishers can be tested deterministically.
7. `WebTestClient` sends requests to a WebFlux application or test server and verifies status, headers, and decoded bodies.
8. Bind WebTestClient to the router/application context or test server and exercise route predicates, handlers, codecs, and error behavior.
9. Configure test authentication/security context and assert 401, 403, and permitted cases, including CSRF/CORS where applicable.
10. Use MockWebServer/WireMock or a local test server to assert outbound HTTP requests and simulate status codes, delays, disconnects, and malformed bodies.
11. Use a disposable database/container or embedded option supported by the driver; verify mapping, query behavior, and error handling against realistic database semantics.
12. Test commit on completion and rollback on error using the actual reactive transaction manager and database where possible.
13. Use embedded/test containers or controlled broker tests to validate serialization, offsets, retry, ordering, and DLQ behavior.
14. Inject controlled failures and assert exact retry counts, delay policy where practical, circuit states, and fallback result.
15. Use BlockHound in tests and code review to catch known blocking calls on non-blocking threads.
16. Unit tests validate isolated logic; integration tests validate component wiring; contract tests validate service boundaries; end-to-end tests validate critical user journeys.
17. Generate realistic concurrent clients and long-lived streams; measure throughput, p95/p99 latency, disconnects, memory, CPU, and server resource usage.
18. Measure tail latency, error rate, concurrency, queue depth, memory, GC, connection pools, and downstream saturation—not only requests per second.
19. Use deterministic publishers, virtual time, controlled test servers, bounded verification timeouts, and avoid arbitrary thread sleeps.
20. Unit-test operators/business rules; integration-test database, security, and clients; contract-test APIs/events; end-to-end-test a small number of critical flows.

## 16. Performance, scalability, and capacity planning – answers

1. No. WebFlux can improve resource efficiency for high-concurrency I/O-bound work, but can be slower or more complex for CPU-bound or blocking workloads.
2. Throughput is completed work per time; latency is time per operation; concurrency is simultaneous in-flight work; resource utilization shows CPU, memory, threads, connections, and queues.
3. Model arrival rate, service time, payload size, dependency capacity, and SLO. Load test realistic traffic, calculate headroom, and size each bottleneck independently.
4. Event loops accept work, pools cap connections, databases cap concurrent queries, and downstream services impose their own limits. Excess capacity at one layer can overload the next.
5. Little's Law: average in-flight work L = arrival rate λ × average time W. It helps estimate concurrency, but only under stable-system assumptions.
6. Use traces, CPU/heap profiles, GC, network metrics, pool wait times, database query stats, and dependency latency to isolate the constrained resource.
7. Bound demand/concurrency, avoid unbounded buffering and collection, stream payloads, and set codec memory limits. Monitor heap and queue depth.
8. Use streaming codecs and DataBuffer/resource APIs, enforce size limits, and avoid converting streams to a single byte array or list.
9. More concurrency can hide I/O latency and improve throughput until a dependency or resource saturates; beyond that it increases queues, contention, and tail latency.
10. Enforce bounded in-flight requests, queues, and per-tenant quotas; reject excess work quickly and prioritize critical requests.
11. Scale stateless instances horizontally, but account for connection pools, database capacity, shared brokers, long-lived sessions, and load-balancer behavior.
12. Sticky sessions can simplify connection affinity but reduce balancing flexibility and complicate failover. Prefer shared event routing/state where possible.
13. Stop accepting new requests, mark the instance unready, allow bounded in-flight work to finish, close connections, and terminate within platform grace periods.
14. Set requests/limits based on measured CPU and memory, configure probes, and ensure autoscaling signals reflect actual saturation and latency.
15. Test normal, peak, burst, soak, and failure scenarios; validate SLOs, resource headroom, recovery, and graceful scale-out/in.

## 17. Configuration, deployment, and cloud-native operations – answers

1. Configure server limits, timeouts, codecs, pools, security, logging, tracing, database, clients, health, and graceful shutdown through externalized settings.
2. Keep environment-specific configuration outside the artifact and inject secrets from a secret manager or platform identity. Rotate secrets and restrict access.
3. Use typed configuration properties, validation, environment variables/config services, and minimal profiles. Avoid embedding credentials or production behavior in code.
4. Use a small supported JRE base image, non-root user, reproducible build, layered jar/image, vulnerability scanning, and resource-aware JVM settings.
5. Liveness indicates the process should be restarted if irrecoverably unhealthy; readiness indicates it can receive traffic; startup probes allow slow initialization before other probes apply.
6. Liveness should generally reflect local process health; readiness may include critical dependencies if serving traffic without them is unsafe. Avoid restart loops caused by transient dependency outages.
7. Stop accepting traffic, wait for in-flight requests within a configured grace period, close connections and pools, and ensure platform termination timeouts are aligned.
8. Active streams may be cut off. Clients need reconnect/replay support, and deployments need connection draining and adequate termination grace periods.
9. Choose based on platform fit, networking, scaling, observability, and operations. On App Service or Kubernetes, validate streaming support, proxy timeouts, health checks, and graceful shutdown.
10. Proxy idle/request timeouts can terminate streams even when the application remains healthy. Align ingress/gateway settings and use heartbeats where appropriate.
11. Terminate TLS at a trusted edge or end-to-end as required; use secure cipher/protocol policy and mTLS for sensitive service links.
12. Use managed identities/workload identity where possible, secret stores otherwise, least privilege, rotation, and audit. Never commit secrets to source control.
13. Blue/green shifts traffic between environments; canary gradually increases exposure; rolling replaces instances incrementally. Use health gates and fast rollback.
14. Deploy backward-compatible APIs and database changes using expand/migrate/contract. Ensure old and new versions can coexist during rollout.
15. Scale on CPU plus workload signals such as request concurrency, queue depth, latency, or consumer lag. Avoid scaling beyond database/dependency capacity.
16. Include compile, unit/integration/contract tests, security scans, image build, artifact promotion, deployment approvals, smoke tests, and rollback. Keep secrets out of pipeline logs.
17. Use versioned, repeatable migrations with backward-compatible rollout sequencing and backups. Avoid destructive schema changes while old application versions are active.
18. Define RTO/RPO, backups, replication, failover orchestration, DNS/traffic routing, data consistency, and regular recovery exercises.

## 18. API and microservice architecture decisions – answers

1. Split when independent business capability, ownership, scaling, release cadence, or fault isolation justifies distributed-system cost. Do not split solely by technical layer.
2. A modular monolith is often better when domain boundaries are evolving, team count is small, or distributed operations would outweigh independent deployment benefits.
3. Align services to business capabilities and data ownership. Keep high cohesion, explicit contracts, and avoid shared databases as an integration mechanism.
4. Gateway responsibilities may include routing, authentication, rate limits, TLS, and observability. Keep business logic and complex orchestration out unless deliberately designed.
5. Use synchronous REST for immediate query/command responses with clear latency needs; use messaging for decoupling, durable events, buffering, and asynchronous workflows.
6. Aggregate data within a service boundary, use bulk APIs, cache valid reference data, and avoid chatty per-record calls.
7. Use idempotency keys, request deduplication, stable resource identifiers, and conditional writes. Define retention and conflict behavior.
8. ETags/version fields support optimistic concurrency; clients send `If-Match`, and the server returns 412/409 when the resource changed.
9. Prefer additive changes, consumer-driven contracts, deprecation windows, versioned events, and usage telemetry before removal.
10. Define bounded page sizes, stable sorting, validated filters, and bulk limits. Avoid arbitrary query expressions and unbounded responses.
11. Prefer local transactions plus Outbox/Saga for cross-service workflows. Distributed two-phase commit is often operationally costly and tightly couples services.
12. Saga manages multi-step distributed workflows and compensation; Outbox reliably publishes events with local data changes; CQRS separates read/write models; event sourcing stores state changes as events. Use only when their complexity is justified.
13. Each service owns its data and exposes contracts/events. Other services consume APIs or events rather than directly querying its tables.
14. Enforce tenant context from trusted identity, isolate data access, apply per-tenant quotas, and audit cross-tenant access. Choose shared schema/database or stronger isolation based on risk.
15. State explicit SLOs and consistency requirements, then choose architecture that meets them with the lowest sustainable operational complexity.

## 19. Architecture scenarios and design exercises – model answer outlines

1. **High-throughput order API:** Validate and authorize; use idempotency key; persist order plus outbox in one transaction; publish asynchronously; make consumers idempotent; enforce quotas and monitor order latency/lag.
2. **Product aggregation API:** Fan out independent calls with bounded concurrency and per-dependency timeouts; enforce an overall deadline; return partial data only where contract allows; use circuit breakers and traces.
3. **Live tracking:** Use SSE for one-way updates or WebSocket for bidirectional interaction; broker events across instances; assign event IDs and replay cursors; authenticate subscriptions and drain connections gracefully.
4. **Large file processing:** Stream upload to object storage with size/type validation; enqueue a processing job; store status; process asynchronously with bounded concurrency; expose progress via polling/SSE.
5. **Legacy integration:** Encapsulate blocking JDBC/JPA behind an adapter; schedule on bounded elastic with concurrency/timeouts; measure pool saturation; migrate high-value paths to reactive drivers only when justified.
6. **Payment workflow:** Require idempotency key; persist payment state; use provider idempotency; record events via outbox; model pending/succeeded/failed states; reconcile ambiguous outcomes and compensate through Saga.
7. **Kafka processing:** Partition by customer key; bound concurrent processing; commit offsets after durable success; deduplicate; route poison events to DLQ; monitor lag and rebalance.
8. **Multi-tenant SaaS:** Validate tenant from signed identity claims; enforce tenant scope at service/repository boundaries; isolate secrets and quotas; audit access; test cross-tenant denial.
9. **Dependency outage:** Apply short timeout, bounded jittered retry for safe transient errors, circuit breaker and bulkhead; fallback only for optional capabilities; alert on SLO impact.
10. **Latency incident:** Confirm impact and deployment timeline; inspect p99 traces; compare event-loop, connection pool, DB, GC, and downstream metrics; mitigate by rollback/load shedding before root-cause fix.
11. **Memory growth:** Inspect heap trend, retained objects, buffers, caches, unbounded queues, `collectList`, and connection/session retention; capture heap dump and reproduce with soak test.
12. **Regional failure:** Use health-based traffic failover, replicated data with known RPO, idempotent replay, tested backup/restore, and clear split-brain prevention.
13. **Reactive migration:** Inventory blocking dependencies; benchmark baseline; migrate one endpoint/path at a time; isolate remaining blocking calls; compare SLOs and resource use; retain rollback path.
14. **Notifications:** Store event IDs and user subscriptions; use broker fan-out; authorize per channel; retain/replay a bounded history; handle duplicate delivery and reconnect.
15. **AI streaming:** Stream tokens/chunks; propagate disconnect cancellation; enforce tenant quotas and deadline; redact sensitive prompts/logs; persist only required audit/usage metadata.

## 20. Code review and debugging questions – answers

1. `.block()` waits synchronously and can block an event-loop thread, defeating non-blocking execution and risking starvation. Compose the publisher instead.
2. Internal `subscribe()` detaches work from the caller's lifecycle and error handling. Return the publisher so the framework controls subscription and cancellation.
3. Reactive methods must return a publisher, not null. Use `Mono.empty()` for no value and `Flux.empty()` for no elements.
4. Blocking inside `map` blocks the thread executing that operator. Use a reactive client or isolate the call on a bounded blocking scheduler.
5. Extract meaningful methods, compose with `zip`/`flatMap`, use domain types instead of tuple chains, and preserve explicit error/timeout behavior.
6. It can create excessive in-flight requests, queueing, and memory use. Bound concurrency and prefetch and respect downstream capacity.
7. It stores every item in memory and waits for completion. For unbounded streams it can exhaust heap; process incrementally or use bounded windows.
8. It can skip failures unpredictably and hide data loss. Prefer explicit per-item error handling, dead-letter outcomes, or terminating the stream when correctness requires it.
9. Retry may repeat a committed side effect after a lost response. Use idempotency keys and deduplication or query the operation's status.
10. It can leak one user's data to another subscriber or serve stale authorization-sensitive results. Scope caches by identity/tenant and define expiry/invalidation.
11. Shared mutable state creates races and makes execution order unpredictable. Prefer immutable values and state persisted through explicit operators.
12. A response body is typically one-shot. Decode it once, branch based on status before consumption, or buffer deliberately within a strict size limit.
13. Detached subscriptions, thread-local assumptions, or work outside the transaction publisher can escape the transaction. Keep participating operations composed in one transactional chain.
14. Scheduler hops break thread affinity, so MDC values may be missing or stale. Use Reactor Context and supported context propagation.
15. Use BlockHound, thread dumps, profilers, code search, and load tests; inspect event-loop stacks and isolate synchronous clients, JDBC, file I/O, and locks.

## 21. Leadership and solution-architect questions – answers

1. Assess workload, driver ecosystem, team skills, operational maturity, testing capability, and measurable need. Run a representative proof of concept before standardizing.
2. Explain that reactive systems can use resources efficiently but require disciplined composition, different debugging, and strict blocking boundaries. Quantify benefits and training/operational costs.
3. Require clear workload fit, non-blocking end-to-end path, supported integrations, SLO evidence, operational readiness, security, and a fallback plan.
4. Standardize publisher return types, no internal subscribe/block, bounded concurrency, error conventions, context propagation, timeouts, and testing patterns.
5. Provide approved adapters, static analysis/BlockHound tests, code review checklists, and explicit blocking boundaries with bounded schedulers.
6. Build shared starters/platform libraries for security, tracing, correlation, error mapping, WebClient, resilience, health, and configuration—but keep them configurable and avoid hidden magic.
7. Record context, requirements, options, decision, consequences, risks, and revisit triggers. Include measured evidence rather than preference.
8. Compare baseline and target throughput, p95/p99 latency, CPU/memory per request, error rate, concurrency, operational incidents, and delivery cost.
9. Provide progressive training, reference implementations, pair reviews, production simulations, and readiness gates before critical workloads migrate.
10. Compare requirements and measured results objectively. Select per service rather than mandating one stack for all workloads.
11. Potential debt includes complex pipelines, blocking bridges, immature driver support, hidden concurrency, and specialized operational skills. Track and reduce it explicitly.
12. Define user-centric SLIs such as successful request rate and latency percentiles, then set SLO targets and error budgets with business owners.
13. Start with a pilot, define measurable entry/exit criteria, migrate bounded slices, validate telemetry/performance, and retain a tested rollback strategy.
14. Evaluate maintenance activity, compatibility matrix, security response, transaction semantics, community/support, operational tooling, and exit strategy.
15. Reject WebFlux when the workload is CPU-bound or predominantly blocking, no measurable benefit exists, required integrations are unsuitable, or team/operations cannot support the complexity.

## 22. Quick comparison checklist – model decision answers

- **Spring MVC vs WebFlux:** Choose based on end-to-end I/O model, concurrency, streaming, ecosystem, team skills, and measured SLOs.
- **Annotated vs functional endpoints:** Choose the style that maximizes consistency and maintainability; both can implement reactive handlers.
- **Mono vs Flux:** Use Mono for zero/one result and Flux for zero/many; do not collect an unbounded Flux merely to simplify a response.
- **map vs flatMap:** Use map for synchronous value transformation and flatMap when the transformation returns another publisher.
- **flatMap vs concatMap:** Choose concurrent interleaving for throughput or sequential ordered processing for semantics.
- **publishOn vs subscribeOn:** Use publishOn to shift downstream processing; subscribeOn to control source subscription/execution.
- **parallel vs boundedElastic:** Use parallel for CPU-bound work and boundedElastic only for unavoidable blocking calls.
- **WebClient vs RestClient:** Use WebClient for reactive composition and RestClient for imperative synchronous flows.
- **JDBC/JPA vs R2DBC:** Choose mature blocking ORM or reactive SQL driver based on requirements, feature support, and blocking boundaries.
- **SSE vs WebSocket:** Choose SSE for one-way server events; WebSocket for bidirectional communication.
- **HTTP vs Kafka:** Choose HTTP for immediate request/response; Kafka for durable asynchronous event flows and decoupling.
- **Retry vs circuit breaker:** Retry handles selected transient failures; circuit breaker protects the system from repeatedly calling an unhealthy dependency.
- **Saga vs Outbox:** Saga coordinates multi-service workflow; Outbox makes local database changes and event publication reliable.
- **ThreadLocal vs Reactor Context:** Use Reactor Context for subscriber-scoped metadata across asynchronous thread changes.

## 23. Practical coding exercises – solution guidance

1. **Reactive CRUD:** Use WebFlux controller, service returning Mono/Flux, R2DBC repository, validation, transaction boundaries, and integration tests.
2. **Two endpoint styles:** Implement equivalent routes with `@RestController` and `RouterFunction`; compare readability, testing, and composition.
3. **Parallel aggregation:** Use `Mono.zip`, typed response mapping, bounded timeouts, and explicit partial-failure policy.
4. **Ordered processing:** Use `concatMap` for sequential processing or `flatMapSequential` for bounded concurrent work with ordered output.
5. **SSE:** Return `Flux<ServerSentEvent<T>>`, emit IDs/heartbeats, honor cancellation, and test reconnect/replay behavior.
6. **WebClient:** Configure bounded connection pool, TLS, timeouts, filters, typed error mapping, and mock-server tests.
7. **Resilience:** Add bounded retry with backoff/jitter and circuit breaker; test retryable/non-retryable failures and total deadline.
8. **Global errors:** Use `@RestControllerAdvice` for annotated controllers or an appropriate WebFlux exception handler; return a stable problem response and correlation ID.
9. **JWT:** Configure reactive resource server, issuer/audience validation, scope mapping, and endpoint/method authorization tests.
10. **R2DBC transaction:** Wrap composed database operations in `TransactionalOperator`; verify commit and rollback using a real test database.
11. **Kafka:** Process by key, persist deduplication state, commit offsets after success, and route exhausted records to DLQ.
12. **Tracing:** Configure Micrometer/OpenTelemetry, propagate trace context through WebClient, and assert trace continuity in integration tests.
13. **StepVerifier:** Cover value, empty completion, error, retry, demand, and cancellation signals.
14. **Blocking adapter:** Wrap a legacy call in `Mono.fromCallable`, schedule on bounded elastic, cap concurrency, and add timeout/metrics.
15. **Profiling:** Establish baseline, reproduce under load, find blocking calls/queues/allocations, change one factor, and compare p95/p99 and resource use.

## 24. Sample answer framework – worked example

**Question: Should a new high-concurrency aggregation API use WebFlux?**

- **Context:** Establish expected request rate, concurrency, p95/p99 latency, downstream latency, payload size, and availability target.
- **Options:** Compare MVC with synchronous clients, WebFlux with reactive clients, and an asynchronous/event-driven design if the workflow need not return immediately.
- **Decision:** Choose WebFlux only if the outbound clients and data access are non-blocking and the workload benefits from high concurrent I/O.
- **Design:** Use a thin controller, application service, typed downstream clients, bounded fan-out, explicit deadlines, and stable response contracts.
- **Failure handling:** Use per-dependency timeout, bounded retry for safe transient failures, circuit breaker, bulkhead, and a defined partial-response policy.
- **Security:** Validate JWT issuer/audience/scopes, enforce tenant authorization, and propagate only appropriate service credentials.
- **Operations:** Instrument request/dependency latency, pool saturation, event-loop behavior, errors, and traces; define SLO alerts and graceful shutdown.
- **Trade-offs:** WebFlux increases implementation and debugging complexity. If the dependency stack is blocking or load tests show no meaningful benefit, prefer MVC or isolate the blocking boundary.

## 25. Final preparation checklist – suggested evidence

For every checked item, prepare one concise explanation and one example from a project or lab:

- **Reactive Streams:** Draw the Publisher–Subscriber–Subscription lifecycle and explain demand/cancellation.
- **Mono/Flux:** Write a small pipeline and explain empty, error, completion, and cancellation.
- **WebFlux internals:** Trace one request through filters, handler mapping, handler, codecs, and Netty.
- **Blocking isolation:** Demonstrate a legacy blocking call safely isolated and measured.
- **Streaming APIs:** Implement SSE with event IDs and reconnect behavior; explain when WebSocket is justified.
- **WebClient:** Demonstrate connection limits, timeouts, error mapping, and bounded retry.
- **Reactive persistence:** Show R2DBC transaction behavior and explain why JPA is not reactive.
- **Messaging:** Draw Kafka partitioning, offset handling, idempotency, DLQ, and Outbox.
- **Security:** Demonstrate JWT validation, scope mapping, and tenant isolation tests.
- **Resilience:** Explain deadline budgets and how retries, circuit breakers, and bulkheads interact.
- **Testing:** Show StepVerifier and WebTestClient tests, including cancellation and error cases.
- **Observability:** Show a trace across inbound HTTP, WebClient, database, and Kafka.
- **Cloud operations:** Explain probes, shutdown, scaling, deployment strategy, and recovery.
- **Architecture judgment:** Give two examples where WebFlux is a good fit and one where MVC is the better choice.
