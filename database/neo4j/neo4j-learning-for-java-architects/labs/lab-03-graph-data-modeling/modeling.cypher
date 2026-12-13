// Lab 03 — graph data modeling on the CRM dataset.
// Prerequisite: scripts/01-schema.cypher and scripts/02-seed-data.cypher are loaded.

// 1. Inspect the model Neo4j actually holds (meta-graph of labels and relationship types).
//    In Neo4j Browser this renders as a diagram.
CALL db.schema.visualization();

// 2. Label and relationship-type inventory with counts (your "table sizes").
CALL db.labels() YIELD label
CALL (label) {
  MATCH (n) WHERE label IN labels(n)
  RETURN count(n) AS nodes
}
RETURN label, nodes ORDER BY label;

MATCH ()-[r]->()
RETURN type(r) AS relationshipType, count(r) AS relationships
ORDER BY relationshipType;
// Expected: BELONGS_TO 6, CONTAINS 12, FRIEND_OF 6, LIVES_AT 6, PLACED 6

// 3. Relational join table vs. relationship with properties.
//    In SQL: order_line(order_id, product_id, quantity). In the graph: the quantity is on CONTAINS.
MATCH (o:Order {id: 'o3'})-[line:CONTAINS]->(p:Product)
RETURN o.id AS orderId, p.name AS product, line.quantity AS quantity;
// Expected: o3 Graph Databases 1, o3 Clean Architecture 2

// 4. Refactoring: promote a repeated property value (Address.city) to a node (:City).
//    Do this when you need to traverse through the value ("customers in the same city as Alice").
MATCH (a:Address)
MERGE (city:City {name: a.city, country: a.country})
MERGE (a)-[:IN_CITY]->(city);

// Now "same city" is a traversal instead of a property comparison across all nodes:
MATCH (:Customer {id: 'c1'})-[:LIVES_AT]->(:Address)-[:IN_CITY]->(city:City)<-[:IN_CITY]-(:Address)<-[:LIVES_AT]-(neighbour:Customer)
WHERE neighbour.id <> 'c1'
RETURN city.name AS city, collect(neighbour.name) AS neighbours;
// Expected: London [Bob]

// 5. Intermediate node pattern: an Order is an EVENT that connects a customer, products and time.
//    Modeling it as a direct (Customer)-[:BOUGHT]->(Product) relationship would lose the grouping
//    (which items were bought together) needed for "frequently bought together".
MATCH (c:Customer)-[:PLACED]->(o:Order)-[:CONTAINS]->(p:Product)
RETURN c.name AS customer, o.id AS orderId, collect(p.name) AS basket
ORDER BY orderId;

// 6. Undo the refactoring (keeps the seed model identical to the Spring Boot entities).
MATCH (city:City) DETACH DELETE city;
