# Data Architecture

Previous: [Business Architecture](../Business-Architecture/README.md) | [Domains index](../README.md) | Next: [Application Architecture](../Application-Architecture/README.md) | Related: [Phase C: Data](../../03-Architecture-Development-Method/Phase-C-Information-Systems/data-architecture.md)

## 1. Topic overview

Data Architecture defines the information an enterprise needs, its meaning, ownership, movement and protection. This note covers modelling, governance, master data, quality, integration, privacy and analytics. It then designs a platform using PostgreSQL, Kafka, Redis and a data warehouse.

## 2. Why it matters

Microservices make data *harder*, not easier. In a monolith, one transaction and one join solved many problems. Once data is divided, you must decide who is right, how late a copy may be and what happens when messages arrive twice. Those are architecture decisions, not coding details.

## 3. Key concepts

| Model level | Purpose | Audience |
|---|---|---|
| **Conceptual** | Main entities and relationships in business terms | Business and architects |
| **Logical** | Attributes, keys and rules, independent of product | Architects and designers |
| **Physical** | Tables, indexes, topics and files | Engineers |

| Data type | Example | Usual handling |
|---|---|---|
| **Master data** | Customer, product | Few owners, widely shared |
| **Reference data** | Country and currency codes | Published centrally |
| **Transactional data** | Claim, payment | Owned by one domain |
| **Analytical data** | Claims trend by region | Derived, never the source of truth for operations |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Data entity | Something the business recognizes and holds data about | [TOGAF] |
| Logical / physical data component | Related data grouped independently of technology / as implemented | [TOGAF] |
| Data dissemination diagram | Shows how data entities, business services and applications relate | [TOGAF] |
| Data lifecycle diagram | Shows the states of an entity from creation to disposal | [TOGAF] |
| Data product, lakehouse, CDC | Common industry terms | [Practice] |

## 5. Detailed explanation

### Governance and ownership

Data governance decides who may define, change, use and delete data.

| Role | Responsibility |
|---|---|
| **Data owner** | Accountable for meaning, access and quality. A business leader |
| **Data steward** | Handles daily quality and definitions |
| **Data custodian** | Runs the storage and controls. Usually IT |

### Data quality

Measure what matters to the use:

| Dimension | Test for Meridian |
|---|---|
| Completeness | Does every active customer have a contact method? |
| Accuracy | Does the address match a trusted source? |
| Uniqueness | Is each person recorded once? |
| Timeliness | Did the change arrive within the agreed time? |
| Consistency | Does the policy count agree between systems? |

Fix quality at the source. Correcting it only in the warehouse leaves the wrong value in daily use.

### Lifecycle

Plan each stage: create, use, share, archive and delete. Deletion is the hardest, because copies exist in topics, caches, backups, reports and test systems.

### Master Data Management

| Style | How it works | Suits |
|---|---|---|
| **Registry** | Links identifiers and leaves data where it is | Quick overview, little disruption |
| **Consolidation** | Copies data into a hub for analysis | Reporting |
| **Coexistence** | Hub and sources update one another | Gradual change, but complex |
| **Centralized** | The hub is the only place to change the data | Strongest control, greatest change |

### Integration

| Style | Use when | Watch for |
|---|---|---|
| API | A current answer is needed | Dependence on availability |
| Events | Others react to a change | Duplicates, order and delay |
| Change data capture (CDC) | The source system cannot be changed | Exposes the internal table structure |
| Batch | Large volumes, no urgency | Late error discovery |

### Warehouse, lake, lakehouse and mesh

| | Main idea |
|---|---|
| **Warehouse** | Structured data, prepared for known questions |
| **Lake** | Raw data of many types, structured when read |
| **Lakehouse** | Lake storage with table features similar to a warehouse |
| **Data mesh** | An *organizational* approach: domains publish data as products on a shared platform |

A mesh is not a product. It needs mature domain teams, so it suits few organizations at the start.

### Security and privacy

- Classify data before choosing controls.
- Collect and copy only what has a purpose.
- Restrict by role, and record access to sensitive data.
- Encrypt in transit and at rest.
- Mask or generate data for test systems.

## 6. Architecture diagrams

### Conceptual model

```mermaid
erDiagram
    CUSTOMER ||--o{ POLICY : holds
    PRODUCT ||--o{ POLICY : "is basis for"
    POLICY ||--o{ CLAIM : "is claimed on"
    CLAIM ||--o{ PAYMENT : "is settled by"
    BROKER |o--o{ POLICY : sells
```

### Data platform

```mermaid
flowchart LR
    subgraph OPS["Operational"]
        CS["Customer<br/>Service"] --> P1[("PostgreSQL<br/>customer")]
        CL["Claims<br/>Service"] --> P2[("PostgreSQL<br/>claims")]
        CL -.->|"cache"| R[("Redis")]
    end
    P1 -->|"outbox"| K["Kafka topics"]
    P2 -->|"outbox"| K
    K -->|"customer summary"| CL
    K --> L["Raw storage"]
    subgraph AN["Analytical"]
        L --> W[("Data warehouse")]
        W --> BI["Reports"]
    end
```

## 7. Real-world enterprise example

### Designing Meridian's data architecture

**Each technology has one job**

| Technology | Job | What it is *not* |
|---|---|---|
| PostgreSQL | System of record for each service | A database shared between services |
| Kafka | Carries facts between domains | An excuse to avoid defining ownership |
| Redis | Speeds up repeated reads | The only copy of anything |
| Warehouse | Answers questions across domains | A source for operational decisions that need current data |

**Entity decisions**

| Entity | Owner | System of record | Shared through | Acceptable delay |
|---|---|---|---|---|
| Customer | Head of Customer Service | Customer Service | Events, API | 60 seconds |
| Policy | Policy Operations | Policy application | Events, API | 60 seconds |
| Claim | Head of Claims | Claims Service | Events | 5 minutes |
| Product | Product Management | Product Service | Events, API | 1 hour |

**Topic rules**

| Rule | Reason |
|---|---|
| Key by entity identifier | Keeps the order of changes for one customer |
| Never add partitions to a keyed topic without a plan | It changes which partition a key uses, and can break the order |
| Compatible schema changes only | Consumers upgrade at different times |
| No sensitive values in general topics | Copies are difficult to remove |

**Applying the retention requirement.** REQ-027 keeps claims records for ten years. The Claims Service holds the official record, Kafka keeps claim events for 30 days, Redis entries expire within minutes, and the warehouse stores claims without direct identifiers. Only one place must therefore meet the ten-year rule in full.

**MDM choice.** Meridian used a registry during Transition 1 to link customer identities, then moved to the centralized style as applications stopped changing customer data themselves.

## 8. Java/Spring Boot implementation perspective

### A consumer that survives duplicates and disorder

Phase C introduced the outbox, which may send an event more than once. The Claims Service keeps a small copy of customer data:

```sql
create table customer_summary (
    customer_id  uuid primary key,
    display_name text        not null,
    version      bigint      not null,
    updated_at   timestamptz not null default now()
);

insert into customer_summary (customer_id, display_name, version)
values (:customerId, :displayName, :version)
on conflict (customer_id) do update
   set display_name = excluded.display_name,
       version      = excluded.version,
       updated_at   = now()
 where customer_summary.version < excluded.version;
```

The final line does the work. A repeated or older event changes nothing. The producer must increase `version` with every change to the customer.

This suits events that carry the *current state*. For events that represent an action, such as "add 50 to the balance", store the processed event identifiers in the same transaction instead.

### Using Redis safely

| Practice | Reason |
|---|---|
| Give every entry an expiry time | Limits how long a wrong value lasts |
| Continue without Redis if it fails | A cache problem must not stop the service |
| Limit simultaneous reloads of a popular key | Protects the database when that key expires |
| Do not cache sensitive data without a clear need | Reduces exposure |

### Consistency choices

- Inside one service, use a database transaction.
- Between services, use a sequence of local steps with compensation, known as a saga.
- Show the user honest states, such as "Payment in progress".

## 9. Azure/cloud implementation perspective

| Need | Candidate service | Check first |
|---|---|---|
| PostgreSQL | Azure Database for PostgreSQL flexible server | Zone redundancy, extensions, connection limits |
| Kafka protocol | Event Hubs | Supported features, retention and tier |
| Redis | Azure Managed Redis | Persistence and eviction settings |
| Warehouse or lakehouse | Microsoft Fabric or Azure Databricks | Skills, cost model |
| Raw storage | Azure Data Lake Storage | Access model and lifecycle rules |
| Governance | Microsoft Purview | Coverage of your sources |

Many small service instances can use up PostgreSQL connections. Calculate *maximum instances × pool size* before setting the scaling limit, and consider a connection pooler.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Database per service | Independent change | No direct joins, and more to operate |
| Local copies through events | Works when the source is down | Late data and extra storage |
| Shared canonical model | One vocabulary | Slow agreement, and becomes a bottleneck |
| CDC from a legacy system | No change to old code | Consumers depend on old table design |
| Event sourcing | Complete history | Difficult queries, versioning and deletion |

Use event sourcing where the history itself has business value, not as a default.

## 11. Common mistakes

- Sharing a database "temporarily" with no end date.
- Assuming that Kafka delivers each message exactly once to your business logic.
- Treating Redis as permanent storage.
- Copying personal data into every topic.
- Building a lake with no owners or descriptions.
- Forgetting backups and logs when promising deletion.

## 12. Best practices

- Assign an owner before choosing a database.
- State the acceptable delay for each consumer.
- Version events, and test their compatibility in the build.
- Design consumers for duplicates from the start.
- Reconcile important copies regularly and report the differences.
- Record the reason for each copy of sensitive data.

## 13. Interview questions

1. **How would you replace a join across two services?**
   Decide on the need. Combine API results for small, current data. Keep a local copy through events for frequent use. Use the warehouse for analysis. If the two are always needed together, question the boundary.
2. **How do you guarantee exactly-once processing with Kafka?**
   Kafka transactions cover reading and writing within Kafka. For external effects such as a database, expect at-least-once delivery and make the consumer idempotent.
3. **When is MDM worthwhile?**
   When several systems hold the same important entity and conflicts cause measurable harm. Begin with ownership and matching rules, because a tool alone fixes neither.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which diagram shows how an entity is managed from creation to disposal?
   A) Data lifecycle diagram
   B) Platform decomposition diagram
   C) Value stream map
   D) Application communication diagram
   **Answer: A.**
2. Who should normally be accountable for the meaning and quality of customer data?
   A) The database administrator
   B) A business data owner
   C) The software vendor
   D) The project manager
   **Answer: B.**
3. **Scenario.** Three applications store different addresses for the same customer. Each project proposes its own correction. What should the architect recommend first?
   A) Copy the newest value everywhere each night
   B) Agree the owner and authoritative source, then plan how the others obtain it
   C) Buy an MDM product
   D) Accept the difference
   **Best answer: B.** A and C may become part of the solution, but neither decides who is right.

## 15. Practical exercise

1. Draw a conceptual model with five entities.
2. For each, record the owner, system of record, sharing method and acceptable delay.
3. Run the SQL above in a test database. Send version 2, then version 1, then version 2 again. Which value remains, and why?
4. List every place a deleted customer's data would remain.
5. Choose an MDM style and defend it.

**Check:** if step 4 lists fewer than five places, consider logs, backups, exports and test systems.

## 16. Summary and key takeaways

- Decide ownership first, then technology.
- Give PostgreSQL, Kafka, Redis and the warehouse one clear job each.
- Expect duplicates, delay and disorder, and design for them.
- Every copy of data has a cost, particularly when it must be deleted.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Customer Master Data Management (G21B)](https://publications.opengroup.org/guides/togaf/g21b)
- [Metadata Management (G234)](https://publications.opengroup.org/guides/togaf/g234)
- [Business Intelligence and Analytics (G238)](https://publications.opengroup.org/guides/togaf/g238)
- [PostgreSQL: INSERT and ON CONFLICT](https://www.postgresql.org/docs/current/sql-insert.html)
- [Apache Kafka: design](https://kafka.apache.org/documentation/#design)
