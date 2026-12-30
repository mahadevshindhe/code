# Resilience, Security and Hybrid Cloud

Previous: [Application, integration and data services](02-application-and-data-services.md) | [Module index](README.md) | Next: [Moving a Java application to Azure](04-java-migration-with-adm.md)

## 1. Topic overview

This note covers **resilience** and **disaster recovery**, **security and compliance**, and **hybrid** architecture, where cloud and on-premises systems work as one.

## 2. Why it matters

Moving to the cloud does not make a system reliable, secure or compliant. It gives you tools for that work. The provider is responsible for the building and hardware. You remain responsible for your data, your access rights and your recovery.

## 3. Key concepts

| Term | Question |
|---|---|
| **Availability** | How often does it work? |
| **RTO**, Recovery Time Objective | How long may it be down after a disaster? |
| **RPO**, Recovery Point Objective | How much recent data may be lost? |
| **High availability** | Does it continue when a *part* fails? |
| **Disaster recovery** | Can we return after a *large* failure? |
| **Backup** | Can we go back to an earlier state? |

Replication is *not* a backup. It copies a wrong deletion within seconds.

## 4. TOGAF terminology

| Topic | Relation to TOGAF | Label |
|---|---|---|
| Availability, recovery targets | Architecture requirements with measures | [TOGAF] |
| Security | A concern in all phases, with a Series Guide (G152) | [Series Guide] |
| Residual risk | Risk that remains after action | [TOGAF] |
| Hybrid | A possible target, or a Transition Architecture | [Practice] |

## 5. Detailed explanation

### Match the design to the failure

| Failure | Protection |
|---|---|
| One instance | Several copies, health checks |
| One zone | Copies in several zones, zone-redundant database |
| One region | Data and deployment ability in a second region |
| Wrong deletion or bad release | Backup with point-in-time restore, safe rollback |
| Attack that encrypts data | Backups that cannot be changed, separate access |
| Provider identity or global service | Agreed manual process |

Teams often invest in the third row and forget the fourth, which happens far more often.

### Recovery patterns

| Pattern | Typical recovery | Cost |
|---|---|---|
| Restore from backup | Hours to a day | Low |
| Data replicated, applications started when needed | Around an hour | Medium |
| Smaller copy always running | Minutes | High |
| Active in both regions | Near zero, if data conflicts are solved | Very high |

The figures are typical, not promises. Only your own rehearsal shows your RTO.

### Security and compliance

| Layer | Main measures |
|---|---|
| Identity | Multi-factor authentication, workload identity, limited administrator time |
| Network | Private endpoints, web firewall, deny by default |
| Application | Authorization per request, dependency scanning |
| Data | Classification, encryption, key management, retention |
| Operations | Central logs, threat detection, rehearsed response |

**Compliance is shared.** A provider's certificate covers the provider's part. You must still prove yours. For each obligation, record *requirement, control, evidence* and *owner*.

Data location deserves a precise question. "Where is it stored?" is not enough. Ask also about backups, logs, support access and any AI service that processes the data.

### Hybrid cloud

| Reason to stay hybrid | Kind |
|---|---|
| A migration takes several years | Temporary. Give it an end date |
| A system must stay near machines or people | Permanent |
| Law or contract | Permanent, or until it changes |

What to design:

- a private connection, with a second path
- identity across both sides
- names (DNS) in both directions
- behaviour when the link fails
- one view of monitoring
- the *delay* of each call. Ten calls of 20 ms are 200 ms

## 6. Architecture diagrams

### Meridian during Transition 2

```mermaid
flowchart TB
    U["Users"] --> FD["Front Door"]
    subgraph R1["Primary region, three zones"]
        A1["Claims, 6 pods"] --> D1[("PostgreSQL primary<br/>and zone standby")]
        E1["Event Hubs"]
    end
    subgraph R2["Second region"]
        A2["Claims, deployed<br/>when needed"] --> D2[("Read replica")]
        B2[("Protected backups")]
    end
    subgraph OP["On-premises"]
        PC["PolicyCore, Oracle<br/>until 2030"]
        BH["BillingHub, stays"]
    end
    FD --> A1
    FD -.->|"after failover"| A2
    D1 -->|"asynchronous copy"| D2
    D1 --> B2
    PC -->|"cover changes,<br/>private link"| E1
    E1 --> A1
    E1 -->|"billing adapter,<br/>nightly file"| BH
```

## 7. Real-world enterprise example

### What each failure means for claims

| Failure | Customer notices | Mechanism |
|---|---|---|
| One pod stops | Nothing | Other pods |
| One zone lost | Perhaps a short delay | Zone standby, pods in two other zones |
| Link to on-premises lost | Nothing at submission. Cover confirmed later | ADR-018, events wait |
| Region lost | Up to one hour without online claims | Replica, automated deployment |
| Bad data change | Corrected records | Point-in-time restore beside production, then repair |

The third row shows how an *application* decision, accepting the claim first, provided more resilience than any extra server.

### Finding the real RPO

The replica is copied asynchronously. During a storm test, the delay reached nine minutes, although normal delay was a few seconds. REQ-026 allows five. The cause was one long reporting query on the replica. Reporting was moved elsewhere, and an alert was set at two minutes.

**Test recovery under load.** The disaster and the peak may arrive together, especially in insurance.

### Compliance evidence

| Obligation | Control | Evidence | Owner |
|---|---|---|---|
| Data in approved regions | Azure Policy, deny | Compliance report | Platform lead |
| Claims kept 10 years | Retention rule, protected storage | Yearly test | Head of Claims |
| Access reviewed | Quarterly review | Signed result | System owners |

## 8. Java/Spring Boot implementation perspective

| Resilience need | In the application |
|---|---|
| Database failover | Retry the *whole transaction*, if it is safe to repeat |
| Slow dependency | Timeout, circuit breaker, bulkhead |
| Overload | Limit work in progress, and refuse early with status 429 or 503 |
| Restart | Graceful shutdown |
| Region change | No region names or addresses in code |

An alert on replication delay should compare with the *requirement*, and warn early:

```java
record RecoveryPoint(Duration objective) {

    enum Status { OK, WARNING, BREACHED }

    /** Warns at 40% of the objective, while there is still time to act. */
    Status check(Duration replicationDelay) {
        if (replicationDelay.compareTo(objective) > 0) {
            return Status.BREACHED;
        }
        Duration warningLevel = objective.multipliedBy(40).dividedBy(100);
        return replicationDelay.compareTo(warningLevel) >= 0 ? Status.WARNING : Status.OK;
    }
}
```

With an objective of five minutes, the warning starts at two.

## 9. Azure/cloud implementation perspective

| Need | Azure option |
|---|---|
| Zone redundancy | Zone-redundant tiers. Check each service in your region |
| Regional copy of PostgreSQL | Read replica in another region, promoted when needed |
| Regional copy of Azure SQL | Failover groups |
| Traffic change | Front Door health checks |
| Protected backup | Azure Backup with immutable vaults, immutable blob storage |
| Fault tests | Azure Chaos Studio |
| Security posture | Defender for Cloud |
| Security events | Microsoft Sentinel |
| Private link to on-premises | ExpressRoute, with VPN as a second path |
| Managing servers outside Azure | Azure Arc |

Event Hubs regional features differ by tier. Some copy only the configuration and *not the events*. Check exactly what yours does **[Verify]**. If events could be lost, plan to publish them again from the outbox.

## 10. Architecture decisions and trade-offs

| Decision | You gain | You accept |
|---|---|---|
| Second region ready | Faster recovery | Cost, regular tests |
| Active in two regions | Shortest outage | Data conflicts, complexity |
| Automatic failover | Speed | Risk of switching without need |
| Manual decision | Judgement | Delay, need for a named person |
| Long hybrid period | Lower migration risk | Two sets of costs and skills |

## 11. Common mistakes

- Using replication as a backup.
- Giving every system Tier 1.
- Never testing a restore.
- Assuming that a provider's certificate covers your application.
- Moving an application to the cloud while its busy database stays behind.
- Forgetting identity and DNS in the recovery plan.

## 12. Best practices

- Agree RTO and RPO with the business, with the cost beside them.
- Rehearse recovery twice a year, once under load.
- Name who may decide to fail over.
- Protect backups from the administrators of production.
- Give each hybrid connection an owner and, where possible, an end date.
- Connect each obligation to evidence.

## 13. Interview questions

1. **The business says it needs zero downtime. How do you respond?**
   I ask what an hour would cost, by process and time of year. Then I show two or three options with cost. Usually a few processes need strong protection, and others need much less.
2. **What is the difference between high availability and disaster recovery?**
   One continues when a part fails. The other returns after a large failure. You need both, plus backups for mistakes.
3. **What do you check first in a hybrid design?**
   Calls that cross the link: how many, how fast, and what happens when the link is down.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Risk that remains after mitigation is called:
   A) Initial risk  B) Residual risk  C) Business risk  D) Transition risk
   **Answer: B.**
2. When should security requirements first be considered?
   A) Phase D  B) Phase G  C) From the start of the architecture work  D) After release
   **Answer: C.**
3. **Scenario.** A review finds that a critical system has never tested its recovery plan. Release is next week. What is the best recommendation?
   A) Release, and mention it later
   B) Present the risk to its business owner with options, such as a short delay for a test or a controlled release with accepted risk and a date
   C) Cancel the project
   D) Write a longer recovery document
   **Best answer: B.**

## 15. Practical exercise

1. For one system, fill in the failure table from section 5.
2. Ask the business owner for RTO and RPO. Then ask what they would pay.
3. Restore one backup, and measure the time.
4. Choose one obligation, and write the control, evidence and owner.
5. Count the calls that cross a hybrid link for one user action.

**Check:** if you have never restored it, you do not know that you have a backup.

## 16. Summary and key takeaways

- Design for named failures, including human mistakes.
- Recovery targets are business decisions with a price.
- Only a rehearsal shows the real RTO and RPO.
- Certificates cover the provider, and evidence covers you.
- Hybrid is part of the architecture, for as long as it exists.

## 17. Further reading and official references

- [Azure Well-Architected Framework](https://learn.microsoft.com/azure/well-architected/)
- [Azure reliability documentation](https://learn.microsoft.com/azure/reliability/)
- [Shared responsibility in the cloud](https://learn.microsoft.com/azure/security/fundamentals/shared-responsibility)
- [PostgreSQL read replicas](https://learn.microsoft.com/azure/postgresql/read-replica/concepts-read-replicas)
- [Integrating Risk and Security (G152)](https://publications.opengroup.org/guides/togaf/g152)
