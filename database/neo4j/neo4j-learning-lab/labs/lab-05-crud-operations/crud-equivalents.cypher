// Lab 05 — the Cypher behind each CRUD endpoint.
// Spring Data Neo4j generates statements equivalent to these (set logging level
// org.springframework.data.neo4j.cypher=DEBUG to see the exact ones). Here we write them by hand.

// CREATE  (POST /api/customers)
CREATE (c:Customer {id: 'lab5-zoe', name: 'Zoe', email: 'zoe@example.com', version: 0})
CREATE (a:Address {id: 'lab5-addr', street: '1 High St', city: 'Leeds', country: 'UK'})
CREATE (c)-[:LIVES_AT]->(a)
RETURN c.id AS id;

// READ one  (GET /api/customers/{id})
MATCH (c:Customer {id: 'lab5-zoe'})
OPTIONAL MATCH (c)-[:LIVES_AT]->(a:Address)
RETURN c {.id, .name, .email, address: a {.street, .city, .country}} AS customer;

// READ page  (GET /api/customers?page=0&size=20)
MATCH (c:Customer)
RETURN c.id AS id, c.name AS name
ORDER BY name SKIP 0 LIMIT 20;

// UPDATE with optimistic locking  (PUT /api/customers/{id})
// SDN adds "WHERE n.version = $expectedVersion" and increments the version.
// If 0 rows match, someone else updated it first -> OptimisticLockingFailureException -> HTTP 409.
MATCH (c:Customer {id: 'lab5-zoe'})
WHERE c.version = 0
SET c.name = 'Zoe Q', c.version = c.version + 1
WITH c
MATCH (c)-[:LIVES_AT]->(a:Address)
SET a.city = 'York'
RETURN c.name AS name, c.version AS version, a.city AS city;
// Expected: Zoe Q, 1, York

// DELETE  (DELETE /api/customers/{id}) — same as CustomerRepository.deleteWithAddress
MATCH (c:Customer {id: 'lab5-zoe'})
OPTIONAL MATCH (c)-[:LIVES_AT]->(a:Address)
DETACH DELETE c, a;
