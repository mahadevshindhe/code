# The Enterprise Continuum

Previous: [The Architecture Repository](01-architecture-repository.md) | [Module index](README.md) | Next: [Managing reusable assets](03-managing-reusable-assets.md)

## 1. Topic overview

The Enterprise Continuum classifies architecture and solution assets from **generic** to **organization-specific**. It contains two parts: the **Architecture Continuum**, which concerns what is needed, and the **Solutions Continuum**, which concerns what provides it.

## 2. Why it matters

It sounds abstract, but it answers a practical question that saves a lot of money: *"Has somebody already solved this, and at what level?"* If a general solution exists, you should not build your own. If your need is truly unusual, you should know that you are paying for it.

## 3. Key concepts

- **Generic:** useful to almost any organization.
- **Specific:** useful only to yours.
- **Adapt to the right:** take something general and make it fit.
- **Generalize to the left:** take something specific that proved useful, and make it reusable.
- **Continuum:** a gradual scale, not four separate boxes.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Enterprise Continuum | A view of the repository that gives methods for classifying architecture and solution artifacts, as they evolve from generic to organization-specific | [TOGAF] |
| Architecture Continuum | A way to define and understand generic rules, representations and relationships in an architecture | [TOGAF] |
| Solutions Continuum | A way to describe and understand the implementation of what the Architecture Continuum defines | [TOGAF] |
| Foundation Architecture | Generic building blocks and principles on which more specific architectures can be built | [TOGAF] |

## 5. Detailed explanation

### Architecture Continuum

| Type | Useful for | Example |
|---|---|---|
| **Foundation** | Any IT organization | General platform services: messaging, identity, storage |
| **Common Systems** | A problem shared across many industries | Security architecture, integration architecture |
| **Industry** | One industry | Reference models for banking or insurance |
| **Organization-Specific** | One enterprise | Meridian's claims architecture |

### Solutions Continuum

| Type | Example |
|---|---|
| **Foundation Solutions** | Operating system, Java platform, Kubernetes, PostgreSQL |
| **Common Systems Solutions** | API gateway product, identity product, monitoring platform |
| **Industry Solutions** | Insurance policy administration package |
| **Organization-Specific Solutions** | Meridian's Claims Service |

### How the two relate

The Architecture Continuum *guides* the Solutions Continuum. An architecture at each level is realized by solutions at that level. In the other direction, available solutions show what is practical.

This matches ABB and SBB: ABBs mostly belong to the first, and SBBs to the second.

### Moving along the continuum

| Direction | Means | Risk |
|---|---|---|
| **Left to right** | Adapting a general asset to your need | Adapting so much that you cannot upgrade |
| **Right to left** | Turning a proven local asset into a shared one | Generalizing before anyone else needs it |

### Industry models

| Industry | Example of a known body |
|---|---|
| Banking | BIAN |
| Insurance | ACORD |
| Telecommunications | TM Forum |
| Healthcare | HL7, for data exchange standards |

Use these for vocabulary and completeness. They are starting points, not targets to copy.

### Older reference models

TOGAF 9 included the *Technical Reference Model* as a Foundation Architecture, and the *III-RM* as a Common Systems Architecture. The Open Group's catalogue now marks both guides as historical. You may still see them in older study material.

## 6. Architecture diagrams

```mermaid
flowchart LR
    subgraph AC["Architecture Continuum: what is needed"]
        A1["Foundation"] --> A2["Common<br/>Systems"] --> A3["Industry"] --> A4["Organization-<br/>Specific"]
    end
    subgraph SC["Solutions Continuum: what provides it"]
        S1["Foundation<br/>Solutions"] --> S2["Common Systems<br/>Solutions"] --> S3["Industry<br/>Solutions"] --> S4["Organization-<br/>Specific Solutions"]
    end
    A1 -.->|"guides"| S1
    A2 -.->|"guides"| S2
    A3 -.->|"guides"| S3
    A4 -.->|"guides"| S4
```

## 7. Real-world enterprise example

### Meridian's needs, placed on the continuum

| Need | Level | Decision |
|---|---|---|
| Container hosting | Foundation | Use a managed service |
| Identity | Common Systems | Use a product |
| Monitoring | Common Systems | Use a product |
| Premium collection | Common across several industries | Keep the package |
| Claims data exchange with other insurers | Industry | Follow the industry standard |
| Claims assessment | Organization-specific | Build |
| Classic car cover | Organization-specific | Build |

A budget review compared this with where developers actually spent time. **About 40% went to foundation and common systems work**: an in-house deployment tool, a custom login service and a home-made logging system. None of it made Meridian different from its competitors.

Those three were replaced with products over a year. The people who had built them moved to claims and pricing. They were consulted first, since they knew which local needs the products had to meet.

### Right to left: a successful generalization

The Claims team's idempotency code worked well. When the Policy team asked for the same thing, the two teams took out the common part and made a shared library. They waited for the *second* real user before generalizing, so the design reflected two needs and not a guess.

### Left to right: a warning

Before the programme, Northway had bought an insurance package and changed it so much that it could not be upgraded. An industry solution had become an organization-specific one, with the licence cost of the first and the maintenance cost of the second.

## 8. Java/Spring Boot implementation perspective

You already work along a continuum:

| Level | Java example |
|---|---|
| Foundation | Java platform, Spring Framework |
| Common Systems | Spring Security, Spring Kafka |
| Industry | A library for an insurance message standard |
| Organization-specific | `meridian-starter-web`, Claims domain model |

Before writing a shared component, look left first:

1. Does Java or Spring already do it?
2. Is there a maintained open-source library?
3. Does another team have it?
4. Only then, build it.

Many internal "frameworks" are Spring features with different names and fewer users.

## 9. Azure/cloud implementation perspective

| Continuum level | Azure example |
|---|---|
| Foundation | Virtual networks, storage, AKS |
| Common Systems | API Management, Microsoft Entra ID, Azure Monitor |
| Industry | Industry-specific solutions and data models |
| Organization-specific | Your landing zone configuration and workloads |

Cloud providers keep moving to the right, offering services that used to be custom work. Review your custom components each year: something you were right to build may now be available as a service.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Use generic or build specific | Low cost and wide support against an exact fit |
| Configure or customize a package | Safe upgrades against closer match |
| Follow the industry model fully | Easy exchange against local simplicity |
| Generalize early or late | Possible reuse against wasted design |

## 11. Common mistakes

- Treating the Enterprise Continuum as a tool or a database.
- Confusing it with the repository.
- Reading it as a maturity scale. Specific is not better than generic.
- Building foundation services with no special need.
- Customizing packages until they cannot be upgraded.
- Copying an industry model without adapting it.

## 12. Best practices

- Ask "How far left can we find this?" at the start of each design.
- Spend custom development on what differentiates you.
- Wait for a second user before generalizing.
- Prefer configuration to customization.
- Compare your effort with the continuum once a year.

## 13. Interview questions

1. **Explain the Enterprise Continuum simply.**
   A scale from generic to specific, for both needs and solutions. It helps us reuse what exists, and build only what makes us different.
2. **How is it different from the repository?**
   The repository stores content. The continuum classifies it.
3. **How do you use it in build or buy decisions?**
   Place the need on the scale. The further left, the stronger the case for buying or reusing. The further right, the more reason to build, if it truly differentiates us.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which sequence runs from most generic to most specific?
   A) Industry, Foundation, Common Systems, Organization-Specific
   B) Foundation, Common Systems, Industry, Organization-Specific
   C) Organization-Specific, Industry, Common Systems, Foundation
   D) Common Systems, Foundation, Organization-Specific, Industry
   **Answer: B.**
2. The Enterprise Continuum is made up of:
   A) The Strategic and Segment Architectures
   B) The Architecture Continuum and the Solutions Continuum
   C) The Standards and Reference Libraries
   D) The Baseline and Target Architectures
   **Answer: B.**
3. **Scenario.** An insurer is starting a claims architecture. The team plans to design everything from nothing. What should the architect suggest first?
   A) Begin with detailed technology choices
   B) Look for relevant Foundation, Common Systems and Industry assets, and adapt them where suitable
   C) Copy a competitor's architecture
   D) Buy the largest available package
   **Best answer: B.**

## 15. Practical exercise

1. List ten components your organization built itself.
2. Place each on the Solutions Continuum.
3. For every item at Foundation or Common Systems level, name an available alternative.
4. Estimate how many people maintain those items.
5. Find one specific asset that a second team now needs.

**Check:** for each custom component on the left side, can you state the special need in one sentence?

## 16. Summary and key takeaways

- The continuum classifies, while the repository stores.
- Look left before you build.
- Generalize only after a second real need.
- Specific is a cost that must earn its place.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- [BIAN](https://bian.org/)
- [ACORD](https://www.acord.org/)
