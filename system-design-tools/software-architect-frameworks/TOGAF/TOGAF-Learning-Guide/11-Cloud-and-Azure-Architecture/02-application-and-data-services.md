# Application, Integration and Data Services

Previous: [Adoption strategy and landing zones](01-adoption-and-landing-zones.md) | [Module index](README.md) | Next: [Resilience, security and hybrid cloud](03-resilience-security-hybrid.md)

## 1. Topic overview

This note helps you choose among **Azure Kubernetes Service (AKS)**, **App Service**, **API Management**, **Service Bus** and **Event Hubs**, **Azure SQL**, **PostgreSQL** and **Cosmos DB**, and **Azure Monitor** with **Application Insights**.

## 2. Why it matters

Each service brings a contract: what the provider does, what you still do, and how hard it is to leave. An enterprise architect is less interested in features than in *how many different contracts the organization must understand*.

## 3. Key concepts

- **Shared responsibility:** the line between the provider's work and yours moves with each service.
- **Managed service:** the provider operates it. You still configure, secure and pay for it.
- **Queue:** one receiver handles each message.
- **Stream:** a durable record of events that many consumers read at their own speed.
- **Observability:** being able to explain what a system is doing from its outputs.

## 4. TOGAF terminology

| Step | TOGAF term | Example |
|---|---|---|
| State the need | Architecture Building Block (ABB) | Event Distribution: durable, ordered per claim, seven days of history |
| Choose the product | Solution Building Block (SBB) | Event Hubs, in a stated tier |
| Make it repeatable | Standard | "Use Event Hubs for business events" |

Always write the ABB first. Otherwise the product's features become your requirements.

## 5. Detailed explanation

### Where to run a Java application

| | App Service | Container Apps | AKS |
|---|---|---|---|
| Best for | Web applications and APIs | Several containers, event-driven scaling | Many services needing control |
| Your work | Low | Low to medium | High: upgrades, nodes, add-ons |
| Kubernetes access | None | None directly | Full |
| Choose it when | One or a few applications | You want containers without running a cluster | A platform team exists |

**A useful rule:** choose AKS for a reason you can write down. "We may need it later" is not one.

### API Management

| Use it for | Do not use it for |
|---|---|
| Publishing, versions, limits, token checks | Business rules |
| A developer portal for partners | Hiding poor API design |
| Consistent measurement | Calls inside one application |

### Service Bus or Event Hubs?

| | Service Bus | Event Hubs |
|---|---|---|
| Model | Queues and topics | Partitioned stream |
| Typical content | Commands and important single messages | High volumes of events |
| After reading | Message is removed | Event stays until its retention ends |
| Read again | No | Yes |
| Special strengths | Sessions, dead-letter queue, scheduled delivery | Kafka protocol support, many consumers |
| Meridian example | "Print this policy letter" | "Cover changed" |

Both normally deliver *at least once*, so consumers must accept repeated messages.

### Databases

| Need | Option |
|---|---|
| Relational, open source, common for Java | Azure Database for PostgreSQL |
| SQL Server compatible | Azure SQL Database, or Azure SQL Managed Instance |
| Very large scale, known access by key, several regions | Azure Cosmos DB |
| Fast temporary copies | Azure Managed Redis |

**Cosmos DB** offers five consistency levels: strong, bounded staleness, session, consistent prefix and eventual. Two warnings: the *partition key* is a design decision that is hard to change, and cost follows request units, so inefficient queries are paid for each time.

Relational is the sensible default. Choose something else when a *measured or clearly known* need requires it.

### Monitoring

Azure Monitor collects metrics and logs. Application Insights adds application traces, dependencies and failures. For Java, the Application Insights agent works without code changes, and OpenTelemetry provides a vendor-neutral way to add your own data.

Monitor what users experience first. A processor at 90% is not an incident. Claims that cannot be submitted are.

## 6. Architecture diagrams

```mermaid
flowchart TB
    U["Customers, brokers"] --> FD["Front Door<br/>with web firewall"]
    FD --> AP["API Management"]
    AP --> K["AKS: Customer, Product,<br/>Policy, Claims"]
    K --> PG[("PostgreSQL,<br/>one database per owner")]
    K --> RE[("Redis,<br/>copies only")]
    K -->|"facts"| EH["Event Hubs"]
    K -->|"tasks"| SB["Service Bus"]
    EH --> K
    EH --> RP["Reporting platform"]
    SB --> WK["Workers: letters,<br/>billing files"]
    K -.->|"telemetry"| AM["Azure Monitor,<br/>Application Insights"]
    KV["Key Vault"] -.-> K
```

## 7. Real-world enterprise example

### Meridian's choices

| Need (ABB) | Choice (SBB) | Main reason | Reconsider when |
|---|---|---|---|
| Container hosting | AKS | Funded platform team, network control | The platform team is reduced |
| Managed web hosting | App Service for BrokerPortal | One application, no need for Kubernetes | It splits into several services |
| Event distribution | Event Hubs | Kafka clients kept, no brokers to run (ADR-031) | Kafka features are missing |
| Task distribution | Service Bus | Dead-lettering, retries | |
| Relational data | PostgreSQL | Team skill, fits all four domains | |
| Fast copies | Redis | Product and session data | Measured benefit disappears |

### A database proposal that was changed

The Claims team proposed Cosmos DB, "because claims are documents". The architects asked for the ten most important queries. Eight filtered or joined on several fields, such as region, status and assessor. Volume was about 400 claims a day. PostgreSQL with a `jsonb` column for the changing details met the need, and the team already knew it.

**Ask for the queries before you discuss the database.**

## 8. Java/Spring Boot implementation perspective

Because Event Hubs supports the Kafka protocol, a Spring Boot service can keep its Kafka client:

```yaml
spring:
  kafka:
    bootstrap-servers: ${EVENTHUBS_NAMESPACE}.servicebus.windows.net:9093
    properties:
      security.protocol: SASL_SSL
      sasl.mechanism: OAUTHBEARER
    consumer:
      group-id: claims
      enable-auto-commit: false
      auto-offset-reset: earliest
    listener:
      ack-mode: record
```

The identity setup also needs a login callback class, which Spring Cloud Azure can supply. Compatibility is not complete, so test the Kafka features you use, such as transactions, compaction and Streams **[Verify]**.

| Service | Spring support |
|---|---|
| Service Bus | Spring Cloud Azure, or JMS |
| Key Vault | Spring Cloud Azure property source |
| Application Insights | Java agent, or OpenTelemetry |
| Redis | Spring Data Redis, Spring Cache |

**Redis rule:** the application must still give correct answers when the cache is empty. If it does not, Redis has become an unplanned database.

## 9. Azure/cloud implementation perspective

A Tier 1 database, expressed as code. Each setting traces to a requirement:

```hcl
resource "azurerm_postgresql_flexible_server" "claims" {
  name                = "psql-claims-prod"
  resource_group_name = var.resource_group_name
  location            = var.primary_region
  version             = "17"
  sku_name            = "GP_Standard_D4ds_v5"
  storage_mb          = 262144
  zone                = "1"

  # REQ-021: survive the loss of one zone
  high_availability {
    mode                      = "ZoneRedundant"
    standby_availability_zone = "2"
  }

  # CON-03 and Zero Trust: no public entry, no passwords
  public_network_access_enabled = false
  authentication {
    active_directory_auth_enabled = true
    password_auth_enabled         = false
    tenant_id                     = var.tenant_id
  }

  backup_retention_days = 35

  tags = {
    owner        = "claims-team"
    service-tier = "1"
  }
}
```

Zone redundancy does *not* meet REQ-026, which concerns a whole region. That needs a replica in the second region, covered in the next note.

## 10. Architecture decisions and trade-offs

| Decision | You gain | You accept |
|---|---|---|
| AKS over App Service | Control, many services | Operations work |
| Event Hubs over self-managed Kafka | No broker operation | Compatibility limits |
| One database engine | Shared skill | Not ideal for every need |
| Gateway for all traffic | One control point | One shared dependency |
| Provider monitoring | Quick start, integrated | Cost of data, dependence |

## 11. Common mistakes

- Choosing AKS because it looks good on a CV.
- Using a stream as a task queue, or the opposite.
- Choosing Cosmos DB without a partition key design.
- Putting business rules in gateway policies.
- Collecting every log line without a budget.
- Keeping data only in Redis.

## 12. Best practices

- Write the ABB before you name a product.
- Limit the number of approved options, with a clear exception route.
- Set budgets and alerts for each workload.
- Define service level objectives, and alert on them.
- Record the condition for reconsidering each choice.

## 13. Interview questions

1. **Service Bus or Event Hubs for payment requests?**
   Service Bus. Each request is a task that one receiver must complete, with retries and a dead-letter queue. I would publish the *completed payment* as an event.
2. **When is App Service better than AKS?**
   For one or a few web applications, especially without a platform team. Less control is an advantage when you do not need it.
3. **How do you avoid too many technologies?**
   Standards with an owner, templates that make the standard easy, and exceptions that are allowed but visible and limited in time.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. "Durable event distribution with seven days of history" is an example of:
   A) A Solution Building Block
   B) A description of an Architecture Building Block
   C) A work package
   D) A stakeholder concern
   **Answer: B.**
2. Which statement about an SBB is correct?
   A) It is always independent of products
   B) It relates to the products or components used to realize the need
   C) It is defined only in Phase A
   D) It replaces the ABB
   **Answer: B.**
3. **Scenario.** Three projects have each chosen a different message broker. What should the architect recommend?
   A) Approve all three permanently
   B) Define the common need, compare the options against it, set a standard, and plan the exceptions
   C) Stop the projects
   D) Choose the newest product
   **Best answer: B.**

## 15. Practical exercise

1. Write ABBs for messaging, storage and hosting for one system. Use no product names.
2. Compare two Azure services for each.
3. List your ten most important database queries. Do they fit your database?
4. Define one service level objective that a customer would understand.
5. Calculate the monthly cost of your logs.

**Check:** give the ABBs to a colleague. If they can guess the product, some requirement is really a feature.

## 16. Summary and key takeaways

- Need first, product second.
- Choose the least complex hosting that works.
- Queues are for tasks, and streams are for facts.
- Ask for the queries before choosing a database.
- Every service is a contract that people must learn.

## 17. Further reading and official references

- [Choose an Azure compute service](https://learn.microsoft.com/azure/architecture/guide/technology-choices/compute-decision-tree)
- [Compare Azure messaging services](https://learn.microsoft.com/azure/service-bus-messaging/compare-messaging-services)
- [Event Hubs for Apache Kafka](https://learn.microsoft.com/azure/event-hubs/azure-event-hubs-apache-kafka-overview)
- [Cosmos DB consistency levels](https://learn.microsoft.com/azure/cosmos-db/consistency-levels)
- [Application Insights overview](https://learn.microsoft.com/azure/azure-monitor/app/app-insights-overview)
- [Spring Cloud Azure](https://learn.microsoft.com/azure/developer/java/spring-framework/)
