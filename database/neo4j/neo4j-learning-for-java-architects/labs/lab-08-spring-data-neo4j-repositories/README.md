# Lab 08: Spring Data Neo4j Repositories

**Goal:** understand what `Neo4jRepository` gives you, how derived queries work, how relationships with properties map, and where SDN's object mapping stops being the right tool.
**Time:** 60 minutes. **Prerequisite:** Lab 05. **Reference:** [docs/08](../../docs/08-spring-data-neo4j.md).

## Three levels of abstraction

| Level | API | Use it for |
|---|---|---|
| Repository | `CustomerRepository extends Neo4jRepository<Customer, String>` | CRUD, derived finders, custom `@Query` returning entities |
| Template | `Neo4jTemplate` | Programmatic entity operations, projections, without a repository interface |
| Client | `Neo4jClient` | Any Cypher, any result shape (scores, paths, maps); still takes part in Spring transactions |

The project uses the repository for entities, and `Neo4jClient` for analytical results (`CustomerGraphService`, `ProductService.related`, `UseCaseQueryService`).

## 1. Built-in and derived methods

```java
public interface CustomerRepository extends Neo4jRepository<Customer, String> {
    Optional<Customer> findByEmail(String email);      // derived from the method name
}
```

`findByEmail` is turned into approximately:

```cypher
MATCH (customer:`Customer`) WHERE customer.email = $email
OPTIONAL MATCH (customer)-[__sr__:`LIVES_AT`]->(__srn__:`Address`)
RETURN customer{.email, .id, .name, .version, __nodeLabels__: labels(customer), __elementId__: elementId(customer),
       Customer_LIVES_AT_Address: [(customer)-[:LIVES_AT]->(customer_address:Address) | customer_address{...}]}
```

SDN loads the **whole mapped subgraph** of an entity. That is why `Customer` does *not* map `FRIEND_OF`: a self-referencing collection would load the entire connected social network.

## 2. Relationship with properties

```java
@RelationshipProperties
public class OrderLine {
    @RelationshipId private String id;
    private int quantity;
    @TargetNode private Product product;
}

@Node("Order")
public class Order {
    @Relationship(type = "PLACED", direction = INCOMING) private Customer customer;
    @Relationship(type = "CONTAINS") private List<OrderLine> lines;
}
```

`OrderService.place()` saves a whole aggregate (Order, its CONTAINS relationships with quantities, and the PLACED link) with one `orders.save(...)` call.

## 3. Mapping rules worth knowing

| Topic | Rule |
|---|---|
| IDs | Prefer `@Id @GeneratedValue(UUIDStringGenerator.class) String id`, or an assigned business key. Do not use internal ids in APIs |
| `save()` semantics | SDN writes the entity **and all mapped relationships**. Relationships of mapped types that are missing from the object are **deleted**. Load the full aggregate before saving |
| Unmapped types | Never touched by `save()` (FRIEND_OF, PLACED from the Customer side) |
| `@Version` | Optimistic locking: `OptimisticLockingFailureException` on concurrent update, mapped to 409 |
| Immutability | Records and `@PersistenceCreator` constructors are supported; this project keeps simple classes for readability |
| Projections | Interface or DTO projections reduce what is loaded: `List<CustomerNameOnly> findByNameStartingWith(String p)` |

## 4. Watch it

```yaml
# application.yml
logging.level.org.springframework.data.neo4j.cypher: DEBUG
```

Call `GET /api/customers/c1` and `POST /api/orders` (see [Lab 13](../lab-13-rest-api-integration/README.md)), then read the generated statements in the console.

## 5. Tests that pin the behaviour

`src/test/java/.../repository/CustomerRepositoryIT.java` uses `@DataNeo4jTest`, a slice with only Neo4j beans plus a Testcontainers Neo4j. It covers:

- `derivedQueryFindsByEmail`
- `findFriendsIgnoresStoredDirectionAndMapsAddress`
- `commonFriends`
- `linkFriendsIsIdempotentAndReportsMissingNodes`
- `savingCustomerKeepsUnmappedRelationships`

```powershell
cd spring-boot-project
mvn verify "-Dit.test=CustomerRepositoryIT" "-Dtest=skip" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## Exercise

Add `List<Customer> findByAddressCity(String city)` to `CustomerRepository`, which is derived *across* the LIVES_AT relationship. Write a test in `CustomerRepositoryIT` that expects `[Alice, Bob]` for London.

## Checkpoint

- [ ] You can explain why `FRIEND_OF` is not a mapped field
- [ ] You know what `save()` does to mapped relationships
