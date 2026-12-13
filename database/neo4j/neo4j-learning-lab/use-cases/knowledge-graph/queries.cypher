// Knowledge graph queries. Load dataset.cypher first.

// Q1 — Related documents by shared topics/entities (same as UseCaseQueryService.RELATED_DOCUMENTS)
// Expected for doc-1: doc-2 (3 shared: Graph Databases, Fraud Detection, Neo4j), doc-3 (1: Neo4j)
MATCH (d:Document {id: 'doc-1'})-[:ABOUT|MENTIONS]->(x)<-[:ABOUT|MENTIONS]-(other:Document)
RETURN other.id AS documentId, other.title AS title, collect(DISTINCT x.name) AS sharedConcepts,
       count(DISTINCT x) AS relevance
ORDER BY relevance DESC, title;

// Q2 — Semantic search: documents about "Databases" including narrower topics
// and documents mentioning entities related to them. Expected: doc-1, doc-2, doc-3
MATCH (:Topic {name: 'Databases'})-[:BROADER_THAN*0..3]->(t:Topic)
OPTIONAL MATCH (t)<-[:RELATED_TO]-(e:Entity)
WITH collect(DISTINCT t) + collect(DISTINCT e) AS concepts
UNWIND concepts AS concept
MATCH (d:Document)-[:ABOUT|MENTIONS]->(concept)
RETURN DISTINCT d.id AS documentId, d.title AS title ORDER BY documentId;

// Q3 — Orphan documents (no topic, no entity): candidates for (re)classification. Expected: doc-4
MATCH (d:Document)
WHERE NOT (d)-[:ABOUT|MENTIONS]->()
RETURN d.id AS documentId, d.title AS title;

// Q4 — Entity co-occurrence: which entities appear together most often
MATCH (a:Entity)<-[:MENTIONS]-(d:Document)-[:MENTIONS]->(b:Entity)
WHERE a.name < b.name
RETURN a.name AS entity, b.name AS coOccursWith, count(d) AS documents
ORDER BY documents DESC;
