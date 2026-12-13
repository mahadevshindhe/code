// Lab 09 — every custom query used by the Spring Boot service, with literal values in place of
// $parameters so you can PROFILE them in Neo4j Browser.
// Prerequisite: scripts/02-seed-data.cypher is loaded.
// Tip: in Browser you can keep the $parameters and set them first, e.g.  :param id => 'c1'

// CustomerRepository.findFriends — returns entity + relationships + related nodes for SDN mapping
MATCH (:Customer {id: 'c1'})-[:FRIEND_OF]-(f:Customer)
OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
RETURN f, collect(r), collect(a)
ORDER BY f.name;

// CustomerRepository.findCommonFriends
MATCH (:Customer {id: 'c1'})-[:FRIEND_OF]-(f:Customer)-[:FRIEND_OF]-(:Customer {id: 'c4'})
WITH DISTINCT f
OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
RETURN f, collect(r), collect(a)
ORDER BY f.name;

// CustomerGraphService.NETWORK_QUERY (depth formatted in as 2)
MATCH (c:Customer {id: 'c1'})
MATCH path = (c)-[:FRIEND_OF*1..2]-(other:Customer)
WHERE other <> c
RETURN other.id AS id, other.name AS name, min(length(path)) AS distance
ORDER BY distance, name;
// Expected: Bob 1, Carol 1, Dave 2

// CustomerGraphService.RECOMMENDATION_QUERY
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
// Expected: p4 Clean Architecture 2, p2 Headphones 1

// The SAME query written as one MATCH pattern — a classic bug. Within one pattern a relationship
// may only be traversed once, so Carol (who bought Graph Databases AND Clean Architecture in the
// SAME order o3, i.e. via the same PLACED relationship) is silently excluded.
MATCH (c:Customer {id: 'c1'})-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)
WITH c, collect(DISTINCT p) AS bought
UNWIND bought AS p
MATCH (p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(peer:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
WHERE peer <> c AND NOT rec IN bought
RETURN rec.name AS name, count(DISTINCT peer) AS score
ORDER BY score DESC, name;
// Actual: Clean Architecture 1, Headphones 1   <- wrong score for Clean Architecture

// ProductService.RELATED_QUERY — frequently bought together
MATCH (p:Product {id: 'p1'})<-[:CONTAINS]-(o:Order)-[:CONTAINS]->(other:Product)
WHERE other <> p
RETURN other.id AS productId, other.name AS name, count(DISTINCT o) AS score
ORDER BY score DESC, name
LIMIT 5;
// Expected: Graph Databases 1, Headphones 1

// CustomerRepository.linkFriends — returns 0 when a customer does not exist
MATCH (a:Customer {id: 'c1'}), (b:Customer {id: 'does-not-exist'})
WHERE a <> b
MERGE (a)-[:FRIEND_OF]-(b)
RETURN count(*) AS linked;
// Expected: 0

// Full-text search over product names (index created by 01-schema.cypher / SchemaInitializer)
CREATE FULLTEXT INDEX product_search IF NOT EXISTS FOR (p:Product) ON EACH [p.name];
CALL db.awaitIndexes(60);
CALL db.index.fulltext.queryNodes('product_search', 'graph~ OR arch*') YIELD node, score
RETURN node.name AS product, round(score, 3) AS relevance;
