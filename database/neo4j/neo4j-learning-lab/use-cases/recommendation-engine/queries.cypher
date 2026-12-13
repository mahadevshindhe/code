// Recommendation engine queries on the CRM dataset (scripts/02-seed-data.cypher).

// Q1 — Item-based collaborative filtering (= GET /api/customers/c1/recommendations)
// Expected: Clean Architecture 2, Headphones 1
MATCH (c:Customer {id: 'c1'})-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)
WITH c, collect(DISTINCT p) AS bought
UNWIND bought AS p
MATCH (p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(peer:Customer)
WHERE peer <> c
MATCH (peer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
WHERE NOT rec IN bought
RETURN rec.id AS productId, rec.name AS name, count(DISTINCT peer) AS score
ORDER BY score DESC, name
LIMIT 5;

// Q2 — Similar customers by Jaccard similarity of their purchased products
// Jaccard = |A ∩ B| / |A ∪ B|. Expected top match for Alice: Bob (2 shared of 4 total = 0.5)
MATCH (c:Customer {id: 'c1'})-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)
WITH c, collect(DISTINCT p) AS mine
MATCH (other:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(q:Product)
WHERE other <> c
WITH c, mine, other, collect(DISTINCT q) AS theirs
WITH other, size([x IN mine WHERE x IN theirs]) AS shared,
     size(mine) + size(theirs) - size([x IN mine WHERE x IN theirs]) AS unionSize
WHERE shared > 0
RETURN other.name AS similarCustomer, shared, round(toFloat(shared) / unionSize, 3) AS jaccard
ORDER BY jaccard DESC, similarCustomer;

// Q3 — Social recommendations: what my friends bought that I have not
// Expected for Alice: Clean Architecture (2 friends), Headphones (1)
MATCH (c:Customer {id: 'c1'})
OPTIONAL MATCH (c)-[:PLACED]->(:Order)-[:CONTAINS]->(own:Product)
WITH c, collect(DISTINCT own) AS bought
MATCH (c)-[:FRIEND_OF]-(f:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
WHERE NOT rec IN bought
RETURN rec.name AS product, count(DISTINCT f) AS friendsWhoBought
ORDER BY friendsWhoBought DESC, product;

// Q4 — Content-based fallback for cold-start customers (no orders): popular in a category
// Expected for Frank (c6, no orders): best sellers overall
MATCH (p:Product)<-[l:CONTAINS]-(:Order)
WITH p, sum(l.quantity) AS unitsSold
MATCH (p)-[:BELONGS_TO]->(cat:Category)
RETURN cat.name AS category, p.name AS product, unitsSold
ORDER BY unitsSold DESC, product
LIMIT 3;

// Q5 — Precompute "bought together" as a materialised relationship (batch job, e.g. nightly)
MATCH (a:Product)<-[:CONTAINS]-(o:Order)-[:CONTAINS]->(b:Product)
WHERE a.id < b.id
WITH a, b, count(DISTINCT o) AS together
MERGE (a)-[r:BOUGHT_WITH]-(b)
SET r.count = together, r.updatedAt = datetime();

MATCH (:Product {id: 'p3'})-[r:BOUGHT_WITH]-(other)
RETURN other.name AS product, r.count AS timesTogether ORDER BY timesTogether DESC, product;
// Expected for Graph Databases: Clean Architecture 2, Laptop 1

// Clean up the materialised relationships (keeps the seed dataset unchanged)
MATCH ()-[r:BOUGHT_WITH]-() DELETE r;
