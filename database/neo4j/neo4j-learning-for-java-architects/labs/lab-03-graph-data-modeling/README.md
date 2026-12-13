# Lab 03: Graph Data Modeling

**Goal:** translate a relational model into a property graph, and learn when a value should be a property, a node or a relationship.
**Time:** 60 minutes. **Prerequisite:** seed data loaded ([Lab 01, step 9](../lab-01-neo4j-docker-setup/README.md#9-execute-the-first-cypher-queries)). **Reference:** [docs/06 Data modeling](../../docs/06-data-modeling.md).

## The CRM model

```mermaid
graph LR
    C((Customer)) -- LIVES_AT --> A((Address))
    C -- FRIEND_OF --- C2((Customer))
    C -- PLACED --> O((Order))
    O -- "CONTAINS {quantity}" --> P((Product))
    P -- BELONGS_TO --> CAT((Category))
```

| Relational | Graph |
|---|---|
| `customer` table | `(:Customer)` nodes |
| `address` table + `customer.address_id` FK | `(:Customer)-[:LIVES_AT]->(:Address)` |
| `friendship(customer_a, customer_b)` join table | `(:Customer)-[:FRIEND_OF]->(:Customer)` |
| `order_line(order_id, product_id, quantity)` join table | `(:Order)-[:CONTAINS {quantity}]->(:Product)` |
| `product.category_id` FK | `(:Product)-[:BELONGS_TO]->(:Category)` |

**Rule of thumb:** foreign keys and join tables become relationships. A join table with extra columns becomes a relationship *with properties*. If the join table has its own identity and other things refer to it (an order line that has a shipment, say), it becomes a node.

## Run it

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-03-graph-data-modeling/modeling.cypher
```

Run `CALL db.schema.visualization();` in Neo4j Browser to see the model as a diagram.

## Expected results (verified)

- Relationship counts: `BELONGS_TO 6, CONTAINS 12, FRIEND_OF 6, LIVES_AT 6, PLACED 6`
- Order o3: `Clean Architecture 2, Graph Databases 1`
- After the `:City` refactoring, Alice's neighbours in the same city: `London [Bob]`

## Modeling decisions to discuss

1. **Property, node or relationship?** `city` is a property while you only display it. It becomes a `:City` node once you *traverse through* it ("customers in the same city", "stores near this city").
2. **Why an `Order` node, and not `(:Customer)-[:BOUGHT]->(:Product)`?** An order is an event that groups products and has its own attributes (time, status, shipment). Without the node you lose "bought together".
3. **Relationship direction.** Store it in the natural reading direction (Customer PLACED Order). Query against the direction when you need to. Symmetric relationships (`FRIEND_OF`) are stored once and queried without an arrow.
4. **Specific relationship types.** `PLACED`, `CONTAINS` and `LIVES_AT` are better than a generic `RELATED_TO {type:'placed'}`. Neo4j filters on type at the storage level, but filtering on a property means loading it first.

## Exercises

1. Model **product reviews** with a rating and a text. Is a review a relationship `(:Customer)-[:REVIEWED {rating}]->(:Product)` or a node `(:Review)`? Decide first, then read the answer.
2. Add `(:Product)-[:SIMILAR_TO {score}]->(:Product)` for precomputed similarity. What does it cost to keep up to date?

<details><summary>Answers</summary>

1. If a review only has a rating and text, a relationship is enough. Use a node as soon as reviews get comments, helpful votes or moderation status, because other things then point *at* the review.
2. It is a denormalisation (a materialised view): it makes reads fast, but must be recomputed when orders change. Typically a nightly batch job does this.
</details>

## Checkpoint

- [ ] You can map any FK or join table to graph elements.
- [ ] You can justify when to promote a property to a node.
