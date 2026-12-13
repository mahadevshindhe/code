# 06: Graph Data Modeling

## 1. What is it?

Designing labels, relationship types and properties so that the **important queries become short traversals from indexed anchors**.

## 2. Why do we need it?

In a graph, the model *is* the performance design. A good model turns a business question into a 2-3 hop pattern. A poor one forces property scans, super-node traversals, or relational-style "joins" on id properties.

## 3. How does it work internally?

Every modeling choice maps to storage behaviour:

| Choice | Effect |
|---|---|
| Value as **property** | Read after reaching the node; must be scanned or indexed to filter |
| Value as **node** | Reached by a pointer, so it can be a traversal hub |
| Specific **relationship type** | Filtered at the relationship-chain level (dense nodes group by type) |
| **Label** | Fast label lookup; cheap classification |

## 4. Important concepts: the modeling process

1. **List the questions** (with the expected latency): "recommend products for a customer in under 50 ms".
2. **Identify the entities** (nouns) and **connections** (verbs) in those questions.
3. **Sketch the whiteboard model** and walk each question across it with your finger. Each step should be one relationship.
4. **Decide property vs node vs relationship** (the rules below).
5. **Add constraints and indexes** for every anchor.
6. **Load sample data, write the queries, PROFILE.** Iterate.

### Property, node or relationship?

| Make it a... | When |
|---|---|
| Property | You display or filter it, but never traverse through it (`email`, `price`) |
| Node | Several entities share it **and** you navigate through it (`City`, `Device`, `PhoneNumber`, `Category`) |
| Relationship | It connects two entities. Facts about the connection become relationship properties (`CONTAINS {quantity}`) |
| Intermediate node | The connection has its own identity, lifecycle or further connections (`Order`, `Employment`, `Review`) |
| Label | Classification you filter by, with low cardinality (`:Vip`, `:Active`, `:Service`) |

### Translating a relational model

| Relational | Graph |
|---|---|
| Entity table | Label |
| FK column | Relationship |
| Join table without attributes | Relationship |
| Join table with attributes | Relationship with properties |
| Join table that others reference | Intermediate node |
| Lookup/enum table referenced for navigation | Node (`Category`) |
| Lookup/enum only displayed | Property or label |

### Patterns

- **Intermediate node (hyperedge):** `(:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(:Product)` keeps the grouping "bought together".
- **Timeline / linked list:** `(:Event)-[:NEXT]->(:Event)` for ordered streams.
- **Time tree:** `(:Year)->(:Month)->(:Day)` for calendar navigation. Often replaced by indexed temporal properties in Neo4j 5.
- **Versioning:** state on relationships with `from`/`to`, or `(:Entity)-[:HAS_VERSION]->(:State)`.
- **Multi-labelling:** `:Component:Service` lets one query anchor span types ([dependency-analysis](../use-cases/dependency-analysis/README.md)).
- **Materialised relationships:** precomputed `BOUGHT_WITH {count}` / `SIMILAR_TO {score}` for heavy analytics ([recommendation-engine](../use-cases/recommendation-engine/README.md)).

### Anti-patterns

| Anti-pattern | Symptom | Fix |
|---|---|---|
| **Relational in a graph**: `order.customerId` property | `MATCH (o),(c) WHERE o.customerId = c.id` | Use a relationship |
| **Generic relationship** `RELATED_TO {kind}` | Filters on relationship properties everywhere | Specific types |
| **Super node** (millions of relationships) | Traversals through it explode | Bucket it (`:Day` nodes for an event hub), cap the depth, avoid traversing through it, or demote it to a property |
| **Property as a hub** that you query by value | Full scans | Promote it to a node |
| **Hub as a node** that nobody traverses (e.g. `:Gender`) | Super node with no value | Make it a property or label |
| **Dual-direction symmetric relationships** | Double writes, inconsistency | Store once, query undirected |
| **Huge properties** (documents, images) | Page-cache waste | Keep a URI, store the blob elsewhere |
| **Over-normalisation** (Address split into 6 nodes) | Many hops for display | Keep displayed data as properties |

### Data duplication

Unlike relational normalisation, a graph model may **duplicate** on purpose: a denormalised `customerName` on `Order` for display, or a precomputed `BOUGHT_WITH`. The rule: duplicate only **derived, read-optimised** data, and define who recomputes it and when.

## 5. Architecture explanation: the CRM model

```mermaid
graph LR
    C((Customer)) -- LIVES_AT --> A((Address))
    C -- FRIEND_OF --- C2((Customer))
    C -- PLACED --> O((Order))
    O -- "CONTAINS {quantity}" --> P((Product))
    P -- BELONGS_TO --> CAT((Category))
```

Walk the key questions:
- *Friends within 3 hops:* Customer, then FRIEND_OF up to 3 times. ✓
- *Recommendations:* Customer, PLACED, Order, CONTAINS, Product, back through CONTAINS, Order, PLACED to the peer, then forward again. ✓ (6 hops, but each is a pointer)
- *Customers in London:* Address.city is a property, which is fine for display. Promote it to `:City` only if "same city" traversals matter ([Lab 03](../labs/lab-03-graph-data-modeling/README.md)).

## 6. Real-world use cases

See the model for each use case in [`use-cases/`](../use-cases). Note how fraud promotes **identifiers to nodes** (Device, PhoneNumber), and IAM uses **intermediate Permission nodes** to attach an action to a resource.

## 7. Comparison with RDBMS

Relational modeling optimises for **storage integrity** (normal forms) and lets queries pay for joins. Graph modeling optimises for **traversal paths**, and accepts targeted duplication.

## 8. Java and Spring Boot implementation

The model is the `@Node` classes plus `SchemaInitializer`. Modeling decisions that affect the code:
- *What is in an aggregate:* only what you map with `@Relationship` (ADR-003 in [architecture](../architecture/architecture-decision-records.md)).
- *Relationship with properties:* `@RelationshipProperties OrderLine`.
- *Analytical edges:* never mapped; maintained by Cypher batch jobs.

## 9. Best practices

- Design from queries, and validate with `PROFILE` on realistic data volumes.
- Use one uniqueness constraint per label as the business key.
- Keep relationship types few and meaningful.
- Document the model as a diagram plus a query catalogue.

## 10. Common mistakes

- Porting a relational schema 1:1.
- Modeling everything as nodes ("over-graphing").
- Ignoring the degree distribution (super nodes surface in production, not in test data).

## 11. When should a Solution Architect use it?

Run a modeling workshop with domain experts. Whiteboard models are understandable by business people, which is a real advantage of graphs for requirement validation.

## 12. Interview questions

1. When does a property become a node?
2. How would you model an order line that has its own shipments?
3. What is a super node, and give three mitigation strategies.
4. Translate a many-to-many join table with attributes into a graph.
5. When is duplication acceptable in a graph model?
