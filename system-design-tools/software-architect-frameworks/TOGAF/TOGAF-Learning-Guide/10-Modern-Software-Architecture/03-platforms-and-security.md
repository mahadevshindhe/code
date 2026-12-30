# Platforms and Security

Previous: [Connecting systems](02-connecting-systems.md) | [Module index](README.md) | Next: [Data and AI architectures](04-data-and-ai.md)

## 1. Topic overview

This note covers four approaches to running and protecting software: **cloud-native**, **serverless**, **platform engineering** and **Zero Trust**.

## 2. Why it matters

These approaches move responsibility. Serverless moves it to a provider, platform engineering to an internal team, and Zero Trust from the network to every request. An architecture that changes responsibility without changing the organization will not work, however good the technology is.

## 3. Key concepts

- **Disposable:** any copy can be stopped and replaced.
- **Declarative:** you describe the wanted state, and a system maintains it.
- **Self-service:** teams get what they need without a ticket.
- **Least privilege:** only the access that is needed, for as long as it is needed.
- **Assume breach:** design as if an attacker is already inside.

## 4. TOGAF terminology

| Term | Use here | Label |
|---|---|---|
| Technology Architecture | Describes platforms, their services and structure | [TOGAF] |
| Technology Service, Technology Component | What the platform provides, and what provides it | [TOGAF] |
| Integrating Risk and Security | Series Guide on security within the ADM (G152) | [Series Guide] |
| Cloud-native, serverless, platform engineering | Industry terms | [Practice] |
| Zero Trust | Industry term. NIST SP 800-207 is a common reference. The Open Group also publishes Zero Trust material | [Practice] |

## 5. Detailed explanation

### The four approaches

| Approach | Idea | Good when | Main cost |
|---|---|---|---|
| **Cloud-native** | Built for automation, change and failure | Frequent change, variable load | New skills, many moving parts |
| **Serverless** | Provider runs the servers, and cost follows use | Irregular or event-driven work | Limits, start delay, provider dependence |
| **Platform engineering** | An internal product that helps teams deliver | Several teams repeat the same work | A permanent team |
| **Zero Trust** | No trust from network location. Verify each request | Always as a direction | Identity work, gradual change |

### How each fits the four domains

| Approach | Business | Data | Application | Technology |
|---|---|---|---|---|
| **Cloud-native** | Shorter time from idea to customer | Managed stores, state outside the application | Stateless, observable, replaceable | Containers, orchestration, infrastructure as code |
| **Serverless** | Cost linked to business activity | State kept in external services | Small functions, triggered by events | Provider manages capacity |
| **Platform engineering** | Teams are customers of a platform with a product owner | Self-service databases with safe defaults | Templates and paved roads | The internal platform itself |
| **Zero Trust** | Roles, access reviews and risk decisions | Classification decides protection | Authorization in each service | Strong identity, segmentation, monitoring |

### Cloud-native is not "in the cloud"

| Hosted in the cloud | Cloud-native |
|---|---|
| One large server, repaired when it fails | Several copies, replaced when they fail |
| Configured by hand | Configured from versioned code |
| Files on the local disk | State in managed services |
| Checked when users complain | Observed all the time |

Both can be right. Moving an application unchanged can be a sensible *transition*.

### When serverless fits

| Fits well | Fits poorly |
|---|---|
| File arrives, process it | Constant heavy load |
| Scheduled small jobs | Very low and predictable delay needed |
| Sudden, short peaks | Long-running work with much memory |

### Platform engineering

A platform team succeeds if it treats the platform as a **product**:

- it has users, a roadmap and support
- it starts with the most painful task, not with the most interesting tool
- its use is mostly voluntary, because it is the easiest route
- it is measured by delivery results, such as time to first deployment

The smallest platform may be a template, a pipeline and a good wiki page.

### Zero Trust principles

Common wording, also used by Microsoft: *verify explicitly*, *use least privilege access* and *assume breach*.

**The test for each call:** Who is asking? For what? Under which conditions? Should this be allowed *now*?

It is a direction and not a product. Anyone selling "Zero Trust in a box" is selling one part.

## 6. Architecture diagrams

### Who is responsible?

```mermaid
flowchart TB
    subgraph T["Delivery team"]
        T1["Business code, data,<br/>authorization, service goals"]
    end
    subgraph P["Platform team"]
        P1["Templates, pipelines,<br/>cluster, monitoring, defaults"]
    end
    subgraph C["Cloud provider"]
        C1["Buildings, hardware,<br/>managed services"]
    end
    T -->|"uses by self-service"| P
    P -->|"builds on"| C
    T -.->|"feedback"| P
```

### One request under Zero Trust

```mermaid
sequenceDiagram
    actor U as Claims assessor
    participant I as Identity provider
    participant G as API gateway
    participant C as Claims service
    participant P as Policy application
    U->>I: Sign in, strong authentication
    I-->>U: Short-lived token
    U->>G: Request with token
    G->>G: Check token and limits
    G->>C: Forward
    C->>C: Check token again. May this user see this claim?
    C->>I: Get token with workload identity
    I-->>C: Token for the Policy API only
    C->>P: Request cover, using its own identity
    P->>P: May the Claims service read cover?
    P-->>C: Cover dates only
    C-->>U: Result
```

The gateway check does not replace the check in the service. If it did, anyone who passed the gateway could see every claim.

## 7. Real-world enterprise example

### WP1: a platform that began small

| Month | Delivered |
|---|---|
| 1 | One pipeline, and one team as partner |
| 2 | Service template with security, tracing and health checks |
| 3 | Self-service PostgreSQL with backup and tier settings |
| 4 | Production cluster in three zones, first service live |
| 5 | Second team starts without help, and records where they got stuck |

An earlier plan began with a service mesh, a developer portal and support for five programming languages. The pilot team asked for none of them. What they wanted was *a database without a three-week ticket*.

### Where Meridian uses serverless

Customers upload photographs of damage. Volume is almost zero at night, and very high after a storm. A function checks each file for viruses and creates a smaller copy. After one hailstorm, 40 times the normal volume was handled without anyone being called.

The Claims Service itself stays on AKS. It has steady load, and its team already operates it there.

### Zero Trust in stages

| Stage | Change |
|---|---|
| 1 | Strong authentication for all staff and administrators |
| 2 | Workload identities replace stored passwords |
| 3 | Each service authorizes each request |
| 4 | Network rules: deny by default between services |
| 5 | Administrator rights granted for limited time |

BillingHub, the vendor package, cannot use modern identity. It was isolated, and only the Billing adapter may reach it. This is a recorded exception, reviewed yearly.

## 8. Java/Spring Boot implementation perspective

| Cloud-native need | Spring Boot support |
|---|---|
| Health for the orchestrator | Actuator liveness and readiness groups |
| Finish work before stopping | Graceful shutdown |
| Configuration outside the code | Environment variables, config files, secret stores |
| Metrics and traces | Micrometer, OpenTelemetry |
| Container image | `spring-boot:build-image`, layered jars |
| Faster start for functions | GraalVM native image, with build cost and limits |

Authorization belongs close to the business action. The question is not only "Is this an assessor?" but "Is this *their* claim?":

```java
record Assessor(String id, Set<String> regions, boolean active) {}

record ClaimAccess(String claimId, String region, Set<String> relatedStaffIds) {}

final class ClaimAccessRule {

    /** Denies by default. Staff may not open claims about themselves. */
    static boolean mayOpen(Assessor who, ClaimAccess claim) {
        return who.active()
                && who.regions().contains(claim.region())
                && !claim.relatedStaffIds().contains(who.id());
    }
}
```

Call this rule from the service layer, or through Spring Security's `@PreAuthorize`. Test the refusals at least as well as the approvals.

**Java version:** choose a long-term support release, 21 or 25, that your Spring Boot version supports. Java 25 has been a long-term support release since September 2025.

## 9. Azure/cloud implementation perspective

| Need | Azure option |
|---|---|
| Few containers, little operations work | Container Apps |
| Many services, full Kubernetes control | AKS |
| Functions | Azure Functions, including Java |
| People and workload identity | Microsoft Entra ID, managed identities |
| Secrets that cannot be removed | Key Vault |
| Private access to data services | Private Link |
| Temporary administrator rights | Privileged Identity Management |
| Detect threats | Microsoft Defender for Cloud, Microsoft Sentinel |

[Module 10](../11-Cloud-and-Azure-Architecture/README.md) applies these to a complete migration.

## 10. Architecture decisions and trade-offs

| Decision | You gain | You accept |
|---|---|---|
| Kubernetes | Control, portability of workloads | Skills and regular upgrades |
| Managed application platform | Less to operate | Fewer options |
| Serverless function | No idle capacity to manage | Limits, dependence on a provider |
| Internal platform | Consistency and speed | A permanent product team |
| Strict segmentation | Less damage from a breach | More rules to maintain |

**About avoiding lock-in:** staying portable also has a price, since you build and run what a provider would supply. Decide which *exit* you need, at what cost and in what time.

## 11. Common mistakes

- Choosing Kubernetes for three small applications.
- Building a platform without asking its users.
- Renaming the operations team "platform team" and changing nothing else.
- Treating a private network as proof of identity.
- Checking authorization only at the gateway.
- Giving functions wide permissions because they are small.

## 12. Best practices

- Choose the least complex platform that meets the need.
- Start the platform with one team and one painful task.
- Make secure defaults part of the template.
- Give each workload its own identity.
- Deny by default, and grant for a limited time.
- Record who is responsible for each layer.

## 13. Interview questions

1. **What does cloud-native mean to you?**
   Software designed for automation, frequent change and failure of parts. It describes how we build and run software, rather than only where.
2. **How do you decide between AKS and a simpler service?**
   By number of services, required control, team skills and cost over several years. I start with the simplest option that meets the needs, and record what would change my mind.
3. **How would you introduce Zero Trust?**
   Begin with identity, protect the most valuable assets first, then authorize every request, segment the network and limit administrator rights. Old systems are isolated.
4. **How do you justify a platform team?**
   With the repeated work it removes: days to first deployment, tickets, incidents. If only two teams would use it, a template may be enough.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. In which ADM phase is the Target Technology Architecture developed?
   A) Phase B  B) Phase C  C) Phase D  D) Phase H
   **Answer: C.**
2. How should security be handled in the ADM?
   A) Only in Phase G
   B) As a concern throughout the phases
   C) Outside the architecture work
   D) Only by the network team
   **Answer: B.**
3. **Scenario.** A project proposes a new container platform. The Standards Library already contains an approved one. What should the architect do first?
   A) Approve it, because it is newer
   B) Compare the project's requirements with the existing standard, and seek a dispensation or a change to the standard only if there is a justified gap
   C) Reject it without discussion
   D) Let both be used, without a record
   **Best answer: B.**

## 15. Practical exercise

1. Choose one application. Who is responsible for each layer, from code to hardware?
2. Time how long a new service takes to reach production, and list the waiting steps.
3. Remove the longest wait, on paper. What would you need?
4. Follow one request. Where is identity checked, and where is it only assumed?
5. Find one stored password that a workload identity could replace.

**Check:** if the answer to step 4 includes "because it comes from our network", you have found your first Zero Trust task.

## 16. Summary and key takeaways

- These approaches move responsibility, so the organization must change too.
- Cloud-native describes a way of working, not a location.
- A platform is a product with users.
- Zero Trust checks each request, and proceeds in stages.
- The simplest adequate platform is usually best.

## 17. Further reading and official references

- [TOGAF Series Guide: Integrating Risk and Security (G152)](https://publications.opengroup.org/guides/togaf/g152)
- [NIST SP 800-207: Zero Trust Architecture](https://csrc.nist.gov/pubs/sp/800/207/final)
- [Microsoft: Zero Trust guidance](https://learn.microsoft.com/security/zero-trust/)
- [CNCF Platforms White Paper](https://tag-app-delivery.cncf.io/whitepapers/platforms/)
- [Azure: choose a compute service](https://learn.microsoft.com/azure/architecture/guide/technology-choices/compute-decision-tree)
