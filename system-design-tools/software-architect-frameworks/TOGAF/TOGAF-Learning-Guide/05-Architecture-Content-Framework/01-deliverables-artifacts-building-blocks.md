# Deliverables, Artifacts and Building Blocks

[Module index](README.md) | Next: [Content framework and metamodel](02-content-framework-and-metamodel.md)

## 1. Topic overview

TOGAF sorts architecture work products into three categories. A **deliverable** is agreed, an **artifact** describes, and a **building block** is a part of the enterprise itself. This note explains each, and the two kinds of building block.

## 2. Why it matters

The difference is practical. If you treat every diagram as a deliverable, each needs formal approval and work slows. If you treat nothing as a deliverable, nobody has agreed to anything. The building block idea is equally useful: it separates *what you need* from *what you buy*.

## 3. Key concepts

| | Deliverable | Artifact | Building block |
|---|---|---|---|
| **What is it?** | A work product that is formally reviewed and agreed | A description of one aspect of the architecture | A part of the enterprise that can be combined with others |
| **Example** | Architecture Definition Document | Application/Data matrix | Customer record capability |
| **Test** | Does someone approve it? | Does it answer a question? | Could it be reused or replaced? |
| **Relationship** | Contains artifacts | Describes building blocks | Is described by artifacts |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Deliverable | A work product that is contractually specified, and formally reviewed, agreed and signed off by stakeholders | [TOGAF] |
| Artifact | A work product that describes an aspect of the architecture | [TOGAF] |
| Building block | A potentially reusable component of enterprise capability that can be combined with others to deliver architectures and solutions | [TOGAF] |
| Architecture Building Block (ABB) | Captures architecture requirements, and directs and guides the development of SBBs | [TOGAF] |
| Solution Building Block (SBB) | Defines which products and components will implement the functionality. It is product-aware | [TOGAF] |

## 5. Detailed explanation

### Deliverables

Deliverables are usually produced by a project. They are archived when it ends, or moved into the repository as a reference, standard or snapshot of the landscape. "Contractually specified" does not always mean a legal contract. It means that people agreed in advance to produce it.

A deliverable need not be a long document. A short page in a wiki, with a recorded approval, can serve.

### Artifacts

Artifacts come in three forms:

| Form | Shows | Example |
|---|---|---|
| **Catalog** | A list of things | Application Portfolio |
| **Matrix** | Relationships between two types of things | Application/Data |
| **Diagram** | A picture of things and relationships | Application Communication |

One artifact can appear in several deliverables, so maintain it once and refer to it.

### Building blocks

A good building block **[TOGAF]**:

- has a defined boundary and is recognizable to subject experts
- may work with other, dependent building blocks
- may be made of smaller building blocks
- is ideally reusable, replaceable and well specified

Building blocks exist at any level: a business capability, an application or a technology service.

### ABB and SBB

| | ABB | SBB |
|---|---|---|
| **States** | What is needed | What will provide it |
| **Product names** | No | Yes, or a specific custom build |
| **Mostly developed** | Phases A to D | Phase E onward |
| **Changes when** | The need changes | The product, price or technology changes |

One ABB may be met by several SBBs, and one SBB may meet several ABBs.

An ABB specification normally covers functionality and attributes, interfaces, interoperability, dependencies, and links to business entities and policies. An SBB specification adds the implemented interfaces, performance, configuration, constraints and the ABBs it meets.

## 6. Architecture diagrams

```mermaid
flowchart TB
    R["Requirement<br/>Policy changes reach Claims within 60 seconds,<br/>even after an outage"]
    R --> ABB["ABB: Event Distribution<br/>ordered per key, replay for 7 days,<br/>access control"]
    ABB --> S1["SBB option: Azure Event Hubs<br/>CHOSEN"]
    ABB --> S2["SBB option: self-managed Kafka<br/>rejected, operating effort"]
    ABB --> S3["SBB option: nightly files<br/>rejected, fails the requirement"]
```

Without the ABB in the middle, the discussion would be "Event Hubs or Kafka?". With it, each option is judged against the same need, and the third is easily ruled out.

## 7. Real-world enterprise example

Meridian's first review pack for Claims was 90 pages. It contained every diagram, and nobody read it fully. The team sorted the contents:

| Item | Category | Treatment |
|---|---|---|
| Architecture Definition Document | Deliverable | 12 pages, approved by the board |
| Requirements specification | Deliverable | Table of measurable items, approved |
| Application/Data matrix | Artifact | Maintained in the repository, linked |
| Sequence diagrams | Artifact | Kept with the code, linked |
| Event Distribution | ABB | Described once, reused by all domains |
| Event Hubs configuration | SBB | Owned by the platform team |

Approval time fell because reviewers approved *decisions*, not drawings. When the Policy team needed events, it reused the ABB, so there was no second product selection.

## 8. Java/Spring Boot implementation perspective

An ABB is like a Java interface, and an SBB is like its implementation:

```java
/** Like an ABB: what the business needs, with no product named. */
interface DocumentStore {
    String save(byte[] content, String mediaType);
}

/** Like an SBB: one way to provide it. */
final class InMemoryDocumentStore implements DocumentStore {

    private final Map<String, byte[]> documents = new ConcurrentHashMap<>();

    @Override
    public String save(byte[] content, String mediaType) {
        String id = UUID.randomUUID().toString();
        documents.put(id, content.clone());
        return id;
    }
}
```

The comparison has two limits:

- An ABB also includes qualities such as retention, security and cost, which an interface cannot express.
- Having an ABB does **not** mean you must write an abstraction in code for every product. Do that where replacement or testing justifies it. Wrapping everything "in case we change vendor" usually adds cost with no return.

## 9. Azure/cloud implementation perspective

| ABB (need) | Important attributes | Candidate SBBs |
|---|---|---|
| Event Distribution | Order per key, replay, throughput | Event Hubs, Kafka |
| Task Queue | One receiver, failed-message handling | Service Bus, RabbitMQ |
| Document Storage | Retention, immutability | Blob Storage |
| Secret Management | Rotation, audit | Key Vault |
| Service Hosting | Zones, scaling, private network | AKS, Container Apps, App Service |

If a cloud diagram contains only product icons, try rewriting it as ABBs. Two icons that become the same ABB may be duplication.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Many deliverables or few | Formal evidence against speed. Regulated work needs more |
| ABB before SBB, or product first | Fair comparison against time. If a product is already mandated, record it as a constraint |
| Large or small building blocks | Large are simpler to manage. Small are more reusable, but numerous |
| Reuse or build again | Reuse saves effort, but ties teams to a shared schedule |

## 11. Common mistakes

- Calling every work product a deliverable.
- Naming a product in an ABB.
- Copying an artifact into several documents, so the versions drift apart.
- Designing for reuse before a second user exists.
- Treating "SBB" as meaning only purchased products. Custom software can be one.

## 12. Best practices

- List the deliverables for a piece of work at the start, with an approver for each.
- Keep artifacts in one place and link to them.
- Write the ABB's quality attributes as numbers.
- Record rejected SBBs and the reasons.
- Give each reusable building block an owner.

## 13. Interview questions

1. **What is the difference between a deliverable and an artifact?**
   A deliverable is formally agreed. An artifact describes one aspect and usually forms part of a deliverable. For example, a data matrix inside an Architecture Definition Document.
2. **Why separate ABBs from SBBs?**
   It keeps the need stable while products change, allows fair comparison and shows where two products serve the same need.
3. **How do you encourage reuse?**
   Make reusable parts easy to find and good to use, give them an owner and support, and prove them with two real users. Mandating reuse alone does not work.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which is formally reviewed, agreed and signed off by stakeholders?
   A) Artifact  B) Deliverable  C) Building block  D) Viewpoint
   **Answer: B.**
2. Which statement about SBBs is correct?
   A) They are independent of products
   B) They are developed only in the Preliminary Phase
   C) They define the products and components that implement functionality
   D) They replace ABBs once chosen
   **Answer: C.** The ABB remains as the statement of need.
3. **Scenario.** In Phase D, a stakeholder asks you to write "Oracle Database 19c" as the building block for transactional storage. No product decision has been made. What should you do?
   A) Write it as requested
   B) Specify the required capability as an ABB, and record the product as a candidate for Phase E, or as a constraint if it is truly mandatory
   C) Refuse to discuss products before Phase G
   D) Choose a different product
   **Best answer: B.**

## 15. Practical exercise

1. Collect ten architecture documents or diagrams from one project.
2. Classify each as a deliverable, artifact, or description of a building block.
3. For each deliverable, name the person who approved it.
4. Choose one product you use, and write the ABB behind it with four measurable attributes.
5. Name two other SBBs that could meet it.

**Check:** a "deliverable" with no approver is probably an artifact.

## 16. Summary and key takeaways

- Deliverables are agreed, artifacts describe, and building blocks compose.
- ABB means need. SBB means solution.
- Approve decisions, and link to supporting artifacts.
- Keep the need stable, so that products can change.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- This guide: [Phase E](../03-Architecture-Development-Method/Phase-E-Opportunities-Solutions/README.md)
