# Multi-Region and Disaster Recovery

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Two numbers define the requirement:

- **RPO** (recovery point objective): how much **data** may be lost, measured in time.
- **RTO** (recovery time objective): how long may the **service** be down.

```mermaid
flowchart LR
    B["Last copy<br/>13:50"] -->|"RPO: lost data<br/>10 min"| X["Disaster<br/>14:00"] -->|"RTO: downtime<br/>45 min"| R["Service back<br/>14:45"]
```

| Term | Protects against |
|---|---|
| **High availability** | Failure of machines and zones, automatically |
| **Disaster recovery** | Loss of a region, *and* deleted or encrypted data |
| **Backup** | Wrong data: errors, attackers, administrators |

**Replication is not a backup.** A mistaken `DELETE` reaches all copies within milliseconds.

## 2. Why It Matters for an Architect

- **RPO and RTO are business decisions with a price tag.** Your job is to make that price visible.
- **RPO 0 across regions costs latency on every write.** Physics does not negotiate.
- **Many "active-active" systems have a hidden single point:** DNS, login, a central database, the pipeline.
- **Laws matter:** personal data may not be copied to every country.

## 3. What Can Fail?

| Failure | Frequency | Protection |
|---|---|---|
| Pod, node | Constantly | Several replicas |
| **Zone** (data centre) | Occasionally | 3 zones, synchronous replication |
| **Faulty release or configuration** | **Often** | Canary, rollback |
| **Deleted or damaged data** | Occasionally | Point-in-time recovery |
| Attack, account taken over | Rare, severe | Unchangeable backup in a separate account |
| Region | Rare | Second region |
| Provider's global control plane or login | Very rare | Plan for operation without it |

A multi-zone setup inside one region covers most hardware faults at a small extra cost. **Finish that first**, before discussing a second region.

> **Code:** `redundant` and `serial` in [`AvailabilityMath`](../../01-fundamentals/availability-and-reliability/src/main/java/com/sysdesign/availability/math/AvailabilityMath.java) calculate the gain. The formula assumes *independent* failures, and a faulty release hits both regions together.

## 4. Choosing a Strategy

| Strategy | In the second region | RPO | RTO | Relative cost |
|---|---|---|---|---|
| **Backup and restore** | Only backups | Hours | Hours to days | + |
| **Pilot light** | Database replica, rest switched off | Seconds to minutes | Tens of minutes | ++ |
| **Warm standby** | Everything, small | Seconds to minutes | Minutes | +++ |
| **Active-active** | Everything, full load | Near 0, with conflicts | Seconds to minutes | ++++ |

The times are typical orders of magnitude, and only a test provides yours.

```mermaid
flowchart TB
    Q1{"Cost of one day<br/>of downtime?"} -->|"bearable"| BR["Backup and restore"]
    Q1 -->|"high"| Q2{"One hour<br/>acceptable?"}
    Q2 -->|yes| PL["Pilot light"]
    Q2 -->|no| Q3{"Users worldwide who<br/>need low latency?"}
    Q3 -->|no| WS["Warm standby"]
    Q3 -->|yes| AA["Active-active,<br/>if the data allows it"]
```

Choose **per system**. Payment needs minutes, the internal wiki can wait until tomorrow. But include dependencies: payment with an RTO of 5 minutes is worthless if the login needs 4 hours.

## 5. Scenario: RPO 0 Across Regions?

"We must not lose anything" is quickly said. A write then has to wait for confirmation from the second region:

| Distance | Round trip, roughly | A transaction with 5 sequential writes |
|---|---|---|
| Between zones | about 1 ms | 5 ms |
| Frankfurt to Ireland | about 25 ms | 125 ms |
| Frankfurt to Virginia | about 90 ms | 450 ms |

```mermaid
sequenceDiagram
    participant A as App
    participant P as Primary, Frankfurt
    participant S as Replica, Ireland
    rect rgba(120,120,120,0.15)
        Note over A,S: asynchronous: fast, RPO = replication lag
        A->>P: commit
        P-->>A: ok
        P->>S: later
    end
    rect rgba(120,120,120,0.15)
        Note over A,S: synchronous: RPO 0, each commit waits
        A->>P: commit
        P->>S: replicate
        S-->>P: confirmed
        P-->>A: ok
    end
```

Synchronous also means: if the other region cannot be reached, you must stop writing or give up the guarantee. This is [CAP](../../01-fundamentals/cap-and-pacelc) in practice.

**A frequent compromise:** synchronous between zones, asynchronous between regions. For the few critical events, such as payments, additionally keep a durable record in the second region and reconcile afterwards.

> **Code:** [`LeaderFollower`](../../05-databases/replication/src/main/java/com/sysdesign/replication/LeaderFollower.java) shows synchronous and asynchronous modes, and `failover()` what is lost. [`ReplicationLatencyModel`](../../01-fundamentals/cap-and-pacelc/src/main/java/com/sysdesign/cap/pacelc/ReplicationLatencyModel.java) calculates the latency.

## 6. Scenario: The Course of a Failover

```mermaid
sequenceDiagram
    participant M as Monitoring
    participant H as On-call person
    participant D as Database
    participant T as Traffic control
    M->>H: region 1 not reachable from several places
    H->>H: decide: wait or switch?
    H->>D: fence the old primary
    H->>D: promote the replica in region 2
    H->>T: route traffic to region 2
    Note over T: DNS TTL and client caches<br/>delay the effect
    H->>M: check SLOs in region 2
    Note over D: later: compare lost writes,<br/>rebuild region 1 as replica
```

| Trap | Precaution |
|---|---|
| **Split brain:** both regions accept writes | Fence the old one *before* promoting the new one |
| Region 2 cannot create machines, because everyone switches now | Reserve capacity, or run warm |
| Clients keep the old address | Low TTL; check JVM DNS caching; anycast or a global load balancer |
| Region 2 has old configuration or quotas | Deploy to both, always |
| The runbook is in the failed region | Store it elsewhere, and on paper |
| Failover depends on the cloud's control plane | Prefer switches in the data plane, such as health checks |

**Automatic or manual?** Within a region: automatic. Between regions with possible data loss: usually a **human decision with one prepared command**. A false alarm that switches regions can be worse than the fault.

> **Code:** [`FailoverClient`](../../01-fundamentals/availability-and-reliability/src/main/java/com/sysdesign/availability/failover/FailoverClient.java) switches between endpoints, and [`DnsLoadBalancer`](../../02-networking-and-apis/dns/src/main/java/com/sysdesign/dns/lb/DnsLoadBalancer.java) routes by DNS.

## 7. Scenario: Active-Active and Conflicting Writes

A customer changes the shopping cart in Europe and at the same time in the USA. Which version applies?

| Approach | Idea | Fits |
|---|---|---|
| **Home region** per customer | All writes for a customer go to one region | **Most business systems** |
| Last writer wins | The newest timestamp applies | Loss is acceptable: profile picture |
| Merge (CRDT) | Mathematically combinable data | Counters, sets, carts |
| Global consensus database | Spanner, CockroachDB, Aurora DSQL | Strong consistency needed; accept latency |

```mermaid
flowchart LR
    E["Customer from Europe"] --> R1["Region EU<br/>home of A to M"]
    U["Customer from USA"] --> R2["Region US<br/>home of N to Z"]
    R1 <-->|"asynchronous replica,<br/>read only"| R2
```

With home regions, each record has **one** writing place, and conflicts do not arise. If a region fails, only its customers must move. The same division is called **cell-based architecture** inside one region and also limits the damage of faulty releases.

Unique values such as user names need one global decision. IDs must be generated without coordination; see [Unique ID Generation](../../07-distributed-systems/unique-id-generation).

> **Code:** [`MultiLeader`](../../05-databases/replication/src/main/java/com/sysdesign/replication/MultiLeader.java) compares last-writer-wins with merging. [`GCounter`](../../01-fundamentals/consistency-models/src/main/java/com/sysdesign/consistency/crdt/GCounter.java) and [`OrSet`](../../01-fundamentals/consistency-models/src/main/java/com/sysdesign/consistency/crdt/OrSet.java) are CRDTs.

## 8. Scenario: The Backup That Could Not Be Restored

The database is encrypted by attackers. Backups ran every night, but in the same account, and the attackers deleted them too.

**3-2-1-1-0:** 3 copies, on 2 kinds of storage, 1 at another location, 1 unchangeable or offline, **0 errors in the restore test**.

| Question | Good answer |
|---|---|
| Can an administrator delete all backups? | No: separate account, write-once storage |
| Can you return to 14:32? | Yes, point-in-time recovery from the log |
| How long does a restore take? | Measured: 2 TB at 200 MB/s need almost 3 hours |
| Do all systems fit together afterwards? | Planned: database, object storage and queues have different states |
| Are the encryption keys available? | Yes, backed up separately |

The calculation is worth it: `2,000,000 MB / 200 MB/s = 10,000 s ≈ 2.8 h`, plus index creation and checks. With an RTO of 1 hour, a restore is therefore not an option.

## 9. Practising

| Exercise | Frequency | Shows |
|---|---|---|
| Restore a backup automatically and check it | Weekly | Whether backups are usable, and the real duration |
| Discuss a scenario at the table | Quarterly | Gaps in the plan, unclear responsibilities |
| Fail over in a test environment | Quarterly | Technical errors |
| **Switch production to the other region** | Once or twice a year | The truth |

```mermaid
flowchart LR
    P["Plan"] --> T["Practise"] --> M["Measure<br/>real RPO, RTO"] --> G["Find gaps"] --> F["Repair"] --> P
```

The strongest form is to change the active region regularly as a normal routine. Then the emergency is an ordinary day.

**Chaos engineering** tests smaller faults the same way: a hypothesis, limited blast radius, a stop button, and first outside production.

## 10. Costs That Are Often Forgotten

- **Data transfer between regions** is charged per gigabyte, continuously.
- **Unused capacity:** with two active regions, each must be able to carry the full load, so at most 50 % utilisation. With three, about 67 %.
- **Double operation:** deployments, monitoring and secrets in each region.
- **Development:** idempotency, conflict handling and tests cost more than the machines.

Compare with the damage: `probability per year × duration × loss per hour`. If a region failure is expected every 5 years for 8 hours at 10,000 € per hour, that is 16,000 € per year. A warm standby for 200,000 € cannot be justified by this alone. Contracts, reputation or regulation may change the picture.

## 11. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Synchronous vs asynchronous | No loss; latency, dependence | Fast; loses the last seconds |
| Active-passive vs active-active | Simple; standby may not work when needed | Constantly proven, close to users; conflicts |
| Automatic vs manual failover | Fast; false alarms, split brain | Considered; slower |
| Second region vs second cloud | Same tools | Independent of one provider; lowest common denominator, double knowledge |
| Everything vs critical systems only | Uniform | Affordable; dependencies must be known |

## 12. Anti-patterns

- **RPO 0 and RTO 0 "for everything"** without a price.
- **Backups that were never restored.**
- **A standby that receives other versions** than production.
- **Replication regarded as a backup.**
- **A second region with a shared login, DNS or pipeline in the first.**
- **A runbook that only one person understands.**
- **Failback forgotten.** The way back is often harder than the way there.
- **Multi-cloud for availability** before a single region runs reliably.

## 13. Java / Spring Toolkit

| Need | Approach |
|---|---|
| Do not cache DNS too long | `networkaddress.cache.ttl` in the Java security properties |
| Renew connections after failover | HikariCP `max-lifetime`, driver with failover support |
| PostgreSQL: find the primary | JDBC URL with several hosts and `targetServerType=primary` |
| Repeat safely | [Idempotency](../../07-distributed-systems/idempotency) and [retries](../../09-microservices-patterns/retry-timeout-bulkhead) |
| Events in both regions | Kafka MirrorMaker 2, or the provider's replication |
| Region visible everywhere | Label in metrics, logs and traces |

```yaml
spring:
  datasource:
    url: jdbc:postgresql://db-a.example:5432,db-b.example:5432/orders?targetServerType=primary
    hikari:
      max-lifetime: 600000            # 10 min: connections move to the new primary
```

> **Code:** [`JvmDnsCache`](../../02-networking-and-apis/dns/src/main/java/com/sysdesign/dns/jvm/JvmDnsCache.java) shows how the JVM holds on to old addresses.

## 14. Design Checklist

- [ ] RPO and RTO are set per system and signed by the business
- [ ] Dependencies have at least the same targets
- [ ] The system survives the loss of a zone, and this is tested
- [ ] Backups are in a separate account, unchangeable and encrypted
- [ ] Restores run automatically, and their duration is measured
- [ ] Both regions receive every release and every configuration
- [ ] The old primary is fenced before a failover
- [ ] Capacity and quotas in the second region are sufficient
- [ ] The runbook is available outside the failed region
- [ ] Failover *and* failback have been practised
- [ ] Data residency rules are observed
- [ ] Lost or duplicate writes can be reconciled

---

## 15. Interview Questions

1. **RPO vs RTO?**
   RPO is the acceptable data loss, RTO the acceptable downtime. RPO determines replication and backup, RTO the degree of preparation.

2. **High availability vs disaster recovery?**
   The first handles expected faults automatically. The second handles rare, large damage, including wrong data.

3. **Why is replication not a backup?**
   It copies errors as well. You need older, unchangeable states.

4. **Can you have RPO 0 between continents?**
   Yes, with synchronous confirmation. But every write waits for the round trip, and a separation stops writing.

5. **How do you avoid write conflicts in active-active?**
   Preferably with a home region per customer. Otherwise by mergeable data types, or a global consensus database.

6. **How do you prevent split brain?**
   Fence the old primary first, by quorum, revoked rights or fencing tokens, and only then promote.

7. **Would you automate a region failover?**
   The steps yes, the decision usually not, because a false alarm can cause data loss.

8. **The board demands "active-active". What do you answer?**
   I ask for the cost of an outage and the required RPO and RTO, show variants with prices, and usually recommend a stable multi-zone setup plus a practised warm standby first.

---

## 16. References

- AWS, *Disaster Recovery of Workloads on AWS* (whitepaper)
- Google, *Site Reliability Engineering*, chapter 26, *Data Integrity*
- Martin Kleppmann, *Designing Data-Intensive Applications*, chapters on replication
- AWS Builders' Library, *Static stability using Availability Zones*
- Casey Rosenthal and Nora Jones, *Chaos Engineering* (2020)
- NIST SP 800-34, *Contingency Planning Guide*
