# 01: Graph Database Fundamentals

## 1. What is it?

A **graph database** stores data as **nodes** (entities), **relationships** (connections between them) and **properties** (key-value attributes on both). Relationships are first-class, persisted records, not foreign keys you join at query time.

```
(Alice:Customer {email:'alice@example.com'})-[:PLACED]->(o1:Order)-[:CONTAINS {quantity:1}]->(Laptop:Product)
```

## 2. Why do we need it?

Many enterprise questions are about **connections**:

- Fraud: "is this applicant linked to a known fraudster through shared phones, devices or addresses, within 3 hops?"
- Recommendations: "what did people who bought what you bought also buy?"
- IAM: "can this user reach this resource through any chain of groups and roles?"
- IT operations: "what breaks if this library or service fails?"

In a relational database each hop is a join. Joins are computed **at query time** by looking up index entries for every row. The cost of a k-hop query grows with table sizes and k, and variable-depth questions need recursive CTEs. Graph databases precompute the connection: a hop is a pointer dereference.

## 3. How does it work internally?

- Each node record points to its **first relationship**. Each relationship record points to the **next relationship** of both its start and end node, forming a doubly linked chain per node.
- Traversing a relationship reads fixed-size records at computable offsets. This is **index-free adjacency**: the cost of a hop does not depend on how many nodes the database holds.
- **Indexes are used only to find starting points** (anchor nodes), for example `Customer {id: 'c1'}`. From there the query walks the graph.

Details are in [02: Neo4j architecture](02-neo4j-architecture.md).

## 4. Important concepts

### Graph theory essentials

| Term | Meaning | Example in this repo |
|---|---|---|
| Vertex / node | An entity | `(:Customer)` |
| Edge / relationship | A connection | `-[:FRIEND_OF]-` |
| Directed graph | Edges have a direction | `(:Customer)-[:PLACED]->(:Order)` |
| Undirected (semantic) | Direction is irrelevant to meaning | FRIEND_OF: stored with a direction, queried without |
| Degree | Number of relationships of a node | Dave has degree 3 in FRIEND_OF |
| Path | An alternating sequence of nodes and relationships | Alice-Bob-Dave |
| Path length | Number of relationships in the path | 2 |
| Shortest path | A path with the fewest hops between two nodes | Alice to Frank = 4 hops |
| Cycle | A path that starts and ends at the same node | Ivan→Judy→Mallory→Ivan (fraud) |
| Connected component | A maximal set of nodes reachable from each other | A fraud ring |
| Super node / hub | A node with a very high degree | A celebrity, or a shared call-centre phone number |
| Bipartite graph | Two node types, edges only between types | Customers to Products |
| Graph projection | An in-memory derived graph for algorithms (GDS) | Customer-Customer "bought same product" graph |

### Property graph vs RDF

Neo4j implements the **labeled property graph** (LPG): nodes have labels, relationships have exactly one type and a direction, and both carry properties. RDF triple stores model everything as subject-predicate-object triples and are queried with SPARQL. They are strong for semantic-web interoperability and ontologies. LPG is more natural for application development. See [03](03-property-graph-model.md).

### Connected data and traversal

A **traversal** starts at one or more anchor nodes and expands along relationships that match a pattern, optionally with a variable depth (`*1..3`). Its cost is proportional to the **portion of the graph visited**, which is why graphs keep constant-ish latency as the total dataset grows.

### Graph projections

For algorithms like PageRank or community detection, the Graph Data Science (GDS) library **projects** a subgraph into an in-memory, compressed structure. Algorithms run on the projection, not on the transactional store. GDS Community edition is free, with limits; Enterprise GDS scales further.

## 5. Architecture explanation

```mermaid
graph LR
    Q["Query: friends within 3 hops of Alice"] --> IDX["Index seek: Customer.id = 'c1'<br/>O(log n), once"]
    IDX --> T1["Expand FRIEND_OF<br/>pointer chase"] --> T2["Expand again"] --> T3["Expand again"] --> R[Result]
```

Compare with SQL, which does an index lookup on `friendship.customer_a` for **every** row produced at every hop.

## 6. Real-world enterprise use cases

Fraud detection and AML, real-time recommendations, identity and access management, master data and customer 360, network and IT operations (CMDB, impact analysis), supply chain risk, knowledge graphs and GraphRAG for LLMs, and regulatory lineage (data lineage, BCBS 239). Each has a worked example in [`use-cases/`](../use-cases).

## 7. Comparison with RDBMS

| | RDBMS | Graph |
|---|---|---|
| Model | Tables, rows, FKs | Nodes, relationships, properties |
| Relationship cost | Computed at query time (join) | Stored (pointer) |
| Schema | Rigid, migrations | Optional, additive |
| Strength | Set operations, aggregation, reporting | Multi-hop, path, pattern, recursive queries |
| Weakness | Deep or variable joins | Bulk scans and aggregations over everything |

A full treatment with performance reasoning: [14: Neo4j vs relational](14-neo4j-vs-relational-database.md).

## 8. Java and Spring Boot implementation

The simplest graph query from Java, using the driver directly (Spring Boot gives you the `Driver` bean):

```java
try (Session session = driver.session()) {
    List<String> friends = session.executeRead(tx -> tx.run("""
            MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)
            RETURN f.name AS name ORDER BY name
            """, Map.of("id", "c1"))
        .list(r -> r.get("name").asString()));
    // [Bob, Carol]
}
```

The project wraps this in Spring Data Neo4j: `CustomerRepository.findFriends("c1")`. See [08](08-spring-data-neo4j.md).

## 9. Best practices

- Start from the **questions** (queries), not from the entities. A graph model is shaped by traversals.
- Make anything you traverse *through* a node or relationship, not a property.
- Use specific relationship types (`PLACED`, not `RELATED_TO`).
- Always anchor queries on indexed properties, and bound variable-length patterns.

## 10. Common mistakes

- Using a graph as a document store with no relationships: no benefit, only cost.
- Modeling relationships as id properties (`order.customerId`) and "joining" in Cypher: that is a relational model in a graph database.
- Unbounded traversals (`*`) on production data.
- Ignoring super nodes.

## 11. When should a Solution Architect use it?

Use a graph when **at least one core use case** needs multi-hop or variable-depth relationship queries with low latency, when the relationships change often, or when the value is in the connections (fraud, recommendations, IAM, lineage, impact analysis). Do **not** choose it for primarily tabular CRUD, heavy aggregation and reporting, or simple key-value access. See [15](15-enterprise-architecture-patterns.md) for the decision checklist.

## 12. Interview questions

1. What is index-free adjacency, and why does it matter for multi-hop queries?
2. Why can a graph query's latency stay flat as the dataset grows, while SQL joins slow down?
3. Property graph vs RDF: when would you choose each?
4. What is a super node, and how do you mitigate it?
5. Give three use cases where you would *not* use a graph database.
