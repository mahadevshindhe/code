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
