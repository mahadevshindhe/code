# 16: Interview Questions for Solution Architects

Questions are grouped by level. Each answer is short, to the point you could give in an interview, with a link to the detailed doc.

## Fundamentals

**1. What is a graph database, and when do you need one?**
It stores entities as nodes and connections as first-class relationships with properties. You need one when the important queries follow relationships across multiple hops or an unknown depth: fraud rings, recommendations, IAM, impact analysis. ([01](01-graph-database-fundamentals.md))

**2. Explain index-free adjacency.**
Each node record points directly to its relationship chain. Following a relationship is a pointer dereference at a computable offset, so its cost does not depend on the total database size. Indexes are only needed to find starting points. ([02](02-neo4j-architecture.md))

**3. Labeled property graph vs RDF?**
LPG: nodes with labels, typed directed relationships, and properties on both; queried with Cypher/GQL; application-friendly. RDF: triples, global IRIs, ontologies and reasoning, SPARQL; strong for semantic interoperability. ([03](03-property-graph-model.md))

**4. How do you model a symmetric relationship like friendship?**
Store it once, in either direction, and query it undirected: `-[:FRIEND_OF]-`. Storing both directions doubles the writes and risks inconsistency. ([04](04-nodes-and-relationships.md))

**5. When does a property become a node?**
When several entities share the value **and** you traverse through it (for example, a phone number shared by fraudsters, or a city for "neighbours"). ([06](06-data-modeling.md))

## Cypher

**6. `CREATE` vs `MERGE`, and how can `MERGE` still create duplicates?**
`MERGE` matches the whole pattern and creates it if absent. `MERGE (a)-[:R]->(b:X {id:1})` creates `b` again if the full pattern is missing. Merge nodes separately, and back them with uniqueness constraints for concurrency safety. ([05](05-cypher-query-language.md))

**7. Why can't you write `*1..$depth`?**
Variable-length bounds are part of the plan structure, so they cannot be parameters. Validate an integer and format it in; never format strings into Cypher. ([Lab 06](../labs/lab-06-relationships-and-traversal/README.md))

**8. What is relationship uniqueness within a pattern, and how can it cause bugs?**
One `MATCH` pattern never traverses the same relationship twice. A recommendation pattern that goes through a customer's `PLACED` relationship twice (both products in one order) silently loses matches. Split the pattern into two `MATCH` clauses. ([Lab 09](../labs/lab-09-custom-cypher-queries/README.md))

**9. How do you do "top N per group"?**
A correlated `CALL (x) { ... ORDER BY ... LIMIT n }` subquery per outer row. ([05](05-cypher-query-language.md))

**10. `EXPLAIN` vs `PROFILE`?**
`EXPLAIN` shows the estimated plan without executing the query. `PROFILE` executes it and reports actual rows and db hits per operator. ([10](10-performance-and-optimization.md))

## Spring Boot and SDN

**11. What does `save()` do to relationships in SDN?**
It writes the entity and synchronises **all mapped relationships**: it creates the missing ones and deletes mapped-type relationships that are no longer in the object. So always load the full aggregate before saving. ([08](08-spring-data-neo4j.md))

**12. Why doesn't `Customer` map `FRIEND_OF` in this project?**
SDN loads the full mapped subgraph eagerly (there is no lazy loading). A self-referencing collection would load the entire connected network. Friend operations use explicit Cypher. (ADR-003)

**13. `@Query` vs `Neo4jClient`?**
`@Query` when the result maps to entities. `Neo4jClient` for scores, paths, projections and batch writes. Both join the Spring transaction.

**14. How does optimistic locking work in SDN?**
`@Version`: the update includes `WHERE n.version = $v` and increments the version. Zero matched rows gives an `OptimisticLockingFailureException`, which this project maps to 409. Nodes created by scripts must set `version`.

**15. How do you test Neo4j code?**
Unit tests with Mockito; `@DataNeo4jTest` and `@SpringBootTest` against Testcontainers (`@ServiceConnection`), using the production image; plus executing every Cypher script in CI. ([Lab 12](../labs/lab-12-testcontainers/README.md))

## Transactions and consistency

**16. What isolation does Neo4j provide?**
Read committed, with write locks held until commit. Guard against lost updates with `@Version`, explicit locks, or single-statement atomic updates. ([09](09-transactions-and-consistency.md))

**17. Why must `CALL {} IN TRANSACTIONS` run in an auto-commit transaction?**
Because it commits inner transactions itself. That is impossible inside an outer explicit or Spring transaction.

**18. What are bookmarks?**
Tokens that identify a committed transaction. Passing them guarantees a later read (possibly on a lagging replica) sees those writes. That is causal consistency.

## Performance

**19. How do you size memory?**
Page cache ≈ store size plus growth (the biggest lever). Heap 4-31 GB depending on concurrency and transaction size. Leave headroom for the OS. Use `neo4j-admin server memory-recommendation`. ([10](10-performance-and-optimization.md))

**20. How do you size the driver connection pool?**
Little's law: concurrent transactions ≈ throughput × duration, plus headroom. Use a short acquisition timeout. Keep the max lifetime below the LB idle timeout. The sum of all pools must stay below the server's Bolt thread limit.

**21. What is a super node, and what can you do about it?**
A node with a huge degree, so traversals through it explode. Bucket it (time buckets), exclude it with a label, cap the depth, check the degree before expanding, or demote it to a property.

**22. Fastest way to load 1 billion relationships?**
`neo4j-admin database import` offline into an empty database. For incremental loads: `UNWIND` batches of 1k-10k per transaction, with constraints created first.

## Operations, security and architecture

**23. What do you lose with Community Edition?**
Clustering/HA, online backup, RBAC/SSO, existence/key/type constraints, multiple databases, the pipelined/parallel runtime, the block format, and the metrics endpoint. ([13](13-scaling-and-deployment.md))

**24. How does a Neo4j cluster handle writes?**
Raft per database: the leader accepts writes, a majority of primaries must acknowledge, and secondaries replicate asynchronously for reads. Write throughput scales vertically.

**25. How do you prevent Cypher injection?**
Parameters for all values. Allowlist or sanitise labels, types and property names when they must be dynamic. ([11](11-security-and-governance.md))

**26. How do you back up Community?**
Offline `neo4j-admin database dump` (requires downtime), stored off-site, with regular restore tests. Or architect the graph as a rebuildable read model. ([12](12-backup-and-recovery.md))

**27. How do you introduce Neo4j next to PostgreSQL without dual writes?**
Outbox or CDC to Kafka, then idempotent `MERGE` consumers into Neo4j. The graph is an eventually consistent read model (CQRS). ([15](15-enterprise-architecture-patterns.md))

**28. When would you NOT use Neo4j?**
Tabular CRUD, heavy aggregation/BI, massive write scale-out (telemetry), blobs and documents without relationships, or when graph queries are rare and a recursive CTE suffices. ([14](14-neo4j-vs-relational-database.md))

**29. Why are graphs hard to shard?**
Relationships cross partition boundaries, so traversals turn into network hops. Neo4j scales per database vertically, and federates naturally partitioned data with composite databases.

**30. Design question: a real-time fraud check at onboarding under 50 ms.**
Model identifiers as nodes with uniqueness constraints. At onboarding, `MERGE` the applicant's identifiers, then run a bounded 2-3 hop traversal from those identifiers to known-fraud nodes or rings, excluding whitelisted super nodes. Keep the graph in the page cache, use read replicas for scoring, and run nightly GDS (WCC / PageRank) on a secondary to write back ring ids and scores. Return the path for explainability. Feed events through Kafka with idempotent ingestion. ([use-cases/fraud-detection](../use-cases/fraud-detection/README.md))

## Whiteboard exercises

1. Model a corporate org chart with matrix reporting and time-bound roles. Query "who was Alice's manager on 2025-03-01?"
2. Model a microservice landscape and write the query "all customer-facing apps affected by a Kafka cluster outage".
3. Design the ingestion for 50k events/s into Neo4j. Where is the bottleneck, and what do you change?
