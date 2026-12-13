# 12: Backup and Recovery

## 1. What is it?

Creating restorable copies of the database, and the procedures to restore them, meeting defined RPO and RTO targets.

## 2. Why do we need it?

Hardware fails, people run `MATCH (n) DETACH DELETE n` on the wrong database, and ransomware happens. A graph that cannot be restored within the business's RTO is a business risk, whatever its query speed.

## 3. How does it work internally?

- **Dump (offline, Community and Enterprise):** `neo4j-admin database dump` writes a consistent archive of a **stopped** database.
- **Online backup (Enterprise):** `neo4j-admin database backup` copies the store from a running server, then catches up with the transaction logs, so you get a consistent point in time. It supports **differential** backups, and can run from a secondary.
- **Restore:** `neo4j-admin database load` (from a dump) or `neo4j-admin database restore` (from a backup), on a stopped database.
- **Transaction logs** retained on the server (`db.tx_log.rotation.retention_policy`) let recovery and differential backups replay changes.

## 4. Important concepts

| | Community | Enterprise |
|---|---|---|
| Offline dump/load | yes | yes |
| Online backup / restore | no | yes |
| Differential backup | no | yes |
| Backup from a secondary (no primary load) | n/a | yes |
| Point-in-time via tx logs | no | yes (to the last transaction in the backup chain) |

**RPO** (how much data you may lose) and **RTO** (how long you may be down) drive the choice.

## 5. Architecture explanation

```mermaid
graph LR
    subgraph Community
        N1[(Neo4j)] -- "stop → dump → start" --> D[neo4j.dump] --> OBJ1[(Object storage)]
    end
    subgraph Enterprise
        P[(Primary)] --> S[(Secondary)]
        S -- "online backup, differential" --> B[backup chain] --> OBJ2[(Object storage<br/>immutable, other region)]
    end
```

## 6. Hands-on: backup and restore with Docker (Community)

The official image runs Neo4j as the main process, so stop the database by running a **one-off container** on the same volume while the server container is stopped:

```powershell
# 1. Stop Neo4j (the volume stays)
docker compose stop neo4j

# 2. Dump the 'neo4j' database from the volume into .\backups (git-ignored)
New-Item -ItemType Directory -Force backups | Out-Null
docker run --rm -v neo4j-learning-for-java-architects_neo4j-data:/data -v ${PWD}/backups:/backups `
  neo4j:5.26-community neo4j-admin database dump neo4j --to-path=/backups

# 3. Start again
docker compose start neo4j
Get-ChildItem backups      # neo4j.dump
```

The volume name is `<project folder>_neo4j-data`. Check it with `docker volume ls`.

**Restore** (this replaces the current data):

```powershell
docker compose stop neo4j
docker run --rm -v neo4j-learning-for-java-architects_neo4j-data:/data -v ${PWD}/backups:/backups `
  neo4j:5.26-community neo4j-admin database load neo4j --from-path=/backups --overwrite-destination=true
docker compose start neo4j
```

**Test the restore:** run `MATCH (n) RETURN labels(n)[0], count(*)` and compare with the numbers from before the dump (seed data: Address 6, Category 3, Customer 6, Order 6, Product 6).

### Enterprise online backup (reference)

```bash
neo4j-admin database backup neo4j --from=secondary-1:6362 --to-path=/backups --type=AUTO   # full or differential
neo4j-admin database restore --from-path=/backups/neo4j-<timestamp>.backup neo4j --overwrite-destination=true
```

## 7. Comparison with RDBMS

| PostgreSQL | Neo4j |
|---|---|
| `pg_dump` (logical) | `neo4j-admin database dump` (offline, physical-ish archive) |
| `pg_basebackup` + WAL archiving (PITR) | Enterprise online backup + transaction logs |
| Replicas for HA | Cluster (Enterprise) |

## 8. Java and Spring Boot implementation

The application has no backup role, but it must **survive restores and failovers**:
- Driver retries on transient errors (`executeWrite`), and fails fast on `ServiceUnavailable`.
- The health check (`/actuator/health` includes neo4j) lets orchestrators stop routing traffic while the database is down.
- Idempotent ingestion (`MERGE`) lets you **replay events** from Kafka after restoring an older backup, closing the RPO gap.

## 9. Best practices

- Automate backups. Store copies off-site, encrypted, and immutable (object lock).
- **Test restores** regularly. An untested backup is not a backup.
- Back up `system` too on Enterprise (users, roles).
- Record the Neo4j version with each backup: restore onto the same or a compatible version.
- If the graph is a derived read model, document and test the **rebuild-from-source** path as the ultimate DR.

## 10. Common mistakes

- Copying `/data` files from a running server: an inconsistent store.
- `docker compose down -v` "to clean up" on a machine that holds the only copy.
- Backups on the same disk or VM as the database.
- Forgetting that a Community dump requires downtime. Schedule it.

## 11. When should a Solution Architect care?

Set RPO and RTO with the business. If the RPO is under 24 h without downtime windows, you need Enterprise online backup or a rebuildable architecture. Include restore drills in the operational readiness review.

## 12. Interview questions

1. Dump vs online backup: what is the difference, and which edition offers which?
2. How do you achieve a low RPO on Community?
3. Why must you never copy the data directory of a running instance?
4. How would you restore and then catch up from an event log?
5. What do you back up besides the user database on Enterprise?
