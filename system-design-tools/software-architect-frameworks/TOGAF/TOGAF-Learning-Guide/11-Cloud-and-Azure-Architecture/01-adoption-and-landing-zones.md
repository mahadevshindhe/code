# Adoption Strategy and Landing Zones

[Module index](README.md) | Next: [Application, integration and data services](02-application-and-data-services.md)

## 1. Topic overview

This note covers the foundation under every workload: the **cloud adoption strategy**, **landing zones**, **management groups and subscriptions**, **networking** and **identity**.

## 2. Why it matters

Foundation decisions are easy to make on day one and painful to change in year three. Overlapping network addresses, shared administrator accounts and one subscription for everything are common examples. They also decide how much freedom teams get. A good foundation lets them move quickly inside safe limits.

## 3. Key concepts

- **Landing zone:** a prepared environment with identity, network, security, monitoring and governance in place.
- **Platform landing zone:** shared services, such as connectivity.
- **Application landing zone:** where a workload runs.
- **Management group:** a container for subscriptions, used to apply policy and access.
- **Subscription:** a unit of billing, limits, access and policy.
- **Guardrail:** a rule applied automatically, so that teams need not ask.

## 4. TOGAF terminology

| Azure idea | Closest TOGAF idea | Label |
|---|---|---|
| Landing zone design | Part of the Technology Architecture | [Practice] |
| Guardrails | Standards and principles, enforced | [Practice] |
| Platform services | Technology Components that provide Technology Services | [Practice] |
| Cloud strategy | An input to Phase A, linked to business drivers | [Practice] |

None of the Azure terms is TOGAF vocabulary.

## 5. Detailed explanation

### Start with a reason

| Reason | What it changes in the design |
|---|---|
| Leave a data centre by a date | Speed matters. Rehost more |
| Release products faster | Invest in platform and automation |
| Handle peaks | Elastic services, queues |
| Improve recovery | Zones, second region, rehearsals |
| Reduce cost | Retire and resize first. Moving unchanged may cost *more* |

"Everyone is moving to the cloud" is not a reason, and it cannot settle a trade-off.

### CAF and the ADM

CAF describes *Strategy, Plan, Ready, Adopt, Govern, Secure* and *Manage*.

| CAF | ADM phases that help most |
|---|---|
| Strategy | Preliminary, A |
| Plan | B, C, E, F |
| Ready | D, and the first work package |
| Adopt | F, G |
| Govern, Secure | Preliminary, G, and all phases |
| Manage | H |

### Management groups and subscriptions

Microsoft's reference design separates *platform* from *workloads*, and workloads that need the corporate network (*Corp*) from those that face the internet (*Online*).

Principles for a good hierarchy:

- keep it shallow, at three or four levels
- organize by *policy needs*, not by the organization chart, which changes often
- separate production and non-production through subscriptions
- give each workload its own subscriptions when it needs separate access, limits or billing
- create subscriptions automatically from a request

### Networking

| Topic | Decision |
|---|---|
| **Topology** | Hub and spoke, or Azure Virtual WAN for many sites |
| **Address plan** | No overlap with on-premises or with a company you may acquire |
| **Entry** | Azure Front Door for global web traffic, Application Gateway inside a region |
| **Exit** | Controlled, for example through Azure Firewall |
| **Private access** | Private endpoints for data services |
| **Names** | Private DNS zones. The most common cause of "the network is broken" |

### Identity and access

| Subject | Good practice |
|---|---|
| People | Microsoft Entra ID, multi-factor authentication, groups rather than individuals |
| Administrators | Rights activated for a limited time, through Privileged Identity Management |
| Workloads | Managed identities or workload identity, with no stored password |
| Rights | Azure role-based access control at the smallest useful scope |
| Emergency | Two protected emergency accounts, tested and monitored |

## 6. Architecture diagrams

```mermaid
flowchart TB
    R["Tenant root group"] --> M["Meridian"]
    M --> P["Platform"]
    M --> L["Landing zones"]
    M --> S["Sandbox"]
    M --> D["Decommissioned"]
    P --> P1["Identity"]
    P --> P2["Connectivity"]
    P --> P3["Management<br/>and security"]
    L --> C["Corp<br/>private only"]
    L --> O["Online<br/>internet facing"]
    C --> C1["Policy prod"]
    C --> C2["Policy non-prod"]
    O --> O1["Claims prod"]
    O --> O2["Claims non-prod"]
```

The last row shows subscriptions. The others are management groups.

## 7. Real-world enterprise example

### WP1 at Meridian

| Decision | Choice | Requirement or reason |
|---|---|---|
| Regions | One primary with zones, one for recovery, both approved | CON-03, REQ-026 |
| Network | Hub and spoke | One private connection to PolicyCore |
| Addresses | New range, checked against Northway | Northway already used two of the ranges first proposed |
| Subscriptions | Production and non-production per product group | Separate access and cost |
| Guardrails | Approved regions, no public databases, required tags, diagnostics | Security, cost reports |
| Exceptions | Policy exemption with an expiry date | [Exception process](../07-Architecture-Governance/03-decisions-exceptions-technical-debt.md) |

**The smallest useful landing zone.** The first design listed 140 policies. The team began with 11, each linked to a risk that somebody could explain. Others were added in *audit* mode as real needs appeared.

## 8. Java/Spring Boot implementation perspective

Identity choices reach the code. With managed identity, a Spring Boot service connects to PostgreSQL without a password:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST}:5432/claims?sslmode=require
    username: ${DB_IDENTITY_NAME}
    azure:
      passwordless-enabled: true
```

This uses the Spring Cloud Azure JDBC support for PostgreSQL. Check which Spring Cloud Azure version matches your Spring Boot version **[Verify]**.

A template should contain this from the first day. If developers begin with a password "for now", you will search for it later.

## 9. Azure/cloud implementation perspective

Describe the foundation as code. This Terraform fragment turns a decision about approved regions into a guardrail:

```hcl
data "azurerm_policy_definition" "allowed_locations" {
  display_name = "Allowed locations"
}

resource "azurerm_management_group_policy_assignment" "approved_regions" {
  name                 = "approved-regions"
  display_name         = "CON-03: customer data stays in approved regions"
  management_group_id  = var.landing_zones_group_id
  policy_definition_id = data.azurerm_policy_definition.allowed_locations.id

  parameters = jsonencode({
    listOfAllowedLocations = { value = var.approved_regions }
  })
}
```

The display name carries the constraint's identifier. A developer whose deployment is refused can see *why*.

Before building your own modules, look at Azure Verified Modules and the Azure landing zone accelerators.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Many or few subscriptions | Clear separation against more to manage |
| Hub and spoke or Virtual WAN | Control against less work for many sites |
| Deny or audit | Protection against friction |
| Central or delegated DNS | Consistency against waiting |
| Full or minimal foundation at the start | Completeness against earlier learning |

## 11. Common mistakes

- Copying the organization chart into management groups.
- Reusing address ranges.
- Treating the landing zone as a one-time project.
- Giving teams *Owner* rights because it is easier.
- Applying a hundred policies in *deny* mode on the first day.
- Moving workloads before the foundation has any monitoring.

## 12. Best practices

- Link each foundation choice to a requirement or risk.
- Deliver the foundation together with a first real workload.
- Automate subscription creation.
- Review guardrails with the teams that meet them.
- Test emergency access twice a year.

## 13. Interview questions

1. **What is a landing zone, in business terms?**
   A prepared place where teams can start safely in days, because security, network, cost control and monitoring are already there.
2. **How would you design management groups?**
   By policy need, shallow, with platform and workloads separate. I avoid copying the organization chart.
3. **How does TOGAF help with cloud adoption?**
   It links the move to business goals, covers all four domains, plans transitions and governs the result. CAF then gives Azure-specific guidance.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. In which ADM phase would you normally define the target platform services for cloud hosting?
   A) Phase B  B) Phase D  C) Phase G  D) Phase H
   **Answer: B.**
2. A rule that customer data must remain in certain countries is best recorded as:
   A) An architecture constraint or requirement
   B) A work package
   C) A stakeholder
   D) A Transition Architecture
   **Answer: A.**
3. **Scenario.** The CIO announces that "all systems move to the cloud in one year". What should the architect do first?
   A) Order the network connection
   B) Clarify the drivers, scope and constraints with the sponsor, and agree on an Architecture Vision
   C) Rehost every system
   D) Choose a container platform
   **Best answer: B.**

## 15. Practical exercise

1. Write your organization's three main reasons for using the cloud. Order them.
2. Draw a management group hierarchy with no more than four levels.
3. Choose ten guardrails. Link each to a risk.
4. Plan addresses for three regions and one future acquisition.
5. List every stored password in one application, and its replacement.

**Check:** ask, for each guardrail, "What would happen without it?" Remove those with no answer.

## 16. Summary and key takeaways

- A clear reason settles later trade-offs.
- Organize by policy need, and keep it shallow.
- Identity comes before network as the main protection.
- Start small, with a real workload.

## 17. Further reading and official references

- [Microsoft Cloud Adoption Framework](https://learn.microsoft.com/azure/cloud-adoption-framework/)
- [What is an Azure landing zone?](https://learn.microsoft.com/azure/cloud-adoption-framework/ready/landing-zone/)
- [Hub-spoke network topology](https://learn.microsoft.com/azure/architecture/networking/architecture/hub-spoke)
- [Azure Verified Modules](https://azure.github.io/Azure-Verified-Modules/)
- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220)
