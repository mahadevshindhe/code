// Lab 10 — transactions in Cypher.
// Every statement you send is ONE transaction: it fully commits or fully rolls back.
// Prerequisite: scripts/01-schema.cypher and scripts/02-seed-data.cypher are loaded.

// 1. Atomicity of a single statement: this creates an order with two lines in one transaction.
MATCH (c:Customer {id: 'c6'}), (p1:Product {id: 'p1'}), (p6:Product {id: 'p6'})
CREATE (c)-[:PLACED]->(o:Order {id: 'lab10-o1', orderedAt: datetime()})
CREATE (o)-[:CONTAINS {quantity: 1}]->(p1)
CREATE (o)-[:CONTAINS {quantity: 2}]->(p6)
RETURN o.id AS orderId;

// 2. A constraint violation rolls back the WHOLE statement. Try this one by hand in Browser
//    (it fails on purpose, so it is commented out here):
//
//    CREATE (:Customer {id: 'lab10-x', email: 'new@example.com'})
//    CREATE (:Customer {id: 'lab10-y', email: 'alice@example.com'});   // duplicate email
//
//    Result: Neo.ClientError.Schema.ConstraintValidationFailed, and lab10-x is NOT created.

// 3. Large writes: split into many small transactions with CALL { } IN TRANSACTIONS.
//    Needs an implicit (auto-commit) transaction. In Neo4j Browser prefix the query with :auto
UNWIND range(1, 1000) AS i
CALL (i) {
  CREATE (:AuditEvent {seq: i, at: datetime()})
} IN TRANSACTIONS OF 250 ROWS;
// 4 transactions of 250 rows each. A failure loses at most the current batch.

// 4. Error handling per batch (Neo4j 5.7+): continue with the next batch instead of failing.
UNWIND range(1, 10) AS i
CALL (i) {
  MATCH (e:AuditEvent {seq: i})
  SET e.checked = true
} IN TRANSACTIONS OF 5 ROWS ON ERROR CONTINUE REPORT STATUS AS s
RETURN s.transactionId IS NOT NULL AS ran, s.committed AS committed, count(*) AS rows;

// 5. Batched delete (the safe way to remove millions of nodes)
MATCH (e:AuditEvent)
CALL (e) {
  DETACH DELETE e
} IN TRANSACTIONS OF 500 ROWS;

// 6. Clean up the order from step 1
MATCH (o:Order {id: 'lab10-o1'}) DETACH DELETE o;

// 7. Inspect running transactions (useful when something hangs or holds locks)
SHOW TRANSACTIONS YIELD transactionId, currentQuery, status, elapsedTime
RETURN transactionId, currentQuery, status, elapsedTime;
