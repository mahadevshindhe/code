# Technology Architecture

Previous: [Application Architecture](../Application-Architecture/README.md) | [Domains index](../README.md) | Related: [Phase D](../../03-Architecture-Development-Method/Phase-D-Technology-Architecture/README.md)

## 1. Topic overview

Technology Architecture describes the platforms that applications and data run on. This note covers compute, network, storage, containers, security, observability, availability, recovery and scale. It then designs Meridian's cloud-native platform on Azure.

Module 10 will cover Azure in more depth, including landing zones.

## 2. Why it matters

Technology failures reach customers quickly, and technology costs arrive every month. An Enterprise Architect does not need to configure every service, but must be able to ask precise questions: *What happens when a zone fails? How do we know? Who acts? What does it cost?*

## 3. Key concepts

- **Fault domain:** a group of things that can fail together, such as an instance, node, zone or region.
- **Redundancy:** more than one of something, in separate fault domains.
- **Elasticity:** adding and removing capacity as demand changes.
- **Defence in depth:** several independent layers of protection.
- **SLI, SLO, SLA:** what you measure, the internal target, and the promise made to a customer.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Technology component | A technology building block, such as a product or product class | [TOGAF] |
| Technology service | A technical capability that supports applications | [TOGAF] |
| Technology Standards catalog | The agreed technology standards of the enterprise | [TOGAF] |
| Environments and Locations diagram | Which applications run where, and who uses them | [TOGAF] |
| SLO, zone, region | Common cloud and operations terms | [Practice] |

## 5. Detailed explanation

### Compute

| Model | You manage | Suits |
|---|---|---|
| Virtual machines | Operating system and above | Legacy and special software |
| Kubernetes | Workloads and cluster decisions | Many services with varied needs |
| Managed containers | Containers and settings | Several services, small platform team |
| Web application platform | Code and settings | Web applications and APIs |
| Functions | Code | Short, event-driven work |

Move down this list for less operating work, and up for more control. Choose the lowest row that meets the need.

### Containers and Kubernetes

A container packages an application with its runtime dependencies. Kubernetes keeps a requested number of containers running, replaces failed ones and connects them. It does **not** fix a slow application, make a stateful design stateless or provide a complete platform. Security, monitoring, upgrades and support still need people.

### Network

| Topic | Decision |
|---|---|
| Segmentation | Which parts may communicate? |
| Entry | Where does outside traffic arrive and get inspected? |
| Exit | Which external destinations are allowed? |
| Private access | Which services must not have a public address? |
| Hybrid link | What happens if the connection to on-premises fails? |

### Storage

| Type | Suits |
|---|---|
| Block | Databases and disks |
| File | Shared folders, older applications |
| Object | Documents, images, backups and archives |

### Security infrastructure

Assume that no request is trusted because of its network position. Verify identity, give the least access necessary, and design to limit the damage of a breach. These are the central ideas of Zero Trust. Replace stored passwords with workload identities wherever the platform allows it.

### Observability

| Signal | Question |
|---|---|
| Metrics | Is something wrong? |
| Traces | Where is it wrong? |
| Logs | What exactly happened? |

Alert on what users experience, such as failed claim submissions, before alerting on processor load.

### High availability and disaster recovery

| | High availability | Disaster recovery |
|---|---|---|
| Handles | Common failures of parts | Rare, large failures |
| Example | A zone is lost | A region is lost, or data is corrupted |
| Method | Redundancy, automatic failover | Backup, replication, rehearsed recovery |

Replication does not replace backup. If someone deletes data, replication copies the deletion.

### Scalability and performance

Estimate before you tune. Little's Law gives a quick first figure:

**requests in progress = arrival rate × average time per request**

## 6. Architecture diagrams

```mermaid
flowchart TB
    IN["Internet"] --> WAF["Web Application Firewall"]
    WAF --> APIM["API Management"]
    subgraph VNET["Private virtual network"]
        APIM --> ING["Ingress"]
        subgraph AKS["AKS across three zones"]
            ING --> SVC["Service pods"]
        end
        SVC --> PE["Private endpoints"]
        SVC --> EG["Controlled exit"]
    end
    PE --> PG[("PostgreSQL")]
    PE --> EH["Event Hubs"]
    PE --> KV["Key Vault"]
    PE --> RD[("Redis")]
    EG --> EXT["Approved external services"]
    SVC -.->|"telemetry"| MON["Azure Monitor"]
```

## 7. Real-world enterprise example

### Meridian's platform on Azure

**Service tiers**

| Tier | Workloads | Availability | RTO | RPO | Design |
|---|---|---|---|---|---|
| 1 | Policy, Claims intake | 99.9% | 1 hour | 5 minutes | Three zones, replica in a second region |
| 2 | Customer, Product, Claims assessment | 99.5% | 4 hours | 1 hour | Three zones, restore from backup |
| 3 | Reporting, internal tools | 99% | 24 hours | 24 hours | One zone, daily backup |

**Capacity for Claims intake after a storm**

| Step | Calculation | Result |
|---|---|---|
| Requests in progress | 200 per second × 0.25 seconds | 50 |
| Safe load per pod | 20 measured in a load test × 70% | 14 |
| Pods needed | 50 ÷ 14, rounded up | 4 |
| Pods across three zones, able to lose one zone | 4 needed on the remaining two zones, so 2 per zone | **6** |

Six pods, not four, is the difference between handling the load and handling it *during a failure*. The figure of 20 must come from testing, not guessing.

**The recovery test that failed**

The design promised an RTO of one hour. The first rehearsal gave this result:

| Step | Minutes |
|---|---|
| Notice the problem | 10 |
| Decide to fail over | 25 |
| Switch the database | 10 |
| Deploy and redirect traffic | 20 |
| Verify | 15 |
| **Total** | **80** |

The largest delay was *human*: nobody was sure who could decide. Meridian named a decision-maker for each shift and wrote clear criteria. The decision fell to five minutes, and the total to 60. That only just meets the target, so automating the redirect came next. No new technology was needed for the largest improvement.

## 8. Java/Spring Boot implementation perspective

### Keeping enough pods running

```yaml
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: claims
spec:
  scaleTargetRef:
    apiVersion: apps/v1
    kind: Deployment
    name: claims
  minReplicas: 6
  maxReplicas: 30
  metrics:
    - type: Resource
      resource:
        name: cpu
        target:
          type: Utilization
          averageUtilization: 70
---
apiVersion: policy/v1
kind: PodDisruptionBudget
metadata:
  name: claims
spec:
  minAvailable: 4
  selector:
    matchLabels:
      app: claims
```

- `minReplicas: 6` and `minAvailable: 4` come directly from the capacity table.
- The disruption budget covers *planned* events, such as node upgrades. It cannot prevent a zone failure.
- Neither setting spreads pods across zones. Add `topologySpreadConstraints` to the Deployment for that.
- With 30 pods and a pool of 10, the database could receive 300 connections. Check its limit before raising `maxReplicas`.
- Processor load suits compute-heavy services. A service that mostly waits for others may need a different metric.

### JVM settings that matter in containers

| Topic | Guidance |
|---|---|
| Heap | Use `-XX:MaxRAMPercentage`, and leave room for memory outside the heap |
| Processor limits | Strict limits can slow startup and garbage collection. Measure before setting them |
| Startup | Class data sharing, ahead-of-time features or native images can help. Each has costs |
| Shutdown | Enable graceful shutdown, and stop accepting traffic first |

### Telemetry

Use Micrometer and OpenTelemetry instead of a vendor's library in your code. The destination can then change without editing every service.

## 9. Azure/cloud implementation perspective

| Concern | Candidate Azure service |
|---|---|
| Containers | Azure Kubernetes Service |
| Images | Azure Container Registry |
| Entry and protection | Front Door or Application Gateway with Web Application Firewall |
| Private access | Private Link |
| Identity | Microsoft Entra Workload ID, managed identities |
| Secrets | Key Vault |
| Monitoring | Azure Monitor, Application Insights, managed Prometheus and Grafana |
| Backup | Azure Backup, and database-native backup |
| Infrastructure as Code | Bicep or Terraform |

The cloud works by *shared responsibility*. Azure keeps its service running, but you remain responsible for configuration, access, data and recovery. A provider's SLA normally offers service credits, not compensation for your lost business.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Three zones | Survives the loss of one | More instances, traffic between zones |
| Second region on standby | Protects against a regional failure | Replication, testing, extra cost |
| Active in two regions | Very fast recovery | Complex data consistency |
| One large cluster | Efficient | Larger area affected by a mistake |
| Several clusters | Better isolation | More upgrades and overhead |
| Private-only services | Smaller exposure | Harder access and problem-solving |

## 11. Common mistakes

- Having many replicas in one zone.
- Confusing replication with backup.
- Setting scaling limits without checking the database.
- Collecting all telemetry without a purpose or a budget.
- Using Kubernetes as a goal.
- Stating an RTO that has never been tested.
- Designing the network after the applications are deployed.

## 12. Best practices

- Define a few service tiers, and place each workload in one.
- Ask what happens when each fault domain is lost.
- Create infrastructure only from reviewed code.
- Rehearse recovery, including the human decision.
- Give every alert an owner and an action, or remove it.
- Review cost by capability each month.

## 13. Interview questions

1. **How would you design for 99.99% availability?**
   First confirm that the business needs it, as it allows only about 4.3 minutes of downtime in 30 days. Then remove single points of failure, reduce synchronous dependencies, automate failover and deploy in small, reversible steps. At this level, human response is too slow.
2. **What is the difference between high availability and disaster recovery?**
   Availability handles expected failures with little interruption. Recovery restores service after a large failure. You need both, and backups protect against data errors that neither redundancy nor replication can fix.
3. **How do you size a new service?**
   Estimate demand, calculate concurrency, measure one instance under load, add room for peaks and for losing a zone, then check downstream limits.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which catalog records the agreed technology standards of an enterprise?
   A) Application Portfolio catalog
   B) Technology Standards catalog
   C) Interface catalog
   D) Organization/Actor catalog
   **Answer: B.**
2. Which diagram shows where applications are hosted and from where they are used?
   A) Environments and Locations diagram
   B) Conceptual Data diagram
   C) Functional Decomposition diagram
   D) Value Chain diagram
   **Answer: A.**
3. **Scenario.** A new regulation requires recovery within two hours. The current design has tested recovery of six hours. What should the architect do?
   A) Change the document to say two hours
   B) Record the new requirement, assess the gap and options with their costs, and agree a change to the target and roadmap
   C) Buy the most resilient product available
   D) Wait for the next incident
   **Best answer: B.**

## 15. Practical exercise

1. Place six workloads in three service tiers, with business reasons.
2. Calculate pods for 500 requests per second at 0.2 seconds each, with a tested limit of 25 per pod, 70% target load and three zones.
3. List what happens when you lose a pod, a node, a zone, a region, and when data is deleted by mistake.
4. Run a recovery discussion with your team, and time the decision.

**Answer to step 2:** 500 × 0.2 = 100 in progress. 25 × 70% = 17.5 per pod. 100 ÷ 17.5 = 5.7, so 6 pods are needed. Two zones must carry all 6, so 3 per zone and **9 in total**.

## 16. Summary and key takeaways

- Choose the simplest platform that meets the need.
- Plan capacity for the failure case, not only the normal one.
- Replication, backup and redundancy solve different problems.
- A recovery target is a wish until it has been tested.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Integrating Risk and Security (G152)](https://publications.opengroup.org/guides/togaf/g152)
- [AKS baseline architecture](https://learn.microsoft.com/azure/architecture/reference-architectures/containers/aks/baseline-aks)
- [Azure reliability guidance](https://learn.microsoft.com/azure/well-architected/reliability/)
- [Kubernetes: disruptions](https://kubernetes.io/docs/concepts/workloads/pods/disruptions/)
- [NIST SP 800-207: Zero Trust Architecture](https://csrc.nist.gov/pubs/sp/800/207/final)
