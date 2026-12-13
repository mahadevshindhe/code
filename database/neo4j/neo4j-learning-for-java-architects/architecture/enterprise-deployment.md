# Enterprise Deployment

From the single Docker container used in the labs to a production topology.

## Deployment options

| Option | Edition | HA | Ops effort | When |
|---|---|---|---|---|
| Single instance (VM/container) | Community | No (restart, restore from dump) | Low | Dev, test, non-critical internal tools, read models you can rebuild |
| Neo4j cluster on VMs/Kubernetes (Helm charts) | Enterprise | Yes (Raft primaries + secondaries) | High | Regulated, on-prem, full control |
| Neo4j AuraDB (managed) | Aura Professional / Business Critical / VDC | Yes (managed) | Lowest | Cloud-first teams; most new projects |

## Reference production topology (Enterprise)

See [diagrams/README.md, section 8](diagrams/README.md#8-enterprise-neo4j-deployment).

- **3 primaries** across 3 availability zones: Raft needs a majority, so one AZ can fail.
- **0..n secondaries** for read scale-out and analytics (GDS), replicated asynchronously.
- The **routing driver** (`neo4j://cluster-dns:7687`) learns the topology, sends writes to the leader and reads to followers. Spring `@Transactional(readOnly = true)` marks reads.
- **Backups** run online (`neo4j-admin database backup`) from a secondary to object storage. Test restores regularly.

## Kubernetes

Neo4j publishes Helm charts (`neo4j/neo4j`) for standalone and cluster deployments:

```bash
helm repo add neo4j https://helm.neo4j.com/neo4j
helm install graph neo4j/neo4j --set neo4j.name=graph --set neo4j.password=$NEO4J_PASSWORD \
     --set volumes.data.mode=defaultStorageClass --set neo4j.edition=community
```

Considerations:
- Use a **StatefulSet** with persistent volumes. Use a storage class with good fsync latency (premium SSD), because the transaction log is fsync-bound.
- Set memory **explicitly**: `server.memory.heap.max_size` and `server.memory.pagecache.size`. Container limit ≈ heap + page cache + about 1 GB OS/native.
- Never put the password in values files: use `neo4j.passwordFromSecret`.
- Pod anti-affinity: one Neo4j pod per node, spread across zones.

## Memory sizing (the most important tuning)

```
total RAM = heap + page cache + OS reserve (~1-2 GB)
page cache ≈ size of data/databases/<db>/ store files + 20% growth
heap       = 8-31 GB for transaction state and query execution (keep under 31 GB for compressed oops)
```

Start with `neo4j-admin server memory-recommendation --memory=<ram>`:

```powershell
docker compose exec neo4j neo4j-admin server memory-recommendation --memory=4g
```

## Security baseline

- TLS on Bolt and HTTPS (`server.bolt.tls_level=REQUIRED`), with certificates in `/ssl`.
- Turn off the default `neo4j` user for applications: create a service user with least-privilege roles (Enterprise RBAC). On Community there is a single admin user, so protect it at the network level.
- Network: Bolt only from the application subnets. Browser/HTTP only from admin networks, or disabled.
- Audit: Enterprise security log (`security.log`) for authentication and authorization events.

## Observability

| Signal | Community | Enterprise |
|---|---|---|
| Logs: `neo4j.log`, `debug.log`, `query.log` (slow queries) | yes | yes |
| `SHOW TRANSACTIONS`, `TERMINATE TRANSACTION` | yes | yes |
| Prometheus metrics endpoint, JMX/CSV metrics | no | yes |
| Ops Manager / Aura console | no | yes / Aura |

Application side: Spring Boot Actuator health, Micrometer driver metrics (pool usage and acquisition time), and tracing around service methods.

## Disaster recovery

| Strategy | RPO | RTO |
|---|---|---|
| Nightly `neo4j-admin database dump` (Community, offline) | 24 h | Restore time (minutes to hours) |
| Online backup + transaction logs (Enterprise) | Minutes | Minutes to hours |
| Cluster across AZs | ~0 (majority commit) | Seconds (automatic leader election) |
| Cross-region standby (secondary or restore) | Minutes | Minutes to hours |

If Neo4j is a **derived read model** (built from CDC), the ultimate DR is a rebuild from the source of truth. Make the rebuild scripted and tested.

## Cost considerations

- **Community** is free (GPLv3), but has no clustering, online backup, RBAC or metrics endpoint. Factor the downtime risk into the cost.
- **Enterprise** licensing is commercial and typically priced by cores/RAM. **Aura** is priced by memory size and tier.
- The largest cost driver is **RAM**, because the page cache should hold the graph. Model compactly (avoid huge string properties; keep blobs in object storage) to keep the instance small.
- Operations people and skills: a new database technology needs runbooks, monitoring and on-call knowledge. Count it in.
