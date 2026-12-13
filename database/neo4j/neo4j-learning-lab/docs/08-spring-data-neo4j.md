# 08: Spring Data Neo4j

## 1. What is it?

**Spring Data Neo4j (SDN)** maps Java objects to graph nodes and relationships, provides repositories, and integrates Neo4j with Spring's transaction management. Since SDN 6 it is built directly on the official Neo4j Java Driver; the old Neo4j-OGM is gone. This project uses **SDN 7.5.13** (managed by Spring Boot 3.5.16) with **driver 5.28.13**.

## 2. Why do we need it?

It gives Spring developers familiar abstractions (repositories, `@Transactional`, auditing, projections) and removes the mapping boilerplate. `Neo4jClient` still gives you full Cypher where object mapping does not fit.

## 3. How does it work internally?

```mermaid
graph TB
    REPO[Repository proxy] --> TPL[Neo4jTemplate]
    TPL --> MC[Neo4jMappingContext<br/>reads @Node/@Relationship metadata]
    TPL --> CDSL[Cypher-DSL<br/>generates statements]
    TPL --> NC[Neo4jClient]
    NC --> TXM[Neo4jTransactionManager<br/>binds a driver Transaction to the thread]
    TXM --> DRV[Driver]
```

- **Load:** SDN generates a query that fetches the entity and its **whole mapped subgraph**, using pattern comprehensions (single query) or cascading queries for cyclic models.
- **Save:** SDN writes the node, then **synchronises** the mapped relationships: it creates the missing ones and **deletes relationships of mapped types that are no longer in the object**.
- **Identity:** `@Id` plus an optional `@GeneratedValue`. `isNew` detection uses the version or id null-ness.
- **Transactions:** repository calls join the surrounding `@Transactional`. Without one, each repository call is its own transaction.

## 4. Important concepts

| Annotation / API | Purpose | In this repo |
|---|---|---|
| `@Node("Customer")` | Entity with a label | all domain classes |
| `@Id @GeneratedValue(UUIDStringGenerator.class)` | Business UUID | all entities |
| `@Version` | Optimistic locking | `Customer` |
| `@Relationship(type, direction)` | Mapped relationship | `Customer.address`, `Order.lines`, `Order.customer` (INCOMING) |
| `@RelationshipProperties` + `@RelationshipId` + `@TargetNode` | Relationship with properties | `OrderLine` |
| `Neo4jRepository<T, ID>` | CRUD + paging + derived queries | 4 repositories |
| `@Query` | Custom Cypher returning entities or scalars | `findFriends`, `linkFriends`, ... |
| `Neo4jClient` | Fluent arbitrary Cypher with mapping | `CustomerGraphService`, `UseCaseQueryService` |
| `Neo4jTemplate` | Programmatic entity operations | (not needed here) |
| Projections | Interface/DTO projections to load less | exercise in Lab 08 |

## 5. Architecture explanation

See [architecture/neo4j-spring-boot-architecture.md](../architecture/neo4j-spring-boot-architecture.md). The core principle: **mapped relationships = aggregate boundary**.

## 6. Real-world use cases

- CRUD-heavy microservices on a graph: repositories.
- Recommendation and analytics endpoints: `Neo4jClient` with record mapping.
- Event-driven ingestion: `Neo4jClient` with `UNWIND $batch MERGE ...`.

## 7. Comparison with JPA / Hibernate

| JPA | SDN |
|---|---|
| `@Entity`, `@Table` | `@Node` |
| `@OneToMany`, `@ManyToOne` | `@Relationship(direction)` |
| `@Embeddable` join entity | `@RelationshipProperties` |
| Lazy loading, proxies | **No lazy loading**: the mapped subgraph is loaded eagerly. Design aggregates small |
| Persistence context, dirty checking | **No dirty checking**: you call `save()`, which writes the full entity |
| JPQL / Criteria | Derived queries, `@Query` Cypher, Cypher-DSL |
| `EntityManager.createNativeQuery` | `Neo4jClient` |

## 8. Java and Spring Boot implementation

**Entity with a relationship and optimistic locking**

```java
@Node("Customer")
public class Customer {
    @Id @GeneratedValue(UUIDStringGenerator.class) private String id;
    private String name;
    private String email;
    @Version private Long version;
    @Relationship(type = "LIVES_AT", direction = Relationship.Direction.OUTGOING)
    private Address address;
}
```

**Repository**

```java
public interface CustomerRepository extends Neo4jRepository<Customer, String> {
    Optional<Customer> findByEmail(String email);

    @Query("""
            MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)
            OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
            RETURN f, collect(r), collect(a) ORDER BY f.name
            """)
    List<Customer> findFriends(String id);
}
```

**Neo4jClient with a record**

```java
neo4jClient.query(NETWORK_QUERY.formatted(depth))
        .bindAll(Map.of("id", id))
        .fetchAs(NetworkMember.class)
        .mappedBy((types, row) -> new NetworkMember(row.get("id").asString(), row.get("name").asString(),
                row.get("distance").asLong()))
        .all();
```

**Configuration**: `application.yml` (`spring.neo4j.*`). Everything else is auto-configured. See [Lab 04](../labs/lab-04-spring-boot-integration/README.md).

## 9. Best practices

- Map only relationships inside the aggregate. Navigate the rest with queries.
- Always load before you save when the entity has mapped relationships. A partially populated object deletes relationships.
- Return DTOs from services. Keep entities internal.
- Use `Neo4jClient` for scores, paths and projections.
- Turn on `org.springframework.data.neo4j.cypher=DEBUG` while developing.

## 10. Common mistakes

- Self-referencing collections (`Set<Customer> friends`), which load the whole network.
- Creating an entity with `new` plus an existing id and saving it, which wipes the relationships it does not know about.
- Nodes created by scripts without a `version` property when the entity uses `@Version`: SDN treats them as new and tries `CREATE`, hitting a constraint violation. (The seed data sets `version: 0` for this reason.)
- Expecting lazy loading.

## 11. When should a Solution Architect use it?

SDN for standard Spring services with a clear aggregate model. The plain driver (or `Neo4jClient` only) for ingestion pipelines, analytics services, or when the domain is more "query results" than "entities".

## 12. Interview questions

1. What does SDN do to relationships when you `save()` an entity?
2. Why is there no lazy loading, and what does that imply for modeling?
3. `@Query` vs `Neo4jClient`: when do you use each?
4. How does SDN detect whether an entity is new?
5. How do repository calls participate in `@Transactional`?
