// Dependency analysis queries. Load dataset.cypher first.

// Q1 — Blast radius of a vulnerable library (same as UseCaseQueryService.DEPENDENCY_IMPACT)
// Expected for log4j-core: payment-service (1 hop), checkout-api (2), web-shop (3)
MATCH path = (impacted:Component)-[:DEPENDS_ON*1..6]->(:Component {name: 'log4j-core'})
RETURN impacted.name AS component, [l IN labels(impacted) WHERE l <> 'Component'][0] AS type, min(length(path)) AS hops
ORDER BY hops, component;

// Q2 — Everything web-shop needs at runtime (downstream dependencies)
MATCH (:Component {name: 'web-shop'})-[:DEPENDS_ON*1..6]->(dep:Component)
RETURN DISTINCT dep.name AS dependency ORDER BY dependency;

// Q3 — Teams to notify when jackson-databind must be patched
MATCH (c:Component)-[:DEPENDS_ON*1..6]->(:Component {name: 'jackson-databind'})
WHERE c.owner IS NOT NULL
RETURN DISTINCT c.owner AS team ORDER BY team;

// Q4 — Circular dependencies (should return nothing in a healthy architecture)
MATCH path = (c:Component)-[:DEPENDS_ON*2..6]->(c)
RETURN [n IN nodes(path) | n.name] AS cycle;

// Q5 — Most depended-upon components (fan-in): candidates for extra hardening
MATCH (c:Component)<-[:DEPENDS_ON*1..6]-(dependant:Component)
RETURN c.name AS component, count(DISTINCT dependant) AS dependants
ORDER BY dependants DESC, component LIMIT 5;
