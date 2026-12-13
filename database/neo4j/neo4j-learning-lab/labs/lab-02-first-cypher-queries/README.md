# Lab 02: First Cypher Queries

**Goal:** read and write a graph with `CREATE`, `MATCH`, `WHERE`, `RETURN`, `ORDER BY`, `LIMIT`, aggregations, `SET`, `MERGE`, `DELETE` and `DETACH DELETE`.
**Time:** 45 minutes. **Prerequisite:** [Lab 01](../lab-01-neo4j-docker-setup/README.md). **Reference:** [docs/05 Cypher](../../docs/05-cypher-query-language.md).

## Dataset

The lab builds its own small "team directory" graph, so it does not touch the CRM seed data:

```
(Ana:Employee)<-[:REPORTS_TO]-(Ben)<-[:REPORTS_TO]-(Cleo), (Dan)
(Employee)-[:WORKS_IN]->(Team {Platform | Payments})
(Employee)-[:HAS_SKILL {level}]->(Skill {Java | Cypher | Kubernetes})
```

## Run it

**Option A: Neo4j Browser (recommended for learning).** Open [first-queries.cypher](first-queries.cypher) and paste **one statement at a time** into the editor at <http://localhost:7474>. Each statement ends with `;`. Look at the result, the graph view and the summary line.

**Option B: all at once.**

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-02-first-cypher-queries/first-queries.cypher
```

## How to read a Cypher statement

```cypher
MATCH (e:Employee)-[s:HAS_SKILL]->(:Skill {name: 'Java'})   // 1. pattern: ASCII-art of the graph
WHERE s.level >= 4                                          // 2. filter on bound variables
RETURN e.name AS javaExpert, s.level AS level               // 3. projection
```

- `(e:Employee)` is a node with the variable `e` and the label `Employee`.
- `-[s:HAS_SKILL]->` is a relationship with the variable `s`, the type `HAS_SKILL`, and a direction.
- `{name: 'Java'}` is an inline property filter, shorthand for `WHERE skill.name = 'Java'`.

**Execution.** The planner picks a starting point, usually the most selective one: here `Skill {name:'Java'}`, a single node. It then *expands* along `HAS_SKILL` relationships to the employees. No join tables or index lookups happen per hop, because each node stores direct pointers to its relationships ("index-free adjacency", see [docs/02](../../docs/02-neo4j-architecture.md)).

## Expected results (verified)

| Query | Result |
|---|---|
| WHERE salary > 88000 and the title contains Engineer | Ben 110000, Cleo 90000 |
| Java experts (level >= 4) | Ana 5, Ben 4 |
| ORDER BY salary DESC SKIP 1 LIMIT 2 | Ben 110000, Cleo 90000 |
| Headcount per team | Payments 2 (avg 87500.0), Platform 2 (avg 130000.0) |
| After DETACH DELETE of Dan | employeesLeft = 3 |

## Exercises

1. Return each employee with their manager's name. Use `OPTIONAL MATCH` so that Ana, who has no manager, still appears.
2. Find employees who share at least one skill with Ana.
3. Why does `MATCH (d:Employee {id:'e4'}) DELETE d` fail while `DETACH DELETE` works?
4. Run the `MERGE (s:Skill {name: 'Neo4j'})` statement three times. How many Neo4j skill nodes exist?

<details><summary>Solutions</summary>

```cypher
// 1
MATCH (e:Employee) OPTIONAL MATCH (e)-[:REPORTS_TO]->(m) RETURN e.name, m.name;
// 2
MATCH (:Employee {name:'Ana'})-[:HAS_SKILL]->(s)<-[:HAS_SKILL]-(other) RETURN DISTINCT other.name;
// 3 Neo4j never leaves dangling relationships; DELETE of a connected node violates that.
// 4 One. MERGE matches the whole pattern first and creates it only if nothing matches.
```
</details>

## Checkpoint

- [ ] You can explain each clause in the file.
- [ ] You know when `MERGE` creates and when it matches.
- [ ] You know the difference between `DELETE` and `DETACH DELETE`.
