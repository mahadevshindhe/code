# Enough Documentation

Previous: [Continuous architecture and DevOps](02-continuous-architecture-and-devops.md) | [Module index](README.md)

## 1. Topic overview

This note answers one question: **how do you avoid too much documentation and still keep architectural governance?** It also covers automation of documentation.

## 2. Why it matters

Too much documentation has the same effect as none, because nobody can find what is true. But "the code is the documentation" fails as well. Code shows *what* the system does. It cannot say *why*, what was rejected, or which law applies.

## 3. Key concepts

- **Reader first:** a document exists for a person with a question.
- **Living document:** kept current while it is useful.
- **Record:** fixed at a moment, and never updated.
- **Generated documentation:** produced from code or running systems.
- **Docs as code:** kept in version control and reviewed with changes.

## 4. TOGAF terminology

| Term | Use here | Label |
|---|---|---|
| Deliverable | Contractually specified, reviewed and agreed | [TOGAF] |
| Artifact | Describes one aspect of the architecture | [TOGAF] |
| Tailoring | Adapting the framework, including its deliverables | [TOGAF] |
| Minimum documentation set | A useful idea, not a TOGAF term | [Practice] |

**TOGAF does not require you to produce every deliverable and artifact it describes.** It expects you to choose what suits the need **[TOGAF]**.

## 5. Detailed explanation

### Four questions before you write

1. Who will read it, and when?
2. Which decision or task does it support?
3. What happens without it?
4. Who keeps it correct, or is it a record?

Without an answer to the first three, do not write it.

### What must be written, and what can be generated

| Written by people | Generated |
|---|---|
| Goals, reasons, rejected options | API reference |
| Principles and standards | Module and dependency diagrams |
| Quality requirements | List of services and versions |
| Ownership and agreements | Infrastructure inventory |
| Risks and acceptance | Compliance evidence |

### Three sizes

| Change | Minimum |
|---|---|
| **Small:** local, reversible | Pull request description |
| **Medium:** affects another team, or is hard to reverse | ADR, updated context diagram |
| **Large:** several domains, high risk | Vision, ADD of about ten pages, requirements, roadmap, contract, ADRs |

### Keep governance strong with less text

Governance needs four things. None of them requires a long document:

| Need | Light form |
|---|---|
| Is there an agreed direction? | One page |
| Were important decisions made by the right people? | ADR with names and date |
| Is it being followed? | Automated evidence |
| Are departures controlled? | Exception register |

### How to reduce what exists

1. List the documents and their last use.
2. Delete or archive those without a reader.
3. Combine those with the same content, and link instead of copying.
4. Replace lists that go out of date with generated ones.
5. Put an owner and a review date on the rest.

## 6. Architecture diagrams

```mermaid
flowchart TB
    N["Someone wants<br/>a document"] --> A{"A named reader<br/>with a question?"}
    A -->|"No"| X["Do not write it"]
    A -->|"Yes"| B{"Can it come from<br/>code or systems?"}
    B -->|"Yes"| G["Generate it"]
    B -->|"No"| C{"Does it explain a<br/>past decision?"}
    C -->|"Yes"| R["Record: ADR,<br/>never edited"]
    C -->|"No"| L["Living page: owner,<br/>review date"]
```

## 7. Real-world enterprise example

### One project, before and after

| | Earlier project | WP5 |
|---|---|---|
| Documents | 23 | 5 |
| Pages | About 410 | 31, plus generated reference |
| Time to prepare | 11 weeks | 2 weeks, then small updates |
| Correct after six months, by sample | 35% | 90% |
| Audit result | Findings about missing decisions | No findings |

The auditors did not ask for more pages. They asked, "Who accepted this risk, and when?" The 410 pages did not say. The ADRs did.

### What was removed, and what replaced it

| Removed | Replaced by |
|---|---|
| Detailed class design | Code and tests |
| Interface document | OpenAPI, generated |
| Server list | Cloud inventory |
| Weekly architecture status report | Open decisions on the team board |
| 60-page standards document | Service template and 12 rules |

### What was missed

After six months, new employees found it hard to understand *how the parts work together*. The team had removed the overview as well. A four-page guide was added: context, main parts, three important flows and where to look next. Less is right until a real reader has a problem.

## 8. Java/Spring Boot implementation perspective

| Documentation | Generated from |
|---|---|
| API reference | springdoc-openapi, or an OpenAPI file written first |
| Tested API examples | Spring REST Docs |
| Module diagrams | Spring Modulith `Documenter` |
| Configuration reference | `@ConfigurationProperties` metadata |
| Running versions | Actuator `info` endpoint |

An ADR beside the code, in `docs/adr/0018-check-cover-later.md`, is reviewed in the same pull request as the change. That is the easiest moment to write it, because the reasons are still fresh.

Do not expose Actuator endpoints publicly for documentation. Collect the data internally.

## 9. Azure/cloud implementation perspective

| Need | Source |
|---|---|
| Current resources and owners | Azure Resource Graph and tags |
| Policy evidence | Azure Policy compliance |
| Architecture of environments | Terraform or Bicep |
| Live dependencies | Application Insights application map |

A generated diagram shows *everything*. Use it to check a hand-made diagram, not to explain an idea to a manager.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Write or generate | Meaning against accuracy |
| Near the code or in a central place | Current against easy to find |
| Standard template or free form | Comparable against suited to the case |
| Short or complete | Read against covering every question |

## 11. Common mistakes

- Filling every section of a template because it is there.
- Copying the same fact into several documents.
- Generating hundreds of diagrams that nobody reads.
- Confusing a signature with understanding.
- Deleting reasons along with details.
- Documenting for the auditor what the team does not actually do.

## 12. Best practices

- Name the reader at the top.
- Put the decision or answer first.
- One fact, one place, many links.
- Allow empty sections to be removed.
- Test documents with a new colleague.
- Review the document set once a year, with deletion as the goal.

## 13. Interview questions

1. **How do you balance documentation and Agile delivery?**
   I write reasons, boundaries and obligations, and generate the rest. The amount follows risk and the number of people who depend on it.
2. **An auditor wants more documentation. What do you do?**
   I ask which control they need to verify. Usually a clear decision record and automated evidence are better than another document.
3. **What is the smallest useful set for a service?**
   Purpose and owner, context diagram, API reference, quality targets, ADRs and instructions for incidents.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which statement about TOGAF deliverables is correct?
   A) Every deliverable is mandatory in each project
   B) They should be tailored to the needs of the organization and project
   C) They can never be combined
   D) Only The Open Group can approve them
   **Answer: B.**
2. A diagram that shows one aspect of an architecture is best called:
   A) A deliverable  B) An artifact  C) A building block  D) A contract
   **Answer: B.**
3. **Scenario.** A project team says that producing all listed artifacts would use half of its budget. What should the architect do?
   A) Insist on all of them
   B) Select those that answer stakeholder concerns and support decisions, and record the tailoring
   C) Drop all documentation
   D) Ask an external company to write them
   **Best answer: B.**

## 15. Practical exercise

1. List the documents of one project, with the last known reader of each.
2. Mark each as write, generate, record or delete.
3. Take the longest one, and reduce it to two pages.
4. Automate one that is always out of date.
5. Ask a new colleague three questions. Can they find the answers in ten minutes?

**Check:** if you delete a document and nobody notices for three months, you were right.

## 16. Summary and key takeaways

- Write reasons, and generate facts.
- No reader, no document.
- Governance needs decisions and evidence, not pages.
- Tailoring is part of TOGAF, not a departure from it.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Applying the ADM*
- [arc42](https://arc42.org/)
- [Diátaxis, a guide to documentation types](https://diataxis.fr/)
- [Spring Modulith documentation support](https://docs.spring.io/spring-modulith/reference/documentation.html)
- This guide: [Worked document set](../05-Architecture-Content-Framework/04-worked-document-set.md)
