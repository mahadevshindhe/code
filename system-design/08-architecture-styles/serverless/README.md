# Serverless

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Serverless means **the cloud provider runs the servers and you pay per use**. You deploy code or containers; the platform provisions, scales (to zero and back) and patches the machines.

Two families:

| Family | What you deploy | Examples |
|---|---|---|
| **FaaS (Functions as a Service)** | A function triggered by an event | AWS Lambda, Azure Functions, Google Cloud Run functions |
| **Serverless containers** | A container image serving HTTP or jobs | Google Cloud Run, AWS Fargate / App Runner, Azure Container Apps |
| **BaaS (Backend as a Service)** | Nothing: you use managed services directly | DynamoDB, S3, SQS, Cognito, Firebase |

```mermaid
flowchart LR
    U["Client"] --> APIGW["API Gateway"]
    APIGW --> F1["λ createOrder"]
    F1 --> DDB[("DynamoDB")]
    DDB -->|"stream"| F2["λ onOrderChange"]
    F2 --> SNS{{"SNS / EventBridge"}}
    SNS --> SQS["SQS queue"]
    SQS --> F3["λ sendEmail"]
    S3[("S3 upload")] -->|"object created"| F4["λ makeThumbnail"]
    CRON["Scheduler"] --> F5["λ nightlyReport"]
```

### Defining properties

| Property | Consequence |
|---|---|
| **No server management** | No OS patching or capacity planning |
| **Event-triggered** | Functions run on HTTP calls, queue messages, file uploads, DB changes, timers |
| **Scale to zero, scale out automatically** | Idle costs nothing; bursts spawn many instances |
| **Pay per request/duration** | Cost proportional to use; can be very cheap or very expensive |
| **Stateless and short-lived** | State goes to managed storage; runs have time limits (Lambda: 15 min) |

## 2. Why It Matters for an Architect

- **Operational cost drops for spiky or low traffic.** A webhook handler that runs 1,000 times a day costs almost nothing and needs no on-call for servers.
- **Architecture becomes event-driven by default.** Functions glue managed services together; most logic is "when X happens, do Y" (see [Event-Driven Architecture](../../06-messaging-and-streaming/event-driven-architecture)).
- **Cost model flips.** At steady high load, per-request pricing can exceed reserved containers or VMs. Run the numbers ([Cost Estimation](../../16-architect-practice/cost-estimation)).
- **Constraints shape the design:** cold starts, execution time limits, concurrency limits, connection limits on relational databases, and vendor-specific triggers.
- **Vendor lock-in is real** but mostly in the triggers and managed services, not the function code. Keep business logic in plain Java behind a thin handler.

## 3. Scenario: Function Lifecycle and Cold Starts

```mermaid
sequenceDiagram
    participant E as Event
    participant P as Platform
    participant I as New instance
    participant W as Warm instance
    E->>P: request 1
    P->>I: download code, start JVM, run init (cold start)
    I-->>P: response (slow: 1–10 s for plain JVM + Spring)
    E->>P: request 2 (shortly after)
    P->>W: reuse instance (warm)
    W-->>P: response (ms)
    Note over P,W: idle for minutes → instance frozen and removed
```

Cold starts are the main Java concern. Options:

| Technique | Effect | Cost |
|---|---|---|
| **AWS Lambda SnapStart** | Snapshot of initialised JVM restored on start; sub-second | Must handle uniqueness/secrets restored from snapshot (CRaC hooks) |
| **GraalVM native image** | Starts in tens of ms, low memory | Longer builds, reflection config, some libraries unsupported |
| **Lightweight framework** | Quarkus, Micronaut, or plain handler without Spring context | Less Spring ecosystem |
| **Provisioned concurrency / min instances** | Keeps N instances warm | Pay for idle, losing part of the benefit |
| **Smaller package** | Less to load | Dependency hygiene |
| **Initialise in the constructor/static** | Reused across warm invocations | Cold start includes it, warm calls are fast |

## 4. Scenario: Common Patterns

| Pattern | Flow | Use for |
|---|---|---|
| **API backend** | API Gateway → function → DynamoDB | Low/variable traffic APIs |
| **Queue worker** | SQS → function (batch) → DB | Background jobs with automatic scaling |
| **File processing** | S3 upload → function → S3 | Thumbnails, virus scans, parsing |
| **Change data capture** | DynamoDB stream → function → search index | Keeping read models in sync |
| **Scheduled jobs** | Scheduler → function | Reports, cleanups |
| **Workflow** | Step Functions orchestrating functions | Multi-step processes with retries and compensations ([Saga](../../07-distributed-systems/saga-pattern)) |
| **Fan-out** | SNS/EventBridge → many queues → functions | One event, several independent reactions |

```mermaid
flowchart LR
    SF["Step Functions<br/>OrderWorkflow"] --> R["λ reserveStock"]
    R --> C["λ chargeCard"]
    C -->|"success"| S["λ ship"]
    C -->|"failure"| RL["λ releaseStock"]
```

## 5. Scenario: Pitfalls Specific to Serverless

| Pitfall | Why | Fix |
|---|---|---|
| **Database connection storm** | 1,000 concurrent functions each open a Postgres connection | RDS Proxy / PgBouncer, DynamoDB, Data API, or cap concurrency |
| **Retries cause duplicates** | Async triggers retry on failure; queues deliver at least once | [Idempotent](../../07-distributed-systems/idempotency) handlers, dedupe keys |
| **Poison messages** | A failing message retried forever | Dead-letter queue, max receive count, partial batch failure reporting |
| **Downstream overload** | Platform scales faster than your legacy API | Reserved concurrency limits, queue as buffer |
| **Timeouts** | Hard execution limit | Split work, use a queue or workflow, or move to containers |
| **Recursive triggers** | Function writes to the S3 bucket that triggers it | Separate buckets/prefixes, recursion detection |
| **Observability gaps** | Many tiny functions, async hops | Structured logs with correlation id, X-Ray/OpenTelemetry |
| **Local testing** | Triggers are cloud services | Keep logic in plain classes; LocalStack, SAM local for integration |

## 6. Scenario: When to Choose Serverless

```mermaid
flowchart TB
    Q1{"Traffic spiky,<br/>low or unpredictable?"} -->|yes| Q2{"Each unit of work<br/>under ~15 min?"}
    Q1 -->|"no: steady high load"| CT["Containers / K8s<br/>(cheaper at scale)"]
    Q2 -->|yes| Q3{"Latency-sensitive<br/>with JVM cold starts?"}
    Q2 -->|no| CT2["Containers, batch, or workflow"]
    Q3 -->|"no, or SnapStart/native OK"| FAAS["FaaS"]
    Q3 -->|"yes, strict p99"| SC["Serverless containers<br/>with min instances"]
```

Serverless containers (Cloud Run, Fargate, Container Apps) are often the best fit for Spring Boot: normal app, normal tests, request-based scaling, scale to zero optional.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| FaaS vs containers | No servers, per-use cost, auto-scale; cold starts, limits, lock-in | Full control, steady-load cost efficiency; you run the cluster |
| FaaS vs serverless containers | Finest granularity, native triggers | Normal web apps, longer requests, portable images |
| One function per endpoint vs one per service ("Lambdalith") | Fine-grained permissions and scaling; many deployables | Fewer cold starts, simpler deploys; coarser permissions |
| JVM vs native image | Full ecosystem, slower start | Fast start, build complexity |
| Provisioned concurrency | Predictable latency, pay for idle | Lowest cost, cold starts |
| Managed services everywhere | Least ops | Deepest lock-in |

## 8. Anti-patterns

- **Function chains calling functions synchronously** (paying for both while one waits).
- **Long-running work in functions,** retried after timeouts.
- **Relational DB without a proxy** at high concurrency.
- **Business logic tangled with the handler and SDK types,** making it untestable and unportable.
- **Ignoring cost at scale** because "serverless is cheap".
- **No dead-letter queue** on async triggers.
- **Shared mutable state in `/tmp` or static fields** assumed to persist between invocations.
- **Hundreds of functions with no naming, ownership or IaC.**

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Portable function model | Spring Cloud Function (`Function<I,O>` beans with AWS/Azure/GCP adapters) |
| Plain Lambda | AWS Lambda Java runtime, `aws-lambda-java-events` |
| Fast start | Lambda SnapStart (CRaC), GraalVM native image (`spring-boot` AOT), Quarkus, Micronaut |
| Serverless containers | Cloud Run, AWS App Runner/Fargate, Azure Container Apps |
| Infra as code | AWS SAM, CDK, Serverless Framework, Terraform |
| Local testing | LocalStack, SAM CLI, Testcontainers LocalStack module |
| Utilities | Powertools for AWS Lambda (Java): logging, tracing, idempotency, batch |

```java
// Spring Cloud Function: business logic is a plain Function bean, portable across clouds.
@SpringBootApplication
public class ThumbnailApp {

    @Bean
    public Function<ImageUploaded, ThumbnailCreated> makeThumbnail(ImageService images) {
        return event -> images.thumbnail(event.bucket(), event.key());
    }
}
```

```java
// Plain Lambda handler: thin adapter, logic elsewhere, idempotent processing, partial batch failures.
public class OrderQueueHandler implements RequestHandler<SQSEvent, SQSBatchResponse> {
    private static final OrderProcessor PROCESSOR = OrderProcessor.create();  // init once per instance

    @Override
    public SQSBatchResponse handleRequest(SQSEvent event, Context ctx) {
        List<SQSBatchResponse.BatchItemFailure> failures = new ArrayList<>();
        for (SQSEvent.SQSMessage m : event.getRecords()) {
            try {
                PROCESSOR.process(m.getMessageId(), m.getBody());              // dedupes on messageId
            } catch (Exception e) {
                failures.add(new SQSBatchResponse.BatchItemFailure(m.getMessageId())); // only this one retried
            }
        }
        return new SQSBatchResponse(failures);
    }
}
```

## 10. Design Checklist

- [ ] Traffic shape and cost compared against containers at expected and peak load
- [ ] Cold-start budget defined; SnapStart, native image or min instances chosen accordingly
- [ ] Every async trigger has a DLQ and a max retry count
- [ ] Handlers idempotent; duplicates expected
- [ ] Concurrency limits protect downstream systems; DB access through a proxy
- [ ] Business logic in plain classes, handlers thin
- [ ] Correlation ids, structured logs and tracing across async hops
- [ ] All functions, permissions and triggers defined in IaC with least-privilege roles

---

## 11. Interview Questions

1. **What is serverless?**
   A model where the provider manages servers and scaling, code runs on events, scales to zero, and you pay per use.

2. **FaaS vs BaaS vs serverless containers?**
   FaaS runs your functions; BaaS is managed services used directly; serverless containers run your images with request-based scaling.

3. **What is a cold start and how do you reduce it for Java?**
   Latency to create a new instance and initialise the runtime. Use SnapStart, GraalVM native images, lighter frameworks, smaller packages or provisioned concurrency.

4. **When is serverless a bad fit?**
   Steady high load (cost), long-running work, strict low latency with heavy runtimes, or workloads needing local state or many DB connections.

5. **How do you handle retries and duplicates?**
   Idempotent handlers keyed on message/request id, DLQs, partial batch failure reporting.

6. **How do you connect Lambdas to a relational database at scale?**
   Through a connection proxy (RDS Proxy, PgBouncer) and concurrency limits, or choose a database with an HTTP/serverless-friendly connection model.

7. **How do you limit lock-in?**
   Keep business logic in plain code behind thin handlers, use portable abstractions (Spring Cloud Function, containers), and define infrastructure as code.

---

## 12. References

- Mike Roberts, *Serverless Architectures* (martinfowler.com, 2018)
- AWS, *Serverless Applications Lens* (Well-Architected Framework)
- AWS Lambda documentation, *SnapStart* and *Best practices*
- Spring Cloud Function reference documentation
- Jonas et al., *Cloud Programming Simplified: A Berkeley View on Serverless Computing* (2019)
- Yan Cui, *Serverless Architectures on AWS* (2nd ed.)
