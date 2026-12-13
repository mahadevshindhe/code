# 13: Scaling and Deployment

## 1. What is it?

How Neo4j scales reads and writes, provides high availability, and is deployed: a single instance, a cluster, Kubernetes, or managed Aura.

## 2. Why do we need it?

Architects must match the topology to the availability and throughput NFRs, and know the hard limits (single writer per database) before committing to a design.

## 3. How does it work internally?

### Clustering (Enterprise, Neo4j 5)

- Servers host databases in one of two modes: **primary** or **secondary**.
- **Primaries** form a **Raft** consensus group per database. One is the **leader** and accepts writes. A commit needs a **majority** (2 of 3, 3 of 5). Leader failure triggers an automatic election in seconds.
- **Secondaries** replicate asynchronously by pulling transaction logs. They serve reads and analytics and do not vote, so they are cheap to add.
- **Routing:** the driver (`neo4j://`) fetches a routing table and sends write transactions to the leader and read transactions to followers and secondaries.
- **Causal consistency:** bookmarks ensure a read sees the session's earlier writes, even on a lagging secondary.

### Scaling dimensions

| Dimension | How |
|---|---|
| Read throughput | Add secondaries (or followers); use `readOnly` transactions |
| Write throughput | **Vertical**: one leader per database. Faster disks and more cores. Batch writes. Several databases with different leaders |
| Data size | Vertical (RAM for the page cache), up to TBs. Beyond that: **composite databases** (federation/sharding at the query level, Enterprise), or the property sharding of newer versions |
| Availability | 3+ primaries across zones |
| Analytics isolation | A dedicated secondary for GDS |

## 4. Important concepts: Community vs Enterprise

| Feature | Community | Enterprise / Aura |
|---|---|---|
| Clustering, HA, automatic failover | ✗ | ✓ |
| Read replicas (secondaries) | ✗ | ✓ |
| Multiple user databases | ✗ (one) | ✓ |
| Composite (federated) databases | ✗ | ✓ |
| Online backup | ✗ | ✓ |
| Slotted runtime | ✓ | ✓ |
| Pipelined & parallel runtime | ✗ | ✓ |
| Block storage format | ✗ | ✓ (default) |
| RBAC, fine-grained security, SSO | ✗ | ✓ |
| Existence, key and type constraints | ✗ | ✓ |
| Prometheus/JMX metrics | ✗ | ✓ |
| Hot-standby DR | ✗ | ✓ |
| License | GPLv3 | Commercial / SaaS |

## 5. Architecture explanation

See [architecture/diagrams, diagram 8](../architecture/diagrams/README.md#8-enterprise-neo4j-deployment) and [architecture/enterprise-deployment.md](../architecture/enterprise-deployment.md).

```mermaid
graph LR
    W[Write tx] --> L[(Leader)]
    L -- Raft --> F1[(Follower)] & F2[(Follower)]
    L -- async --> S[(Secondary)]
    R[Read tx] --> F1 & F2 & S
```

## 6. Real-world deployment patterns

| Pattern | Topology |
|---|---|
| Internal tool, rebuildable read model | Community single instance + nightly dump + rebuild script |
| Customer-facing OLTP | 3 primaries over 3 AZs + 1-2 secondaries |
| OLTP + heavy analytics | Cluster + dedicated GDS secondary |
| Cloud-first | AuraDB Professional or Business Critical |
| Multi-region | Primaries in one region (write latency) + secondaries in others (local reads) + backups cross-region |

## 7. Comparison with other databases

| | Neo4j | PostgreSQL | MongoDB |
|---|---|---|---|
| Write scaling | Single leader per DB | Single primary (sharding via extensions) | Native sharding |
| HA | Raft cluster (Enterprise) | Streaming replication + Patroni | Replica sets |
| Why not shard graphs naively? | Traversals cross shard boundaries, so network hops replace pointer hops | n/a | Documents are self-contained, so sharding is natural |

Graphs are hard to shard because **relationships do not respect partition boundaries**. Neo4j's answer is vertical scale per database plus composite databases for data that partitions naturally (per tenant, per region).

## 8. Java and Spring Boot implementation

```yaml
spring.neo4j.uri: neo4j://graph-cluster.internal:7687     # routing scheme
```

```java
@Transactional(readOnly = true)   // routed to readers
public List<Recommendation> recommendations(...) { ... }
```

Nothing else changes between a single instance and a cluster. That is why the labs already use `@Transactional(readOnly = true)`.

### Local deployment in this repo

`docker-compose.yml`: a single Community container, named volumes, a health check, `restart: unless-stopped`, ports 7474/7687, and memory settings. See [Lab 01](../labs/lab-01-neo4j-docker-setup/README.md).

## 9. Best practices

- Use `neo4j://` from day one.
- Mark read transactions as read-only.
- Use an odd number of primaries (3 or 5), spread over failure domains.
- Size every server for the full graph (each holds a full copy).
- Keep GDS and analytics off the primaries.

## 10. Common mistakes

- Assuming adding servers increases write throughput.
- Two primaries (no majority after one failure).
- Using `bolt://` to a cluster member (no routing: writes fail on followers).
- Running Community in production for a 24×7 SLA.

## 11. When should a Solution Architect care?

Decide the edition early: HA, security and backup needs usually decide it. For write-heavy workloads beyond one leader's capacity, reconsider the model (partition by tenant, composite databases) or the technology.

## 12. Interview questions

1. How does Neo4j clustering achieve HA, and what does a majority commit mean?
2. Primaries vs secondaries?
3. Why are graphs hard to shard?
4. How does the driver know where to send a write?
5. What would make you choose AuraDB over a self-managed cluster?
