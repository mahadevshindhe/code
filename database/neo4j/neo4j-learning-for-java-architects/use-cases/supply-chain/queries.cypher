// Supply chain queries. Load dataset.cypher first.

// Q1 — Impact of a supplier outage (same as UseCaseQueryService.SUPPLIER_IMPACT)
// Expected for sup-chips: Drone X1 -> [Rotterdam DC], Smart Watch S2 -> [Singapore DC]
MATCH (s:Supplier {id: 'sup-chips'})-[:SUPPLIES]->(:Part)-[:USED_IN*1..5]->(fg:FinishedGood)
OPTIONAL MATCH (fg)-[:SHIPPED_TO]->(w:Warehouse)
RETURN fg.name AS finishedGood, collect(DISTINCT w.name) AS warehouses
ORDER BY finishedGood;

// Q2 — Bill of materials for a finished good, with multiplied quantities
// Expected for Drone X1: MCU Chip x1, Li-Ion Cell x4
MATCH path = (p:Part)-[:USED_IN*1..5]->(:FinishedGood {name: 'Drone X1'})
RETURN p.name AS part, reduce(q = 1, r IN relationships(path) | q * r.quantity) AS unitsPerDrone
ORDER BY part;

// Q3 — Single-source risk: parts with exactly one supplier
MATCH (p:Part)<-[:SUPPLIES]-(s:Supplier)
WITH p, collect(s.name) AS suppliers
WHERE size(suppliers) = 1
RETURN p.name AS part, suppliers[0] AS onlySupplier;
