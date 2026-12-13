// Lab 02 — first Cypher queries on a small, self-contained "team directory" graph.
// Labels: Employee, Team, Skill. Relationships: WORKS_IN, REPORTS_TO, HAS_SKILL.
// Runs top to bottom on any database; it only touches its own labels.

// ---------------------------------------------------------------------
// CREATE — create nodes and relationships in one pattern
// ---------------------------------------------------------------------
CREATE (platform:Team {name: 'Platform'}),
       (payments:Team {name: 'Payments'}),
       (java:Skill {name: 'Java'}),
       (cypher:Skill {name: 'Cypher'}),
       (k8s:Skill {name: 'Kubernetes'}),
       (ana:Employee {id: 'e1', name: 'Ana', title: 'Chief Architect', salary: 150000}),
       (ben:Employee {id: 'e2', name: 'Ben', title: 'Senior Engineer', salary: 110000}),
       (cleo:Employee {id: 'e3', name: 'Cleo', title: 'Engineer', salary: 90000}),
       (dan:Employee {id: 'e4', name: 'Dan', title: 'Engineer', salary: 85000}),
       (ben)-[:REPORTS_TO]->(ana),
       (cleo)-[:REPORTS_TO]->(ben),
       (dan)-[:REPORTS_TO]->(ben),
       (ana)-[:WORKS_IN]->(platform),
       (ben)-[:WORKS_IN]->(platform),
       (cleo)-[:WORKS_IN]->(payments),
       (dan)-[:WORKS_IN]->(payments),
       (ana)-[:HAS_SKILL {level: 5}]->(java),
       (ana)-[:HAS_SKILL {level: 4}]->(cypher),
       (ben)-[:HAS_SKILL {level: 4}]->(java),
       (ben)-[:HAS_SKILL {level: 3}]->(k8s),
       (cleo)-[:HAS_SKILL {level: 3}]->(java),
       (dan)-[:HAS_SKILL {level: 2}]->(cypher);
// Expected: "Added 9 nodes, Created 13 relationships, Set 27 properties, Added 9 labels"

// ---------------------------------------------------------------------
// MATCH + RETURN — find patterns
// ---------------------------------------------------------------------
MATCH (e:Employee)
RETURN e.name AS name, e.title AS title;
// Expected: 4 rows (Ana, Ben, Cleo, Dan)

// Pattern with a relationship: who works in which team?
MATCH (e:Employee)-[:WORKS_IN]->(t:Team)
RETURN t.name AS team, e.name AS employee;

// ---------------------------------------------------------------------
// WHERE — filter
// ---------------------------------------------------------------------
MATCH (e:Employee)
WHERE e.salary > 88000 AND e.title CONTAINS 'Engineer'
RETURN e.name AS name, e.salary AS salary;
// Expected: Ben 110000, Cleo 90000

// Filter on a relationship property
MATCH (e:Employee)-[s:HAS_SKILL]->(:Skill {name: 'Java'})
WHERE s.level >= 4
RETURN e.name AS javaExpert, s.level AS level;
// Expected: Ana 5, Ben 4

// ---------------------------------------------------------------------
// ORDER BY, SKIP, LIMIT
// ---------------------------------------------------------------------
MATCH (e:Employee)
RETURN e.name AS name, e.salary AS salary
ORDER BY salary DESC
SKIP 1 LIMIT 2;
// Expected: Ben 110000, Cleo 90000

// ---------------------------------------------------------------------
// Aggregations — grouping is implicit by the non-aggregated columns
// ---------------------------------------------------------------------
MATCH (e:Employee)-[:WORKS_IN]->(t:Team)
RETURN t.name AS team, count(e) AS headcount, avg(e.salary) AS avgSalary, collect(e.name) AS members
ORDER BY team;
// Expected: Payments 2 87500.0 [Cleo, Dan] | Platform 2 130000.0 [Ana, Ben]

// ---------------------------------------------------------------------
// SET — update properties and labels
// ---------------------------------------------------------------------
MATCH (e:Employee {id: 'e3'})
SET e.title = 'Senior Engineer', e.salary = toInteger(round(e.salary * 1.10)), e:Promoted
RETURN e.name AS name, e.title AS title, e.salary AS salary, labels(e) AS labels;
// Expected: Cleo, Senior Engineer, 99000, [Employee, Promoted]

// ---------------------------------------------------------------------
// MERGE — "match or create" (idempotent writes)
// ---------------------------------------------------------------------
MERGE (s:Skill {name: 'Neo4j'})
ON CREATE SET s.createdAt = datetime()
ON MATCH SET s.lastSeen = datetime()
RETURN s.name AS skill, s.createdAt IS NOT NULL AS created;
// Run it twice: the second run matches instead of creating a duplicate.

MATCH (d:Employee {id: 'e4'}), (s:Skill {name: 'Neo4j'})
MERGE (d)-[r:HAS_SKILL]->(s)
ON CREATE SET r.level = 1
RETURN d.name AS employee, r.level AS level;

// ---------------------------------------------------------------------
// DELETE vs DETACH DELETE
// ---------------------------------------------------------------------
// DELETE removes a relationship (or a node WITHOUT relationships).
MATCH (:Employee {id: 'e4'})-[r:HAS_SKILL]->(:Skill {name: 'Neo4j'})
DELETE r;

// Deleting a node that still has relationships fails with DELETE; DETACH DELETE removes them too.
MATCH (d:Employee {id: 'e4'})
DETACH DELETE d;

MATCH (e:Employee) RETURN count(e) AS employeesLeft;
// Expected: 3

// ---------------------------------------------------------------------
// REMOVE — remove a property or label
// ---------------------------------------------------------------------
MATCH (e:Promoted)
REMOVE e:Promoted
RETURN e.name AS name, labels(e) AS labels;

// ---------------------------------------------------------------------
// Clean up this lab's data
// ---------------------------------------------------------------------
MATCH (n) WHERE n:Employee OR n:Team OR n:Skill
DETACH DELETE n;
