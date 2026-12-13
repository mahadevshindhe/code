# Use Case: Supply Chain

## Business problem

A supplier in one region has an outage. Which finished goods are at risk, in which warehouses, and which parts have no alternative source? Bills of materials (BOMs) are deep, shared hierarchies: the same chip goes into many assemblies. "Where-used" and "multi-level BOM explosion" are recursive questions, and recursion is what graphs do natively.

## Graph model

```mermaid
graph LR
    S[Supplier] -- "SUPPLIES {leadTimeDays}" --> P[Part]
    P -- "USED_IN {quantity}" --> A[Assembly]
    A -- "USED_IN {quantity}" --> FG[FinishedGood]
    FG -- SHIPPED_TO --> W[Warehouse]
```

## Architecture

```mermaid
graph LR
    ERP[ERP: BOMs, suppliers] --> ETL[Nightly + CDC sync]
    WMS[WMS: stock, shipments] --> ETL
    ETL --> N[(Neo4j)]
    RISK[Supply risk API<br/>Spring Boot] --> N
    ALERTS[Supplier alert feed] --> RISK
    PLAN[Planners dashboard] --> RISK
```

The ERP stays the system of record. Neo4j is a **connected read model** optimised for impact analysis.

## Queries and expected output (verified)

| Query | Result |
|---|---|
| Q1 Impact of a sup-chips outage | Drone X1 [Rotterdam DC], Smart Watch S2 [Singapore DC] |
| Q2 BOM explosion for Drone X1 (multiplied quantities) | Li-Ion Cell 4, MCU Chip 1 |
| Q3 Single-source parts | MCU Chip (ChipCo), Li-Ion Cell (CellWorks) |

Q2 shows path arithmetic: `reduce(q = 1, r IN relationships(path) | q * r.quantity)` multiplies the quantities along the BOM path.

## Spring Boot implementation

`GET /api/use-cases/supply-chain/suppliers/sup-chips/impact` (`UseCaseQueryService.supplierImpact`):

```json
[ {"finishedGood":"Drone X1","warehouses":["Rotterdam DC"]},
  {"finishedGood":"Smart Watch S2","warehouses":["Singapore DC"]} ]
```

## Enterprise considerations

- **Time-versioned BOMs:** BOMs change. Put `validFrom/validTo` on `USED_IN`, and filter on the planning date.
- **Quantities and lead times on relationships** enable what-if analysis: the critical path is the longest lead-time path.
- **Data volume:** BOM graphs reach millions of nodes, but traversals are local, a few levels deep. That is a good fit.
- **Sync:** CDC from the ERP (Debezium to Kafka to the Neo4j Kafka connector) keeps the graph minutes behind, not a day behind.
