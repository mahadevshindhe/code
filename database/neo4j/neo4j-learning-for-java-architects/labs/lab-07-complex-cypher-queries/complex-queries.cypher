// Lab 07 — complex Cypher: WITH, OPTIONAL MATCH, UNWIND, aggregation, subqueries, CASE,
// list/pattern comprehensions, EXISTS/COUNT subqueries.
// Prerequisite: scripts/02-seed-data.cypher is loaded.

// 1. WITH = a pipeline stage. Aggregate, then filter on the aggregate (SQL: GROUP BY ... HAVING).
MATCH (c:Customer)-[:PLACED]->(o:Order)-[line:CONTAINS]->(p:Product)
WITH c, sum(line.quantity * p.price) AS spent
WHERE spent > 200
RETURN c.name AS customer, spent
ORDER BY spent DESC;
// Expected: Bob 1435.0, Alice 1245.0, Dave 240.0

// 2. OPTIONAL MATCH = LEFT OUTER JOIN. Customers without orders still appear with 0.
MATCH (c:Customer)
OPTIONAL MATCH (c)-[:PLACED]->(o:Order)
RETURN c.name AS customer, count(o) AS orders
ORDER BY orders DESC, customer;
// Expected: Bob 2, Alice 1, Carol 1, Dave 1, Eve 1, Frank 0

// 3. UNWIND turns a list into rows. Typical use: batch writes from a parameter list.
UNWIND ['Laptop', 'Yoga Mat', 'Unknown Gadget'] AS wanted
OPTIONAL MATCH (p:Product {name: wanted})
RETURN wanted, p IS NOT NULL AS inCatalogue;

// 4. collect + UNWIND round trip, and DISTINCT inside aggregation
MATCH (c:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)-[:BELONGS_TO]->(cat:Category)
RETURN c.name AS customer, collect(DISTINCT cat.name) AS categories, count(DISTINCT p) AS distinctProducts
ORDER BY customer;

// 5. CASE expression: segment customers
MATCH (c:Customer)
OPTIONAL MATCH (c)-[:PLACED]->(o:Order)-[line:CONTAINS]->(p:Product)
WITH c, coalesce(sum(line.quantity * p.price), 0) AS spent
RETURN c.name AS customer, spent,
       CASE
         WHEN spent >= 1000 THEN 'GOLD'
         WHEN spent > 0 THEN 'SILVER'
         ELSE 'PROSPECT'
       END AS segment
ORDER BY spent DESC;

// 6. Pattern comprehension: build a nested JSON-like document per customer in ONE query
//    (this is how you avoid N+1 queries when building API responses)
MATCH (c:Customer {id: 'c2'})
RETURN c.name AS customer,
       [(c)-[:LIVES_AT]->(a) | a.city][0] AS city,
       [(c)-[:PLACED]->(o:Order) | {
           order: o.id,
           items: [(o)-[l:CONTAINS]->(p) | {product: p.name, qty: l.quantity}]
       }] AS orders;

// 7. List comprehension and list functions
MATCH (c:Customer)
WITH collect(c.name) AS names
RETURN names,
       [n IN names WHERE n STARTS WITH 'A' OR n STARTS WITH 'B'] AS aOrB,
       size(names) AS total,
       reduce(s = '', n IN names | s + left(n, 1)) AS initials;

// 8. EXISTS subquery: customers who bought at least one Book
MATCH (c:Customer)
WHERE EXISTS {
  (c)-[:PLACED]->(:Order)-[:CONTAINS]->(:Product)-[:BELONGS_TO]->(:Category {name: 'Books'})
}
RETURN c.name AS bookBuyer ORDER BY bookBuyer;
// Expected: Alice, Bob, Carol

// 9. COUNT subquery: friend count without a separate aggregation stage
MATCH (c:Customer)
RETURN c.name AS customer, COUNT { (c)-[:FRIEND_OF]-() } AS friends
ORDER BY friends DESC, customer;
// Expected: Dave 3, Alice 2, Bob 2, Carol 2, Eve 2, Frank 1

// 10. CALL subquery (variable-scope syntax, Neo4j 5.23+): top product per category
MATCH (cat:Category)
CALL (cat) {
  MATCH (cat)<-[:BELONGS_TO]-(p:Product)<-[line:CONTAINS]-(:Order)
  RETURN p.name AS topProduct, sum(line.quantity) AS unitsSold
  ORDER BY unitsSold DESC, topProduct
  LIMIT 1
}
RETURN cat.name AS category, topProduct, unitsSold
ORDER BY category;
// Expected: Books - Clean Architecture 3 | Electronics - Headphones 2 | Sports - Running Shoes 2

// 11. UNION: one result from two different patterns
MATCH (c:Customer {id: 'c1'})-[:FRIEND_OF]-(f) RETURN f.name AS name, 'friend' AS relation
UNION
MATCH (c:Customer {id: 'c1'})-[:LIVES_AT]->(:Address)<-[:LIVES_AT]-(n) RETURN n.name AS name, 'housemate' AS relation;

// 12. Date/time: orders in a time window, grouped by day
MATCH (o:Order)
WHERE o.orderedAt >= datetime('2026-01-11T00:00:00Z') AND o.orderedAt < datetime('2026-01-14T00:00:00Z')
RETURN date(o.orderedAt) AS day, count(o) AS orders
ORDER BY day;
// Expected: 2026-01-11 1, 2026-01-12 1, 2026-01-13 1
