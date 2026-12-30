# Phase D: Technology Architecture

Previous: [Phase C: Information Systems Architectures](../Phase-C-Information-Systems/README.md) | [ADM overview](../README.md) | Next: [Phase E: Opportunities and Solutions](../Phase-E-Opportunities-Solutions/README.md)

## 1. Topic overview

Phase D defines the technology needed to support the business, data and application architectures: hosting, networks, messaging, security, monitoring and recovery.

## 2. Why it matters

Technology is where architecture meets physical limits and monthly bills. Choices made here are hard to reverse. They are also easy to make for poor reasons, such as fashion or an engineer's preference. Phase D requires each choice to answer a need from earlier phases.

## 3. Key concepts

- **Technology service:** something the platform provides, such as container hosting.
- **Quality requirement:** a measurable need, such as recovery within one hour.
- **RTO and RPO:** how long recovery may take, and how much recent data may be lost.
- **Shared platform:** technology provided once and used by many teams.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Technology Architecture | The logical software and hardware capabilities needed to support business, data and application services | [TOGAF] |
| Technology service | A technical capability provided to applications | [TOGAF] |
| Logical technology component | Technology described independently of product | [TOGAF] |
| Physical technology component | A specific product or infrastructure element | [TOGAF] |
| RTO, RPO, SLO | Common operations terms | [Practice] |

## 5. Detailed explanation

### Objectives

1. Develop a Target Technology Architecture that enables the business, data and application components.
2. Identify candidate roadmap components from the gaps.

### Activities

The nine-step pattern applies again. The technology-specific work is to:

1. turn business needs into measurable quality requirements
2. record current technology and its support dates
3. define the platform services required
4. decide environments, locations and network zones
5. compare options, including keeping what exists
6. check capacity, cost, security and operating skills

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Business, Data and Application architectures | Technology sections of the draft Architecture Definition Document |
| Technology principles and standards | Technology sections of the draft Architecture Requirements Specification |
| Current technology inventory | Technology components of the Architecture Roadmap |
| Vendor and product information | |

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Operations or platform team | Can we run and support this? |
| Security | Exposure, identity and evidence |
| Finance | Running cost and commitment |
| Development teams | Ease of use and speed |
| Business owners | Availability and recovery |

### Artifacts

| Type | Examples |
|---|---|
| **Catalogs** | Technology Standards, Technology Portfolio |
| **Matrix** | Application/Technology |
| **Diagrams** | Environments and Locations, Platform Decomposition, Processing, Networked Computing/Hardware, Network and Communications |

### Decisions made

- Cloud, on-premises or a mix
- Hosting model
- Resilience level for each workload
- Which platform services are shared

### Questions to ask

1. What does one hour of downtime cost, in January and in June?
2. Can we operate this at three in the morning?
3. What happens if this vendor doubles its price?
4. Does every workload need the same resilience?
5. Which existing technology is good enough to keep?

## 6. Architecture diagrams

```mermaid
flowchart TB
    U["Customers and brokers"] --> FD["Web entry point<br/>with firewall"]
    FD --> AG["API gateway"]
    subgraph RG["Primary region, multiple availability zones"]
        AG --> K8["Container platform"]
        K8 --> PG[("PostgreSQL")]
        K8 --> RD[("Redis cache")]
        K8 --> ES["Event stream"]
        KV["Secrets"] --> K8
        K8 --> OB["Monitoring"]
    end
    K8 -->|"private connection"| ON["On-premises<br/>PolicyCore, Oracle"]
    PG -->|"replicated backup"| DR[("Second region")]
```

The on-premises connection is part of the architecture. It will exist for years, so it needs the same care as the new platform.

## 7. Real-world enterprise example

### From business need to technology requirement

| Business finding | Measurable requirement | Effect |
|---|---|---|
| January renewals must not stop | 99.9% monthly availability for Policy | Run across availability zones |
| Claims surge after storms | Ten times normal intake for 48 hours | Automatic scaling, queued processing |
| Customer data is regulated | Data stays in approved regions | Limits service and recovery choices |
| Reports may be a day late | RPO and RTO of 24 hours | Simple, cheaper setup |

At 99.9%, about 43 minutes of downtime is allowed in a 30-day month. If a request needs three independent services, each available 99.9% of the time, the combined figure is about 99.7%, or roughly 130 minutes. This is one reason to limit chains of synchronous calls.

### The hosting decision

| Criterion | AKS | Managed container service | Virtual machines |
|---|---|---|---|
| Fits several services with events | Strong | Strong | Weak |
| Control over networking and scheduling | High | Medium | High |
| Operating effort | High | Low | High |
| Current team skill | Low | Low | High |

Meridian chose AKS because a central platform team was already funded, and several workloads needed its networking control. Without that team, a managed container service would have been the better choice. The ADR records this condition, so a future reader will know when to reconsider.

### Gaps

| Service | Baseline | Target | Gap |
|---|---|---|---|
| Hosting | Traditional application server | Container platform | New |
| Deployment | Manual | Automated pipeline | New |
| Monitoring | Basic server checks | Logs, metrics and traces | Changed |
| Database | Oracle | PostgreSQL for new services | New, with Oracle retained for now |
| Messaging | Files | Event stream | New |
| Disaster recovery | Untested backup | Tested recovery | Changed |

## 8. Java/Spring Boot implementation perspective

Platform promises depend on application behaviour. A Kubernetes Deployment fragment for a Spring Boot service:

```yaml
spec:
  replicas: 3
  template:
    spec:
      terminationGracePeriodSeconds: 45
      containers:
        - name: customer
          image: registry.example.com/customer:1.4.2
          resources:
            requests: { cpu: 250m, memory: 768Mi }
            limits: { memory: 768Mi }
          startupProbe:
            httpGet: { path: /actuator/health/liveness, port: 8080 }
            periodSeconds: 5
            failureThreshold: 30
          readinessProbe:
            httpGet: { path: /actuator/health/readiness, port: 8080 }
          livenessProbe:
            httpGet: { path: /actuator/health/liveness, port: 8080 }
```

What to notice:

- **Startup probe:** gives the application up to 150 seconds to start before the liveness check applies.
- **Liveness should not check the database.** Otherwise a database problem restarts every healthy instance and makes the incident worse.
- **Shutdown:** the grace period must exceed Spring's shutdown timeout, so that running requests can finish.
- **Memory:** the JVM uses more than its heap. Set the heap as a share of container memory and leave room for the rest.

The values are examples. Measure your own service.

### Leaving Java 8

| Step | Main concern |
|---|---|
| Java 8 to 17 or later | Removed Java EE modules, stronger encapsulation, old libraries |
| Spring Boot 2 to 3 or later | Java 17 minimum, and `javax` to `jakarta` packages |
| Application server to embedded server | Container-managed resources such as JNDI, clustering and transactions |

## 9. Azure/cloud implementation perspective

| Technology service (ABB) | Candidate Azure service (SBB) |
|---|---|
| Container hosting | Azure Kubernetes Service |
| API gateway | API Management |
| Web entry and firewall | Front Door, or Application Gateway, with Web Application Firewall |
| Relational database | Azure Database for PostgreSQL |
| Event streaming | Event Hubs, or Apache Kafka on a managed or self-run platform |
| Cache | Azure Managed Redis |
| Secrets and keys | Key Vault |
| Workload identity | Microsoft Entra Workload ID |
| Monitoring | Azure Monitor and Application Insights |
| Private connection | ExpressRoute or VPN |

Service names, tiers and retirement dates change. Check the product documentation before committing to one **[Verify]**.

Kafka-compatible is not identical to Kafka. If you depend on Kafka Streams, Connect or specific broker settings, test them against Event Hubs first.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Managed services | Less operational work | Less control, more vendor dependence |
| Two active regions | Fastest recovery | Expensive, and data conflicts are difficult |
| One region with several zones | Good resilience at moderate cost | Does not protect against a regional outage |
| One standard platform | Shared skill and tooling | Poor fit for unusual workloads |
| Avoid all vendor dependence | Theoretical freedom to move | Loses the cloud's main benefits |

A useful question is not "Can we avoid lock-in?" but "What would leaving cost, and is that acceptable?"

## 11. Common mistakes

- Choosing the platform first and finding reasons later.
- Giving every system the highest availability target.
- Forgetting the cost of running old and new together.
- Having a disaster recovery plan that has never been tested.
- Adopting Kubernetes for two small applications.
- Designing without the people who will operate it.

## 12. Best practices

- Write quality requirements as numbers with a business reason.
- Group workloads into two to four service tiers, each with standard targets.
- Include operating skill and cost in every comparison.
- Record the conditions under which a decision should change.
- Test recovery regularly, including the time it takes.

## 13. Interview questions

1. **When would you not use Kubernetes?**
   With few services, a small team, no platform support, or simple scaling needs. A managed application service gives most of the benefit for less effort.
2. **How do you choose RTO and RPO?**
   Ask what downtime and data loss cost the business, compare that with the cost of preventing them, and let the business owner choose knowingly.
3. **How do you handle vendor lock-in?**
   Treat it as a cost to manage. Use open interfaces where they are inexpensive, isolate vendor-specific code, estimate the exit cost and accept the dependence when its value is higher.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which artifact shows the technology that supports each application?
   A) Application/Technology matrix  B) Actor/Role matrix  C) Value Stream Map  D) Principles catalog
   **Answer: A.**
2. What drives the choices in the Target Technology Architecture?
   A) The newest products available
   B) The needs of the business, data and application architectures
   C) The preferences of the delivery team
   D) The project timeline alone
   **Answer: B.**
3. **Scenario.** During Phase D, the operations team says it cannot support the proposed platform. The target architecture depends on it. What is the best action?
   A) Continue, because operations will learn
   B) Record the risk, assess options including skills, managed services or another platform, and review the target with stakeholders
   C) Remove operations from the review
   D) Leave the problem to the implementation project
   **Best answer: B.** Ability to operate is a legitimate stakeholder concern, and it may change the target.

## 15. Practical exercise

1. Choose three workloads with different business importance.
2. Set availability, RTO and RPO for each, with a business reason.
3. Compare two hosting options against five criteria, including skills.
4. Write an ADR that states when the decision should be revisited.
5. Calculate the combined availability of the longest synchronous call chain.

**Check:** if all three workloads received the same targets, question whether the business really needs that.

## 16. Summary and key takeaways

- Technology answers needs from earlier phases.
- Requirements need numbers, and numbers need reasons.
- Operating skill is an architecture constraint.
- Old and new platforms will run together, so design for that period.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase D
- [TOGAF Series Guide: Digital Technology Adoption (G212)](https://publications.opengroup.org/guides/togaf/g212)
- [TOGAF Series Guide: Environmentally Sustainable Information Systems (G242)](https://publications.opengroup.org/guides/togaf/g242)
- [Azure Well-Architected Framework](https://learn.microsoft.com/azure/well-architected/)
- [Spring Boot: Kubernetes probes](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes)
