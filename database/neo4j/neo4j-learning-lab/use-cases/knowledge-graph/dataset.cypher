// Knowledge graph dataset: documents ABOUT topics, MENTIONS entities, and semantic links
// between concepts (Entity)-[:RELATED_TO]->(Topic), (Topic)-[:BROADER_THAN]->(Topic).

CREATE CONSTRAINT document_id IF NOT EXISTS FOR (d:Document) REQUIRE d.id IS UNIQUE;

MERGE (graphDb:Topic {name: 'Graph Databases'})
MERGE (fraud:Topic {name: 'Fraud Detection'})
MERGE (spring:Topic {name: 'Spring Framework'})
MERGE (databases:Topic {name: 'Databases'})
MERGE (neo4j:Entity {name: 'Neo4j'}) SET neo4j.type = 'Product'
MERGE (cypher:Entity {name: 'Cypher'}) SET cypher.type = 'Language'
MERGE (sdn:Entity {name: 'Spring Data Neo4j'}) SET sdn.type = 'Library'

MERGE (databases)-[:BROADER_THAN]->(graphDb)
MERGE (neo4j)-[:RELATED_TO]->(graphDb)
MERGE (cypher)-[:RELATED_TO]->(graphDb)
MERGE (sdn)-[:RELATED_TO]->(spring)

MERGE (d1:Document {id: 'doc-1'}) SET d1.title = 'Neo4j for Fraud Detection'
MERGE (d2:Document {id: 'doc-2'}) SET d2.title = 'Finding Fraud Rings with Cypher'
MERGE (d3:Document {id: 'doc-3'}) SET d3.title = 'Spring Data Neo4j in Practice'
MERGE (d4:Document {id: 'doc-4'}) SET d4.title = 'Quarterly Office Party Plan'

MERGE (d1)-[:ABOUT]->(graphDb)
MERGE (d1)-[:ABOUT]->(fraud)
MERGE (d1)-[:MENTIONS]->(neo4j)
MERGE (d2)-[:ABOUT]->(fraud)
MERGE (d2)-[:ABOUT]->(graphDb)
MERGE (d2)-[:MENTIONS]->(cypher)
MERGE (d2)-[:MENTIONS]->(neo4j)
MERGE (d3)-[:ABOUT]->(spring)
MERGE (d3)-[:MENTIONS]->(neo4j)
MERGE (d3)-[:MENTIONS]->(sdn);
