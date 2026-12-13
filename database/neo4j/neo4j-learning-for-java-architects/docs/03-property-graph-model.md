# 03: The Property Graph Model

## 1. What is it?

The **labeled property graph** (LPG) is Neo4j's data model:

- **Nodes** have zero or more **labels** (`:Customer`, `:Component:Service`) and **properties**.
- **Relationships** have exactly **one type** (`:PLACED`), exactly **one direction**, a start node, an end node, and **properties**.
- **Properties** are key-value pairs. Values are scalars (string, integer, float, boolean), temporal types, spatial points, or homogeneous lists of these. Nested maps are not allowed as property values.

## 2. Why do we need it?

It maps almost directly onto how people sketch domains on a whiteboard: circles and arrows. The model you draw is the model you store, with no translation into tables and join tables.

## 3. How does it work internally?

Labels are stored as token ids on the node record (and indexed by the built-in label lookup index). A relationship type is a token id on the relationship record. Properties live in the property store, chained from the owning node or relationship. A label lookup (`MATCH (c:Customer)`) uses the token lookup index. A property lookup uses a range, text or other index ([07](07-indexes-and-constraints.md)).

## 4. Important concepts

### Schema-optional

Neo4j does not require a schema. You can add a label, a property or a relationship type at any time without DDL. Two `Customer` nodes may have different properties. Constraints and indexes are the **optional** schema you add for integrity and speed:

```cypher
CREATE CONSTRAINT customer_email IF NOT EXISTS FOR (c:Customer) REQUIRE c.email IS UNIQUE;
```

Schema-optional is not schema-less: **the application owns the schema**. In this project that is the `@Node` classes plus `SchemaInitializer`.

### Labels: roles, not just types

A node may have several labels. Use them for **classification you filter on**:

```cypher
(:Component:Service {name:'payment-service'})   // queried as :Component or :Service
(:Customer:Vip)                                  // a segment, without a 'tier' property scan
```

### Relationship types and direction

- Each relationship type should be a **verb** in UPPER_SNAKE_CASE: `PLACED`, `BELONGS_TO`, `LIVES_AT`.
- Every relationship is stored with a direction. Choose the natural reading direction.
- If the meaning is symmetric (FRIEND_OF), store it **once** and query with `-[:FRIEND_OF]-`. Never store both directions.

### Properties on relationships

Relationships carry facts about the connection: `CONTAINS {quantity}`, `SUPPLIES {leadTimeDays}`, `SENT {amount, at}`. That removes the need for most join tables.

### Data types

| Cypher type | Java (driver) | Note |
|---|---|---|
| `INTEGER` | `long` | 64-bit |
| `FLOAT` | `double` | No decimal type. Store money as integer minor units (cents) |
| `STRING` | `String` | |
| `BOOLEAN` | `boolean` | |
| `DATE`, `DATETIME`, `LOCAL DATETIME`, `DURATION` | `java.time.*` | SDN maps `Instant`, `LocalDate`, ... |
| `POINT` | `org.neo4j.driver.types.Point` | WGS-84 or Cartesian |
| `LIST<T>` | `List<T>` | Homogeneous |

`null` is not stored: setting a property to null removes it.

## 5. Architecture explanation

```mermaid
graph LR
    C(("Customer<br/>{id:'c1', name:'Alice'}")) -- "PLACED" --> O(("Order<br/>{id:'o1', orderedAt}"))
    O -- "CONTAINS {quantity:1}" --> P(("Product<br/>{sku, name, price}"))
```

## 6. Real-world use cases

Multi-labelling for polymorphism (`:Component:Library`), relationship properties for weights and time (`SENT {amount, at}`), and temporal versioning via `validFrom`/`validTo` on relationships (BOMs, org charts).

## 7. Comparison with RDBMS

| Relational | Property graph |
|---|---|
| Table | Label |
| Row | Node |
| Column | Property |
| FK | Relationship |
| Join table | Relationship (with properties) |
| Polymorphic table / inheritance | Multiple labels |
| `NULL` column | Absent property |

## 8. Java and Spring Boot implementation

```java
@Node("Customer")                    // label
public class Customer {
    @Id @GeneratedValue(UUIDStringGenerator.class) private String id;
    private String name;             // property
    @Relationship(type = "LIVES_AT") // relationship type, OUTGOING by default
    private Address address;
}

@RelationshipProperties             // relationship WITH properties
public class OrderLine {
    @RelationshipId private String id;
    private int quantity;
    @TargetNode private Product product;
}
```

Additional labels on an entity: `@Node({"Component", "Service"})`, or `@DynamicLabels Set<String> labels`.

## 9. Best practices

- Labels are PascalCase nouns. Relationship types are UPPER_SNAKE verbs. Properties are camelCase.
- One concept, one label. Avoid label explosion (`:Customer2024`).
- Keep large blobs (PDFs, images) outside the graph. Store a URI.

## 10. Common mistakes

- Generic relationships (`:RELATED_TO {type:'friend'}`) hide the semantics and defeat type-based filtering.
- Storing both directions of a symmetric relationship.
- Encoding relationships as id-list properties (`friendIds: ['c2','c3']`).
- Using `FLOAT` for money.

## 11. When should a Solution Architect use it?

The LPG fits application data with rich, typed relationships. Choose RDF / triple stores when ontology reasoning, linked open data and standard vocabularies (OWL, SKOS) are core requirements.

## 12. Interview questions

1. What is the difference between a label and a property?
2. How do you model a many-to-many relationship that has attributes?
3. Why store a symmetric relationship once, and how do you query it?
4. What does "schema-optional" mean for governance?
5. How would you model polymorphism in Neo4j?
