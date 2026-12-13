// Lab 11 — indexes, constraints, EXPLAIN/PROFILE and batch import.
// Prerequisite: scripts/02-seed-data.cypher is loaded. Self-contained otherwise.

// ---------------------------------------------------------------------
// 1. Generate a bigger dataset so plans become interesting (20 000 customers)
// ---------------------------------------------------------------------
UNWIND range(1, 20000) AS i
CALL (i) {
  CREATE (:Customer {id: 'perf-' + i, name: 'Customer ' + i, email: 'perf' + i + '@example.com',
                     city: ['London', 'Paris', 'Berlin', 'Madrid'][i % 4], tier: ['GOLD', 'SILVER', 'BRONZE'][i % 3],
                     version: 0})
} IN TRANSACTIONS OF 5000 ROWS;

// ---------------------------------------------------------------------
// 2. Without an index: label scan + filter. Look for "NodeByLabelScan" in the plan.
//    PROFILE runs the query and reports rows and "db hits" (storage operations) per operator.
// ---------------------------------------------------------------------
PROFILE
MATCH (c:Customer)
WHERE c.city = 'Paris' AND c.tier = 'GOLD'
RETURN count(c) AS goldInParis;

// ---------------------------------------------------------------------
// 3. Index types
// ---------------------------------------------------------------------
// Range index (default): equality, ranges, prefix, existence
CREATE INDEX customer_city IF NOT EXISTS FOR (c:Customer) ON (c.city);
// Composite index: both properties in one index; best when queries filter on all of them
CREATE INDEX customer_city_tier IF NOT EXISTS FOR (c:Customer) ON (c.city, c.tier);
// Text index: CONTAINS / ENDS WITH on strings
CREATE TEXT INDEX customer_name_text IF NOT EXISTS FOR (c:Customer) ON (c.name);
// Full-text index (Lucene): relevance-ranked search, fuzzy, multiple labels/properties
CREATE FULLTEXT INDEX customer_fulltext IF NOT EXISTS FOR (c:Customer) ON EACH [c.name, c.email];
// Relationship property index
CREATE INDEX contains_quantity IF NOT EXISTS FOR ()-[r:CONTAINS]-() ON (r.quantity);
// Uniqueness constraint (also creates a backing range index)
CREATE CONSTRAINT customer_id IF NOT EXISTS FOR (c:Customer) REQUIRE c.id IS UNIQUE;

// Indexes are populated in the background; wait before measuring.
CALL db.awaitIndexes(120);

SHOW INDEXES YIELD name, type, labelsOrTypes, properties, state
RETURN name, type, labelsOrTypes, properties, state ORDER BY name;

// ---------------------------------------------------------------------
// 4. With indexes: compare the plan. Look for "NodeIndexSeek" and far fewer db hits.
// ---------------------------------------------------------------------
PROFILE
MATCH (c:Customer)
WHERE c.city = 'Paris' AND c.tier = 'GOLD'
RETURN count(c) AS goldInParis;

// EXPLAIN shows the plan WITHOUT running the query: safe on production for expensive queries.
EXPLAIN
MATCH (c:Customer {id: 'perf-42'})-[:FRIEND_OF*1..3]-(other)
RETURN count(DISTINCT other);

// Text index in action
PROFILE
MATCH (c:Customer) WHERE c.name CONTAINS '1999'
RETURN c.name AS name;

// Full-text query: Lucene syntax, ranked by score
CALL db.index.fulltext.queryNodes('customer_fulltext', 'perf199*') YIELD node, score
RETURN node.email AS email, score LIMIT 5;

// ---------------------------------------------------------------------
// 5. Query tuning patterns
// ---------------------------------------------------------------------
// Parameterise: the plan is cached once and reused (here as a literal, in Java always $param).
// Anchor on an indexed node, then traverse. Avoid unbounded *..: always set an upper bound.
// Return only needed properties instead of whole nodes:
MATCH (c:Customer {id: 'perf-7'})
RETURN c.name AS name, c.city AS city;

// ---------------------------------------------------------------------
// 6. Batch import from CSV (file in ./import, mounted at /var/lib/neo4j/import)
//    In Neo4j Browser prefix with :auto because of CALL { } IN TRANSACTIONS.
// ---------------------------------------------------------------------
LOAD CSV WITH HEADERS FROM 'file:///customers.csv' AS row
CALL (row) {
  MERGE (c:Customer {id: row.id})
  SET c.name = row.name, c.email = row.email, c.city = row.city, c.version = coalesce(c.version, 0)
} IN TRANSACTIONS OF 2 ROWS;

// Second pass for relationships, once all nodes exist
LOAD CSV WITH HEADERS FROM 'file:///customers.csv' AS row
WITH row WHERE row.friendIds IS NOT NULL
UNWIND split(row.friendIds, ';') AS friendId
MATCH (a:Customer {id: row.id}), (b:Customer {id: friendId})
MERGE (a)-[:FRIEND_OF]-(b);

MATCH (c:Customer) WHERE c.id STARTS WITH 'c1' AND size(c.id) = 4
RETURN c.name AS name, COUNT { (c)-[:FRIEND_OF]-() } AS friends ORDER BY name;
// Expected: Liam 2, Mia 1, Noah 2, Olivia 1, Paul 0

// ---------------------------------------------------------------------
// 7. Clean up the generated data and the lab-only indexes
// ---------------------------------------------------------------------
MATCH (c:Customer) WHERE c.id STARTS WITH 'perf-' OR (c.id STARTS WITH 'c1' AND size(c.id) = 4)
CALL (c) { DETACH DELETE c } IN TRANSACTIONS OF 5000 ROWS;

DROP INDEX customer_city IF EXISTS;
DROP INDEX customer_city_tier IF EXISTS;
DROP INDEX customer_name_text IF EXISTS;
DROP INDEX customer_fulltext IF EXISTS;
DROP INDEX contains_quantity IF EXISTS;
