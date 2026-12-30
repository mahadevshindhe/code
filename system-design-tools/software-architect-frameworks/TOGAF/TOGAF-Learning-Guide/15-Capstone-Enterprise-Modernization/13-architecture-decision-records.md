# 13. Architecture Decision Records

Previous: [Architecture Definition Document](12-architecture-definition-document.md) | [Capstone index](README.md) | Next: [Review checklist](14-review-checklist.md)

In a real repository, each ADR is one file. They are together here for easier reading.

## Index

| ADR | Decision | Status |
|---|---|---|
| [002](#adr-002-replace-part-by-part) | Replace part by part, not at once | Accepted |
| [004](#adr-004-run-domain-services-on-aks) | Run domain services on AKS | Accepted |
| [006](#adr-006-use-postgresql-for-relational-data) | Use PostgreSQL for relational data | Accepted |
| 009 | Operate our own Kafka cluster | Superseded by 031 |
| 012 | Other teams use the Policy API, never PolicyCore's classes or tables | Accepted |
| [013](#adr-013-upgrade-policycore-to-java-21) | Upgrade PolicyCore to Java 21 | Accepted |
| [015](#adr-015-use-redis-only-for-copies) | Use Redis only for copies | Accepted |
| [018](../05-Architecture-Content-Framework/04-worked-document-set.md#3-architecture-decision-record) | Check cover after a claim is received | Accepted |
| 021 | Product is one modular application ([board review](../07-Architecture-Governance/04-worked-board-review.md#5-the-decision)) | Accepted |
| [024](#adr-024-move-policies-at-renewal) | Move policies at renewal | Accepted |
| [031](#adr-031-use-a-managed-event-service) | Use a managed event service | Accepted, replaces 009 |

Missing numbers are decisions inside single teams.

---

## ADR-002: Replace part by part

**Context.** The current landscape blocks all three goals. A vendor offers a complete policy platform in 18 months.

| Option | For | Against |
|---|---|---|
| A. Complete package | Removes duplication at once. One supplier | Heavy customization for agreed-value cover. One cutover near renewals |
| B. Rewrite everything, then switch | Clean design | 30 months without value. Every legal change made twice |
| **C. Part by part** | Value in steps, small risks | Two landscapes for about three years |

**Decision.** Option C.

**Consequences.** We need copies of data between old and new, and people who understand both. There must be a funded package for switching off.

**Revisit if** Transition 1 fails its checkpoint, or a package supports agreed-value cover without customization.

---

## ADR-004: Run domain services on AKS

**Context.** Four domain teams need automated deployment, scaling and network control. A platform team of five people is funded.

| Option | For | Against |
|---|---|---|
| **A. AKS** | Network control, one model for all services | Upgrades and skills |
| B. Azure Container Apps | Much less to operate | Less control over the network rules that we need |
| C. App Service for all | Simple | Less suitable for event consumers and many services |

**Decision.** AKS for domain services. App Service for BrokerPortal, which is a single web application.

**Consequences.** Cluster upgrades several times a year. Teams use the template and do not manage the cluster.

**Revisit if** the platform team falls below four people. Then B is the better choice.

---

## ADR-006: Use PostgreSQL for relational data

**Context.** Oracle costs are high, and its shared use is part of the problem. Each domain needs its own database.

| Option | For | Against |
|---|---|---|
| A. Oracle, separated by domain | Fewest changes to SQL | Licence cost for each environment |
| B. Azure SQL | Mature managed service, known at Northway | New for most Java teams |
| **C. PostgreSQL** | Skills available, managed on Azure, open source | Stored procedures must be rewritten |
| D. Cosmos DB | Very large scale | Our queries are relational. We do not need the scale |

**Decision.** Option C, with one database for each domain.

**Consequences.** 140 stored procedures are examined. Most of the logic moves to Java with tests. Reports no longer join across domains, and use the reporting store.

**Revisit if** a domain has a measured need that PostgreSQL cannot meet.

---

## ADR-013: Upgrade PolicyCore to Java 21

**Context.** PolicyCore runs on Java 8 and an application server without support. It will be switched off in 2030, and carries critical business until then.

| Option | For | Against |
|---|---|---|
| A. Leave it, isolated | No cost now | Breaks goal G3 for three years. A security problem could not be corrected |
| B. Buy special support | Quick | Expensive, and problems with libraries remain |
| **C. Upgrade to Java 21 and an executable Spring Boot application** | Supported, automated deployment, shared monitoring | 1.2 million for a system that will end |
| D. Upgrade to Java 25 at once | Longer support | Two older libraries were not ready when tested |

**Decision.** Option C. New services also start with Java 21. The platform team tests Java 25, and it becomes the standard for new services when the trial succeeds.

**Consequences.** The work also gives us tests that record present behaviour. WP4 to WP6 need these anyway.

**Revisit if** the switch-off moves earlier than mid-2028.

---

## ADR-015: Use Redis only for copies

**Context.** Product pages and quotation read the same product versions very often. Teams also want to store sessions and "temporary" business data in Redis.

**Decision.** Redis may hold only data that can be created again from another source. Losing all of Redis may make the system slower, but never wrong.

| Allowed | Not allowed |
|---|---|
| Published product versions | The only copy of a quote |
| Web sessions, if users can sign in again | Queue of unprocessed claims |
| Counters for limits | Cover decisions |

**Consequences.** Each entry has an expiry time. A test in each service empties Redis under load. The database must survive that moment, so entries expire at slightly different times, and only one request at a time loads a missing entry.

**Revisit if** a measured need appears for a primary data store in memory.

---

## ADR-024: Move policies at renewal

**Context.** Policies must leave PolicyCore by October 2029. Contracts last one year. No major cutover may take place from December to February.

| Option | For | Against |
|---|---|---|
| A. All in one weekend | Short, with one difficult time | One large failure. Contracts change in the middle |
| **B. At renewal, and the rest in one planned step** | Small daily steps. The customer receives new documents anyway | Two systems for about a year |
| C. Never. Let old policies run out | Simple | Renewals would still create policies there |

**Decision.** Option B. A trial starts with renewals from 15 November 2028. Regular movement runs from March 2029. The remaining group moves in October 2029.

**Consequences.** Staff need one search over both systems, which the Policy application provides. Both price calculations are compared during the trial.

**Revisit if** more than 1% of the trial policies show a price difference that nobody can explain.

---

## ADR-031: Use a managed event service

**Supersedes** ADR-009, in which we chose to operate Kafka ourselves.

**Context.** The platform team spends about 30% of its time on brokers: upgrades, disks and partitions. We use ordinary producers and consumers, and no Kafka Streams or special connectors.

| Option | For | Against |
|---|---|---|
| A. Continue with our own Kafka | Complete control and all functions | Time of a small team |
| B. Managed Apache Kafka from a partner | Complete Kafka | Another supplier, higher cost |
| **C. Azure Event Hubs with the Kafka protocol** | No brokers to operate. Clients stay the same | Not every Kafka function |

**Decision.** Option C. Contract tests ran against both for four weeks before the change.

**Consequences.** Teams may use only the functions on the tested list. Kafka's protocol stays our interface, so that a return to B is possible.

**Revisit if** two teams have a justified need for Kafka Streams or other unsupported functions.

> **Learn from this pair:** ADR-009 was not a mistake. When it was written, the team wanted to learn and expected special needs. Its *revisit* line named the condition, and later the condition was met. That is how decisions should age.
