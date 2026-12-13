# Use Case: Social Network

## Business problem

Platforms with users who connect (customers, employees, members) need "people you may know", influence measures, degrees of separation and community detection. These are inherently multi-hop questions over a highly connected, uneven graph. A relational join of friendships with itself, k times, gets slower with every hop and with table size.

## Graph model

The CRM `FRIEND_OF` graph:

```mermaid
graph LR
    Alice((Alice)) --- Bob((Bob))
    Alice --- Carol((Carol))
    Bob --- Dave((Dave))
    Carol --- Dave
    Dave --- Eve((Eve))
    Eve --- Frank((Frank))
```

`FRIEND_OF` is symmetric. It is **stored once** (in one arbitrary direction) and **queried without direction** `-[:FRIEND_OF]-`. Storing both directions doubles the writes and the risk of inconsistency, and brings no read benefit in Neo4j.

## Architecture

The same service as the CRM: `CustomerController` serves `/friends`, `/network`, `/common-friends` and `PUT /friends/{id}`, all running on `CustomerGraphService` / `CustomerRepository`. See [architecture/neo4j-spring-boot-architecture.md](../../architecture/neo4j-spring-boot-architecture.md).

## Queries and expected output (verified)

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /use-cases/social-network/queries.cypher
```

| Query | Result |
|---|---|
| Q1 People you may know (Alice) | Dave, 2 mutual friends via Bob and Carol |
| Q2 Degree centrality | Dave 3; Alice, Bob, Carol, Eve 2; Frank 1 |
| Q3 Degrees of separation Alice to Frank | 4: Alice, Bob, Dave, Eve, Frank |
| Q4 Triangles | none (Bob and Carol are not friends) |
| Q5 Reachable from Frank without Eve | 0, so Eve is a bridge |
| Q6 Network neighbours in the same city (Carol) | Eve (Paris) |

## Spring Boot implementation and API

| Endpoint | Cypher | Verified response for seed data |
|---|---|---|
| `GET /api/customers/c1/friends` | `CustomerRepository.findFriends` | Bob, Carol |
| `GET /api/customers/c1/network?depth=2` | `CustomerGraphService.NETWORK_QUERY` | Bob 1, Carol 1, Dave 2 |
| `GET /api/customers/c1/common-friends?otherId=c4` | `CustomerRepository.findCommonFriends` | Bob, Carol |
| `PUT /api/customers/c1/friends/c6` | `CustomerRepository.linkFriends` (MERGE) | 204, idempotent |

## Enterprise considerations

- **Celebrities and super nodes:** a node with millions of relationships makes every traversal through it expensive. Mitigations: cap the depth, stop expanding at high-degree nodes (`WHERE COUNT { (n)--() } < 10000`), or model followers differently (fan-out buckets).
- **Privacy:** friend lists are personal data. Enforce visibility rules in the query (`WHERE other.visibility = 'PUBLIC' OR ...`), not after fetching.
- **Analytics** (community detection, betweenness for true bridge detection) belongs to GDS on a separate instance, not to request-time Cypher.
- **Depth limits are product decisions:** "3rd-degree connections" is a UX feature *and* a performance guard.
