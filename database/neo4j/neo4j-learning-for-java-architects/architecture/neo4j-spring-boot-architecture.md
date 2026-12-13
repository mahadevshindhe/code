# Neo4j + Spring Boot Application Architecture

How the **Customer Relationship Graph Service** (`spring-boot-project/`) is structured, and why.

## Layers

```mermaid
graph TB
    subgraph web [web]
        CC[CustomerController]
        PC[ProductController]
        UC[UseCaseController]
        GEH[GlobalExceptionHandler]
    end
    subgraph service [service]
        CS[CustomerService<br/>CRUD]
        CGS[CustomerGraphService<br/>traversals]
        PS[ProductService]
        OS[OrderService]
        UQS[UseCaseQueryService]
    end
    subgraph repository [repository]
        CR[CustomerRepository]
        PR[ProductRepository]
        CAR[CategoryRepository]
        OR[OrderRepository]
    end
    subgraph domain [domain - @Node / @RelationshipProperties]
        CU[Customer] --- AD[Address]
        OD[Order] --- OL[OrderLine] --- PD[Product] --- CA[Category]
    end
    dto[dto - records] -.-> web
    CC --> CS & CGS
    PC --> PS & OS
    UC --> UQS
    CS --> CR
    CGS --> CR
    CGS --> NC[Neo4jClient]
    PS --> PR & CAR & NC
    OS --> OR & PR & CS
    UQS --> NC
    repository --> domain
    CFG[config/SchemaInitializer] --> NC
```

| Package | Responsibility | Rules |
|---|---|---|
| `web` | HTTP, validation, status codes | Only DTOs in and out; no Cypher |
| `dto` | Request/response records with Bean Validation | Static `from(entity)` mappers |
| `service` | Use cases and transaction boundaries (`@Transactional`) | One public method = one transaction |
| `repository` | Entity persistence; custom `@Query` that returns entities | No business logic |
| `domain` | `@Node` entities, `@RelationshipProperties` | Map only aggregate-internal relationships |
| `usecases` | Analytical queries returning maps | Same Cypher as `use-cases/*/queries.cypher` |
| `config` | Idempotent schema creation | Constraints before data |
| `exception` | Domain exceptions and RFC 9457 mapping | 404/409/400 |

## Key design decisions

### 1. Aggregates decide what is mapped

SDN loads and saves the **whole mapped subgraph** of an entity. Mapping is therefore an *aggregate design* decision (in the DDD sense):

| Relationship | Mapped? | Why |
|---|---|---|
| `Customer -LIVES_AT-> Address` | yes, on Customer | Address belongs to the customer aggregate |
| `Order -CONTAINS{quantity}-> Product` | yes, on Order (`OrderLine`) | Lines are part of the order aggregate |
| `Customer -PLACED-> Order` | yes, from the **Order** side (INCOMING) | Loading a customer must not load their order history |
| `Customer -FRIEND_OF- Customer` | **no** | A self-referencing collection would load the whole connected network; handled by Cypher |
| `Product -BELONGS_TO-> Category` | yes, on Product | Small and needed for display |

### 2. Two query styles

- **Entities** go through repositories (`findFriends` returns `List<Customer>`).
- **Projections, scores, paths** go through `Neo4jClient` with explicit mapping to records (`NetworkMember`, `Recommendation`).

This avoids forcing analytical results into entity shapes, and avoids accidental writes through entity state.

### 3. IDs

Every entity uses `@GeneratedValue(UUIDStringGenerator.class)`, or a business key in the seed data. Neo4j internal ids (`elementId`) are never exposed: they can be reused after a delete.

### 4. Schema at startup

`SchemaInitializer` (an `ApplicationRunner`) runs `CREATE CONSTRAINT ... IF NOT EXISTS`. It is idempotent and therefore safe in every environment and in every Testcontainer. Larger teams move this to a versioned migration tool (neo4j-migrations / Liquibase-Neo4j). See ADR-005.

### 5. Errors

| Exception | HTTP |
|---|---|
| `NotFoundException` | 404 |
| `MethodArgumentNotValidException`, `HandlerMethodValidationException`, `IllegalArgumentException` | 400 |
| `DataIntegrityViolationException` (uniqueness constraint) | 409 |
| `OptimisticLockingFailureException` (`@Version`) | 409 |

### 6. Configuration and secrets

`application.yml` imports `../.env` as properties (`spring.config.import: optional:file:../.env[.properties]`), so local development has **one** password source, shared with Docker Compose. In any deployed environment the same keys come from real environment variables or a secret store (Vault, Kubernetes Secrets, Azure Key Vault). The `.env` import is `optional`.

## Runtime view

See [diagrams/README.md, section 4](diagrams/README.md#4-request-flow-from-rest-api-to-neo4j) for the full sequence: one HTTP request leads to one Spring transaction, which borrows one pooled Bolt connection and runs N Cypher statements.

## Observability hooks

- `/actuator/health` includes a Neo4j indicator (server version, edition, database).
- Driver pool metrics are off by default. To publish them to Micrometer, enable them with a `ConfigBuilderCustomizer` bean: `builder -> builder.withDriverMetrics().withMetricsAdapter(MetricsAdapter.MICROMETER)`. Then watch pool usage and acquisition time.
- `logging.level.org.springframework.data.neo4j.cypher=DEBUG` logs every generated statement. Keep it at INFO in production: it logs query text, and at DEBUG parameters too.
- SDN logs **Cypher notifications** (for example `CartesianProduct` warnings) under `org.springframework.data.neo4j.cypher.performance`. Our `linkFriends` triggers one on purpose: matching two unrelated nodes *is* a cartesian product of 1x1.
