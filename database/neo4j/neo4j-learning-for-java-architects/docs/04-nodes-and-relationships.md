# 04: Nodes and Relationships in Practice

## 1. What is it?

The concrete mechanics of creating, connecting, updating and removing nodes and relationships, and the rules Neo4j enforces about them.

## 2. Why do we need it?

Most data bugs in graph projects are relationship bugs: duplicates from `CREATE` instead of `MERGE`, wrong directions, or orphaned nodes. Knowing the rules prevents them.

## 3. How does it work internally?

- Creating a relationship needs both end nodes to exist. It writes one relationship record and links it into **both** nodes' relationship chains, so both nodes are write-locked during the transaction.
- A node cannot be deleted while it has relationships, because **Neo4j never allows dangling relationships**. `DETACH DELETE` removes the relationships first.
- Nodes with many relationships (more than 50 by default) become **dense nodes**: their relationships are grouped by type and direction, so `MATCH (n)-[:PLACED]->()` does not scan the other types.

## 4. Important concepts

### Create vs merge

```cypher
CREATE (c:Customer {id: 'c9', name: 'Ivy'})            // always creates, so duplicates are possible
MERGE  (c:Customer {id: 'c9'}) ON CREATE SET c.name = 'Ivy' ON MATCH SET c.lastSeen = datetime()
```

`MERGE` matches **the whole pattern**. `MERGE (a)-[:R]->(b:New {id:1})` creates `b` again if the *full* pattern is not found. Merge nodes first, then the relationship:

```cypher
MERGE (a:Customer {id: 'c1'})
MERGE (b:Customer {id: 'c6'})
MERGE (a)-[:FRIEND_OF]-(b)
```

`MERGE` is only race-safe together with a **uniqueness constraint**. Without one, two concurrent transactions can both create the node.

### Direction

```cypher
MATCH (:Customer {id:'c4'})-[:FRIEND_OF]->(f)   // outgoing only:  [Eve]
MATCH (:Customer {id:'c4'})<-[:FRIEND_OF]-(f)   // incoming only:  [Bob, Carol]
MATCH (:Customer {id:'c4'})-[:FRIEND_OF]-(f)    // either:         [Bob, Carol, Eve]
```

These are the verified results from [Lab 06](../labs/lab-06-relationships-and-traversal/README.md).

### Relationship identity

Two relationships of the same type between the same nodes are allowed (a multigraph). Use `MERGE` when you want at most one. Use `CREATE` when every event is distinct (two `SENT` payments between the same people).

### Updating

```cypher
MATCH (c:Customer {id:'c1'}) SET c.name = 'Alice B', c:Vip      // property + label
MATCH (c:Customer {id:'c1'}) SET c += {phone: '+44...'}          // merge map into properties
MATCH (c:Customer {id:'c1'}) REMOVE c.phone, c:Vip
```

Relationship types are **immutable**. To "change" a type, create a new relationship and delete the old one.

### Deleting

```cypher
MATCH (c:Customer {id:'lab5-zoe'}) OPTIONAL MATCH (c)-[:LIVES_AT]->(a) DETACH DELETE c, a
```

## 5. Architecture explanation

```mermaid
graph LR
    N1((Node A)) -- "rel record: start=A, end=B<br/>A.prev/next, B.prev/next" --> N2((Node B))
```

Each relationship participates in two linked lists, one per end node. That is why traversing in either direction is equally fast, and why direction at query time is free.

## 6. Real-world use cases

- Event relationships (`SENT {amount, at}`) as a multigraph: one relationship per transaction.
- State relationships (`HAS_ROLE`): at most one, so `MERGE` them.
- Temporal relationships (`WORKS_FOR {from, to}`): history without deleting.

## 7. Comparison with RDBMS

| Operation | SQL | Cypher |
|---|---|---|
| Link two rows | `INSERT INTO friendship VALUES (...)` | `MERGE (a)-[:FRIEND_OF]-(b)` |
| Cascading delete | `ON DELETE CASCADE` | `DETACH DELETE` (explicit) |
| Upsert | `INSERT ... ON CONFLICT` | `MERGE ... ON CREATE / ON MATCH` |
| Referential integrity | FK constraint | Built in: relationships always have two existing ends |

## 8. Java and Spring Boot implementation

Relationship creation without loading entities (`CustomerRepository`):

```java
@Query("""
        MATCH (a:Customer {id: $id}), (b:Customer {id: $friendId})
        WHERE a <> b
        MERGE (a)-[:FRIEND_OF]-(b)
        RETURN count(*)
        """)
long linkFriends(String id, String friendId);   // 0 means a customer is missing, mapped to 404
```

Relationship creation through the object graph (`OrderService`): build `new Order(customer, List.of(new OrderLine(product, qty)), now)` and `save()` it. SDN creates the PLACED and CONTAINS relationships.

## 9. Best practices

- Constraint first, then `MERGE` on the constrained key.
- Merge nodes and relationships in separate clauses.
- Use `DETACH DELETE` deliberately: know what the attached relationships mean.
- Batch relationship creation with `UNWIND $pairs`.

## 10. Common mistakes

- `MERGE` on a full pattern with unbound nodes, which creates duplicates.
- `MERGE` on a non-key property (`MERGE (c:Customer {name: 'Alice'})`).
- Deleting a hub node with `DETACH DELETE` in one transaction (millions of relationships, so heap pressure). Batch it.

## 11. When should a Solution Architect care?

When defining ingestion and idempotency (event replays, CDC), deletion and retention policies (GDPR erasure must remove the relationships too), and concurrency (MERGE plus constraints).

## 12. Interview questions

1. Why can `MERGE (a)-[:R]->(b)` create duplicate nodes, and how do you avoid it?
2. What does `DETACH DELETE` do, and why does plain `DELETE` fail on connected nodes?
3. Is a query against the stored direction faster? Why or why not?
4. How do you make `MERGE` safe under concurrent writers?
5. How do you change a relationship's type?
