// Fraud detection queries. Load dataset.cypher first.

// Q1 — Pairs of people sharing identifiers (same query as UseCaseQueryService.FRAUD_RINGS)
// Expected: Ivan-Judy [Device], Ivan-Mallory [BankAccount], Judy-Mallory [PhoneNumber]
MATCH (p:Person)-[:USES|HAS_PHONE|OWNS_ACCOUNT]->(shared)<-[:USES|HAS_PHONE|OWNS_ACCOUNT]-(other:Person)
WHERE p.name < other.name
WITH p, other, collect(DISTINCT labels(shared)[0] + ':' + coalesce(shared.id, shared.number)) AS sharedItems
RETURN p.name AS person, other.name AS linkedTo, sharedItems, size(sharedItems) AS strength
ORDER BY strength DESC, person, linkedTo;

// Q2 — The whole ring reachable from one suspect through shared identifiers
// Expected: ['Ivan', 'Judy', 'Mallory']
MATCH (suspect:Person {name: 'Ivan'})-[:USES|HAS_PHONE|OWNS_ACCOUNT*0..6]-(member:Person)
RETURN collect(DISTINCT member.name) AS ring;

// Q3 — Circular money flows of 3 to 5 hops (round-tripping)
// Expected: one cycle Ivan -> Judy -> Mallory -> Ivan (reported once per starting person: 3 rows)
MATCH path = (a:Person)-[:SENT*3..5]->(a)
RETURN a.name AS start, [n IN nodes(path) | n.name] AS cycle,
       reduce(total = 0, r IN relationships(path) | total + r.amount) AS amountMoved;

// Q4 — Risk score per person: number of other people reachable through shared identifiers
MATCH (p:Person)
OPTIONAL MATCH (p)-[:USES|HAS_PHONE|OWNS_ACCOUNT]->()<-[:USES|HAS_PHONE|OWNS_ACCOUNT]-(other:Person)
RETURN p.name AS person, count(DISTINCT other) AS sharedIdentityLinks
ORDER BY sharedIdentityLinks DESC, person;
