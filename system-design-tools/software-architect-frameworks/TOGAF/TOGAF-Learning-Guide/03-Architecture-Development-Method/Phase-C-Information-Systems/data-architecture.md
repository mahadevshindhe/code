# Phase C: Data Architecture

[Phase C index](README.md) | Next: [Application Architecture](application-architecture.md)

## 1. Topic overview

This part of Phase C defines the data the business needs, who is responsible for it, and how it is shared, protected and migrated.

## 2. Why it matters

Applications are replaced every few years, but data outlives them. Most difficult modernizations are difficult because of data: hidden sharing, unclear meaning and poor quality. A new service that still writes to the old shared tables has changed very little.

## 3. Key concepts

| Concept | Meaning |
|---|---|
| **Data entity** | Something the business keeps information about, such as Customer |
| **Data owner** | The *business* role accountable for meaning, quality and access |
| **System of record** | The one application with authority to create and change the entity |
| **Copy** | Data held elsewhere for use, which may be slightly out of date |

Ownership has two sides: a business owner decides what is correct, and a system of record enforces it.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Data Architecture | The structure of the enterprise's major types and sources of data, and its logical and physical data assets and management resources | [TOGAF] |
| Data entity | A thing the business recognizes and holds data about | [TOGAF] |
| Logical data component | A grouping of related data entities, independent of technology | [TOGAF] |
| Physical data component | How that grouping is implemented | [TOGAF] |
| System of record, outbox, CDC | Common engineering terms | [Practice] |

## 5. Detailed explanation

### Objective

Develop a Target Data Architecture that supports the Business Architecture and the vision, and identify roadmap components from the gaps.

### Activities

Within the nine-step pattern, the data-specific work is to:

1. list the main entities and agree their definitions
2. record which applications create, read, update and delete each entity
3. assign owners and systems of record
4. define how data is shared
5. set retention, privacy and quality requirements
6. identify what must be migrated

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Business capabilities and value streams from Phase B | Data sections of the draft Architecture Definition Document |
| Data principles | Data sections of the draft Architecture Requirements Specification |
| Existing models and data standards | Data components of the Architecture Roadmap |
| Regulatory requirements | |

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Business data owners | Meaning and quality |
| Privacy and compliance | Lawful use, access and retention |
| Reporting and analytics | Consistency and history |
| Application teams | Practical access and performance |
| Database administrators | Integrity, recovery and migration |

### Artifacts

| Type | Examples |
|---|---|
| **Catalog** | Data Entity/Data Component |
| **Matrices** | Data Entity/Business Function, Application/Data |
| **Diagrams** | Conceptual Data, Logical Data, Data Dissemination, Data Lifecycle, Data Security, Data Migration |

### Decisions made

- The owner and system of record for each main entity
- How changes reach other applications
- How stale a copy may be
- What data to migrate, archive or delete

### Questions to ask

1. If two systems disagree about this customer, which one is right?
2. What does "active policy" mean to Finance, Claims and Sales?
3. How out of date may this copy be before someone is harmed?
4. Which data are we keeping without a legal or business reason?
5. Who can approve a correction?

## 6. Architecture diagrams

```mermaid
flowchart LR
    subgraph OWN["Systems of record"]
        CS["Customer Service"] --> CDB[("Customer data")]
        PO["Policy"] --> PDB[("Policy data")]
        CL["Claims"] --> LDB[("Claims data")]
    end
    CS -->|"customer events"| K["Event stream"]
    PO -->|"policy events"| K
    CL -->|"claims events"| K
    K --> CL
    K --> DW["Reporting store"]
    K --> SS["Self-service view"]
```

Each database has one writer. Everyone else uses events or an API.

## 7. Real-world enterprise example

### Application/Data matrix at Meridian

C = create, R = read, U = update, D = delete.

| | Customer | Policy | Claim | Product rules |
|---|---|---|---|---|
| **PolicyCore** | C R U | C R U | | In code |
| **ClaimsDesk** | R U | R | C R U | |
| **CustomerWeb** | R U | R | | |
| **Northway Motor** | C R U | C R U | C R U | In code |
| **ReportMart** | R | R | R | |

### What it reveals

- Four applications change Customer, and two create it.
- Nobody deletes anything, although retention rules require it.
- Product rules are not managed as data at all.

### Target and gaps

| Entity | Baseline | Target | Gap |
|---|---|---|---|
| Customer | Four writers | One owner: Head of Customer Service. One system of record | New ownership, matching and migration |
| Policy | Read directly by others | Available through API and events | Remove direct SQL |
| Product rules | In code | Managed, versioned data | New entity |
| Retention | None | Rules for every entity | New control |

### The hardest question

A matching trial showed that many Northway records had no reliable link to Meridian customers. The options were to merge automatically, to ask staff to review everything, or to split by confidence. Meridian merged only high-confidence matches, reviewed uncertain ones, and left the rest separate. Showing one customer another person's policy would be far worse than showing two records.

## 8. Java/Spring Boot implementation perspective

### Publishing changes safely

Saving to a database and then sending to Kafka is two operations. If the second one fails, other systems never hear about the change. The **transactional outbox** pattern writes both to the database in one transaction, and a separate process publishes the event.

```java
@Service
class CustomerService {

    private final JdbcClient jdbc;

    CustomerService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void changeEmail(UUID customerId, String email) {
        int updated = jdbc.sql("update customer set email = :email where id = :id")
                .param("email", email)
                .param("id", customerId)
                .update();
        if (updated == 0) {
            throw new IllegalArgumentException("Unknown customer: " + customerId);
        }
        jdbc.sql("""
                insert into outbox (event_id, aggregate_id, event_type)
                values (:eventId, :customerId, 'CustomerEmailChanged')
                """)
                .param("eventId", UUID.randomUUID())
                .param("customerId", customerId)
                .update();
    }
}
```

The email address is deliberately absent from the event. Consumers that are allowed to see it can request it, so personal data is not copied into every topic.

A publisher can send the same event twice, so consumers must record processed `event_id` values or be naturally safe to repeat.

### Common database traps

- JPA entities shared between services through a library
- a "read-only" reporting user who becomes a hidden dependency
- changing a column before every reader has moved. Use *expand and contract*: add the new form, move the readers, then remove the old one

## 9. Azure/cloud implementation perspective

| Need | Possible Azure building block |
|---|---|
| Transactional data | Azure Database for PostgreSQL |
| Event stream | Event Hubs, which offers a Kafka-compatible endpoint in most tiers |
| Short-lived cache | A managed Redis service |
| Analytics | Microsoft Fabric or a lakehouse on Data Lake Storage |
| Catalogue and lineage | Microsoft Purview |
| Encryption keys | Key Vault |

Products are confirmed in Phases D and E. Here you record the *requirements*, such as residency, retention and recovery point.

Treat Redis as a cache, not a system of record: assume its contents can be lost and rebuilt.

## 10. Architecture decisions and trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Sharing data | **API:** current, but the caller depends on availability | **Events:** independent, but copies lag |
| Event content | **Reference only:** protects data, adds a lookup | **Full state:** simpler for consumers, but spreads data |
| Migration | **One cutover:** simple logic, high risk | **Gradual:** safer, but both systems must stay in step |
| Customer data | **Master data product:** rich matching, more cost | **Custom service:** fits closely, but matching is hard to build |

## 11. Common mistakes

- Naming IT as the data owner.
- Giving each service a database but still querying across them.
- Building one enterprise-wide data model that everyone must agree on.
- Leaving data quality until migration.
- Using Kafka as an excuse not to decide who owns the data.
- Forgetting reports, which often have the most hidden dependencies.

## 12. Best practices

- Start with five to ten important entities.
- Build the Application/Data matrix early, since it finds problems quickly.
- Agree definitions within each domain, and map between domains.
- Test real data quality before promising dates.
- Define retention and deletion with the target, not afterwards.

## 13. Interview questions

1. **How do you split a shared database?**
   Identify who writes each table, choose one owner, give other applications an API or events, move readers one at a time, then remove their access. Verify with database audit logs, because documentation is often wrong.
2. **How do you keep data consistent across services?**
   Keep strict consistency inside one service. Between services, use events, idempotent consumers and compensating actions, and agree the acceptable delay with the business.
3. **Who should own customer data?**
   A business role accountable for its quality, supported by one system of record. IT looks after the platform.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which artifact shows the relationship between applications and the data entities they use?
   A) Actor/Role matrix  B) Application/Data matrix  C) Value Stream Map  D) Platform Decomposition diagram
   **Answer: B.**
2. In Phase C, TOGAF says that:
   A) Data Architecture must always come first
   B) Application Architecture must always come first
   C) Either may be developed first
   D) Both must be complete before Phase B
   **Answer: C.**
3. **Scenario.** Two business units define "customer" differently, and each believes its definition is right. What should the architect do first?
   A) Choose the definition used by the larger system
   B) Work with both owners to understand the uses, then agree shared terms and any justified differences
   C) Create a database that stores both
   D) Defer the matter to implementation
   **Best answer: B.** C may be a later result but does not settle meaning. A and D ignore stakeholder concerns.

## 15. Practical exercise

1. Choose four entities from a landscape you know.
2. Build an Application/Data matrix.
3. Mark every entity with more than one writer.
4. For one of them, name the owner, the system of record and the sharing method.
5. Decide the maximum acceptable delay for each consumer.

**Check:** use database logs or connection settings to confirm the matrix. Expect at least one surprise.

## 16. Summary and key takeaways

- Data outlives applications, so its ownership matters most.
- One entity needs one accountable owner and one system of record.
- The Application/Data matrix quickly reveals hidden coupling.
- Separate databases help only when direct sharing stops.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase C
- [Information Architecture: Customer Master Data Management (G21B)](https://publications.opengroup.org/guides/togaf/g21b)
- [Information Architecture: Metadata Management (G234)](https://publications.opengroup.org/guides/togaf/g234)
- [Information Mapping (G190)](https://publications.opengroup.org/guides/togaf/g190)
