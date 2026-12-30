# The Architecture Repository

[Module index](README.md) | Next: [The Enterprise Continuum](02-enterprise-continuum.md)

## 1. Topic overview

The Architecture Repository holds the output of architecture work: models, standards, decisions, requirements and reference material. This note explains its parts and how to build one that people use.

## 2. Why it matters

Without a repository, each project begins by rediscovering the same facts. With a poor one, people find old information and trust it, which is worse. The aim is modest: when someone asks "What do we have, what have we decided, and what may I use?", they find a correct answer in minutes.

## 3. Key concepts

- **Single source:** each fact is maintained in one place.
- **Logical and physical:** the repository is *one idea*, but may be *several tools*.
- **Living content:** information that is still maintained.
- **Archive:** information kept only as history.

## 4. TOGAF terminology

TOGAF describes these parts **[TOGAF]**:

| Part | Holds |
|---|---|
| **Architecture Metamodel** | The tailored structure for describing architecture |
| **Architecture Capability** | How the architecture practice works: roles, processes, skills |
| **Architecture Landscape** | The architectures of the enterprise, at a point in time |
| **Standards Library** | Standards that new architectures must follow |
| **Reference Library** | Guidelines, templates and patterns to reuse |
| **Governance Repository** | Record of governance activity |
| **Architecture Requirements Repository** | Agreed architecture requirements |
| **Solutions Landscape** | The solutions (SBBs) deployed or planned that support the Architecture Landscape |

**Names in version 9.x.** You will often meet *Standards Information Base (SIB)* for the Standards Library, and *Governance Log* for the Governance Repository. **[Verify]** the 10th Edition names in your copy of the standard before an exam.

## 5. Detailed explanation

### Architecture Landscape

It is divided into three levels:

| Level | Content | Meridian example |
|---|---|---|
| **Strategic** | Long-term summary of the whole enterprise | Capability map with three-year direction |
| **Segment** | One business area or programme | Claims architecture |
| **Capability** | Detail for one capability increment | WP5 document set |

Each may have baseline, transition and target states.

### Architecture Landscape or Solutions Landscape?

| Architecture Landscape | Solutions Landscape |
|---|---|
| What is needed, mainly ABBs | What provides it, mainly SBBs |
| "Event Distribution" | "Azure Event Hubs, production, owned by the platform team" |

### Standards Library or Reference Library?

| Standards Library | Reference Library |
|---|---|
| You **must** follow it, or obtain an exception | You **may** use it to save time |
| Checked for compliance | Judged by usefulness |
| "Use PostgreSQL for relational data" | "Example of a transactional outbox" |

Mixing them causes real problems: either teams treat examples as law, or they treat law as an example.

### Governance Repository

It keeps the decision log, dispensations, compliance assessments, capability assessments, calendar, project portfolio and performance measurements.

### Where content comes from

Projects *use* content at the start and *return* content at the end. The return step is commonly forgotten, so make it part of closing a project.

### Living or archived?

| Content | Treatment |
|---|---|
| Application catalogue | Living, maintained always |
| Standards | Living, with a review date |
| Target architecture | Living until replaced |
| Project design document | Archive after delivery, once lasting facts have moved to living records |
| ADR | Kept forever, never edited after acceptance |

## 6. Architecture diagrams

```mermaid
flowchart TB
    MM["Architecture Metamodel<br/>gives structure to everything"]
    AC["Architecture Capability<br/>how the practice works"]
    subgraph USE["Used to create architectures"]
        SL["Standards Library<br/>must follow"]
        RL["Reference Library<br/>may reuse"]
        RQ["Requirements<br/>Repository"]
    end
    AL["Architecture Landscape<br/>strategic, segment, capability"]
    SO["Solutions Landscape<br/>what is deployed or planned"]
    GR["Governance Repository<br/>decisions and exceptions"]
    MM --> USE
    MM --> AL
    AC --> GR
    USE --> AL
    AL --> SO
    GR -->|"controls"| AL
    AL -->|"good results return"| RL
```

This is a simplified learning diagram, not the official one.

## 7. Real-world enterprise example

### Before

Meridian had an EA tool with 11,000 objects, bought six years earlier. Three people could use it. A sample showed that 60% of the records had no owner or were wrong. Teams used a spreadsheet on a shared drive, because it was *less* wrong.

### What the team did

1. **Asked 20 people** which questions they really had.
2. **Kept only what answered them**, about 400 objects. The rest was archived.
3. **Gave each part one home:**

| Part | Tool | Maintained by |
|---|---|---|
| Landscape: applications, capabilities, data | EA tool | Owners, with a check every quarter |
| Solutions Landscape | Service catalogue fed from builds and Azure | Automation |
| Standards Library | Git, published as a website | Standard owners |
| Reference Library | Git templates and examples | Platform team |
| Decisions and exceptions | Git | Board secretary and teams |
| Requirements | Work tracking tool | Product owners and architects |

4. **Built one search page** over all of them.

### Result

People do not know that the repository has four tools behind it. They search in one place. The most viewed page is *Who owns this system?*, which nobody had expected to matter so much.

### The rule that kept it alive

*If a meeting uses an incorrect fact from the repository, the person who notices corrects it that day.* Frequent use became the quality control.

## 8. Java/Spring Boot implementation perspective

Let each service describe itself. A small file beside the code is easy to maintain, and the build can publish it:

```yaml
apiVersion: backstage.io/v1alpha1
kind: Component
metadata:
  name: claims-service
  description: Registers and assesses insurance claims
  annotations:
    meridian.example/capability: claims-intake
    meridian.example/service-tier: "1"
spec:
  type: service
  lifecycle: production
  owner: claims-team
  dependsOn:
    - component:policy-application
    - resource:claims-database
```

This uses the format of Backstage, an open-source developer portal. The principle works with any tool: *the people who change the system also change its description, in the same review*.

Facts such as versions and dependencies should come from the build itself, not from this file.

## 9. Azure/cloud implementation perspective

| Repository part | Azure source |
|---|---|
| Solutions Landscape | Azure Resource Graph |
| Standards Library, enforced part | Azure Policy definitions |
| Governance Repository | Policy exemptions and compliance history |
| Reference Library | Template specs, Bicep or Terraform modules |
| Data assets | Microsoft Purview |

Compare the Solutions Landscape with the running resources regularly. A resource that is in Azure but not in the landscape is unknown to governance.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| One tool or several | One view and one licence against using what teams already know |
| Detailed or small content | More answers against more maintenance |
| Open or restricted access | Wide use against protection of sensitive details |
| Manual or automated input | Includes meaning against stays accurate |

Make the repository readable by all staff unless there is a specific reason, but keep security weaknesses in a restricted area.

## 11. Common mistakes

- Buying a tool and calling it a repository.
- Loading everything "in case it is useful".
- Allowing only architects to see or change content.
- Keeping no record of when a fact was last checked.
- Mixing mandatory standards with optional examples.
- Never returning project results.

## 12. Best practices

- Begin with questions, not with content.
- Give every item an owner and a review date.
- Automate facts, and let people supply meaning.
- Link the repository to work people already do.
- Remove what nobody uses.
- Measure how quickly a question can be answered.

## 13. Interview questions

1. **What would you put in an architecture repository first?**
   Applications with owners, the capabilities they support, current standards, and decisions. Those answer most early questions.
2. **How do you keep it accurate?**
   Keep it small, automate, put descriptions beside the code, use it in real decisions and correct errors immediately.
3. **Which tool would you choose?**
   First define the questions, users and existing tools. A small organization may need only Git and a catalogue. A large one may need an EA tool for impact analysis.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which part of the repository describes the architectures of the enterprise at a point in time?
   A) Reference Library
   B) Architecture Landscape
   C) Architecture Metamodel
   D) Governance Repository
   **Answer: B.**
2. Which part provides templates, patterns and guidelines for reuse?
   A) Reference Library
   B) Standards Library
   C) Solutions Landscape
   D) Architecture Capability
   **Answer: A.**
3. **Scenario.** At the start of a project, an architect wants to know which rules the new architecture must follow, and whether earlier exceptions were granted in this area. Which two parts should be consulted?
   A) Reference Library and Solutions Landscape
   B) Standards Library and Governance Repository
   C) Architecture Metamodel and Architecture Capability
   D) Requirements Repository and Reference Library
   **Best answer: B.**

## 15. Practical exercise

1. Ask five colleagues which architecture question they last could not answer.
2. For each of the eight repository parts, note where your organization keeps it today.
3. Take ten facts from it and check them. What share is correct?
4. Mark each part as living, archived or missing.
5. Write a service description file for one application.

**Check:** if fewer than eight of the ten facts were right, reduce the content before adding more.

## 16. Summary and key takeaways

- The repository is one idea that may use several tools.
- Standards must be followed. References may be used.
- The landscape shows needs. The solutions landscape shows what meets them.
- Small and trusted is better than large and doubtful.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Metadata Management (G234)](https://publications.opengroup.org/guides/togaf/g234)
- [Backstage: descriptor format](https://backstage.io/docs/features/software-catalog/descriptor-format/)
- This guide: [Content framework and metamodel](../05-Architecture-Content-Framework/02-content-framework-and-metamodel.md)
