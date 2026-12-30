# Data and AI Architectures

Previous: [Platforms and security](03-platforms-and-security.md) | [Module index](README.md)

## 1. Topic overview

This note covers **data mesh**, a way to organize analytical data, and three topics about AI: **AI architecture** in general, **Retrieval-Augmented Generation (RAG)** and **agentic AI**.

> AI products and names change quickly. This note concentrates on responsibilities, risks and controls, which change more slowly.

## 2. Why it matters

AI projects often demonstrate well and then stop. The usual obstacles are familiar to an enterprise architect: unclear ownership, poor data, missing access rules, no way to measure quality and nobody accountable for a wrong answer. These are architecture problems.

## 3. Key concepts

- **Data product:** data offered to others with an owner, a description and a quality promise.
- **Language model:** a system that produces likely text from its input. Likely is not the same as true.
- **Retrieval:** finding relevant content before asking the model.
- **Agent:** a system in which a model chooses steps and uses tools to reach a goal.
- **Prompt injection:** text that makes a model follow instructions from an untrusted source.
- **Evaluation:** measuring quality with a fixed set of cases.

## 4. TOGAF terminology

| Term | Use here | Label |
|---|---|---|
| Data Architecture | Structure and management of data assets. Includes governance | [TOGAF] |
| Principles, requirements, governance | Apply to AI like any other solution | [TOGAF] |
| Data mesh, RAG, agentic AI | Industry terms, not part of the TOGAF core content | [Practice] |

The Open Group publishes new guides regularly. **[Verify]** whether current material covers AI before you say that TOGAF has no guidance on it.

## 5. Detailed explanation

### The approaches

| Approach | Idea | Good when | Main cost |
|---|---|---|---|
| **Data mesh** | Domains own and publish analytical data as products | Large organization with a central data bottleneck | Skills in every domain, shared rules |
| **AI architecture** | Models, data, applications and controls designed together | A decision or task can be improved measurably | Uncertain quality, monitoring |
| **RAG** | Give the model relevant, permitted content with each question | Answers must come from your documents | Content preparation, search quality |
| **Agentic AI** | The model plans steps and calls tools | Steps vary, and mistakes can be caught or undone | Unpredictable paths, wider security risk |

### How each fits the four domains

| Approach | Business | Data | Application | Technology |
|---|---|---|---|---|
| **Data mesh** | Domains accept responsibility for shared data | Data products with owners and contracts | Services publish analytical data as well | Self-service data platform |
| **AI architecture** | Purpose, risk owner, effect on jobs and customers | Quality, rights of use, bias | Model behind a stable interface, with a fallback | Model hosting, cost and quality monitoring |
| **RAG** | Knowledge owners keep content correct | Selected, split, indexed, *permission-aware* content | Retrieval, prompt, model, citations | Search index, model endpoint |
| **Agentic AI** | Limits of authority, human approval | Memory, and a full record of actions | Tools with narrow functions | Isolation, identity, tracing |

### Data mesh

Its four principles, from Zhamak Dehghani, are:

1. domain ownership
2. data as a product
3. self-service data platform
4. federated computational governance

It is mainly an *organizational* change. A company with one good data team and no bottleneck does not need it. You may still borrow the best idea: *every shared data set has an owner and a promise*.

### Do we need AI, and which kind?

| Situation | Start with |
|---|---|
| Exact rules exist | Ordinary code |
| Prediction from structured history | Traditional machine learning |
| Understand or write text | Language model |
| Answer from company documents | RAG |
| Known steps with some language work | Workflow that calls a model at certain steps |
| Steps cannot be known in advance | Agent |

Move down the table only when the row above is not enough. A workflow is easier to test, explain and pay for than an agent.

### How RAG works

**Preparation:** choose sources, clean them, split them, store them with a source, a date and access rights, and index them.

**Question:** identify the user, find content *that this user may see*, give it to the model, answer with sources, or say that no answer was found.

Most poor answers come from poor retrieval or old documents. Changing the model does not repair those.

### Risks and controls

| Risk | Control |
|---|---|
| Confident but wrong answer | Show sources, allow "not found", human review for important cases |
| User sees restricted content | Filter by permission *before* the model |
| Instructions hidden in a document | Treat content as data, limit tools, require approval |
| Agent takes a harmful action | Narrow tools, limits enforced in code, reversible steps |
| Quality falls without notice | Fixed test cases, run after every change |
| Unexpected cost | Limits for each request, user and day |
| Personal data sent to the wrong place | Approved providers and regions, data minimization |

**The most important rule:** *a prompt is not a security control*. "Never approve more than 500 euros" written in a prompt is a request. The same rule in the payment tool is a limit.

### Regulation

Rules on AI, such as the EU AI Act, depend on the use, the role of your organization and the date. Some insurance uses, such as risk assessment and pricing for life and health insurance, may be treated as high risk. Obtain legal advice for a specific case. Record the classification as an architecture requirement. **[Verify]**

## 6. Architecture diagrams

### RAG with permissions

```mermaid
flowchart TB
    U["Employee question"] --> ID["Identify user<br/>and rights"]
    ID --> S["Search only<br/>permitted content"]
    S --> F{"Relevant content<br/>found?"}
    F -->|"No"| N["Say so, and suggest<br/>a person to ask"]
    F -->|"Yes"| M["Model answers from<br/>the content"]
    M --> A["Answer with sources"]
    A --> L["Record question, sources,<br/>version and feedback"]
    N --> L
    D["Owned documents"] --> PR["Clean, split,<br/>add rights and dates"]
    PR --> IX[("Search index")]
    IX --> S
```

### An agent with limits

```mermaid
flowchart TB
    G["Goal"] --> MO["Model proposes<br/>next action"]
    MO --> C{"Policy check<br/>in code"}
    C -->|"Refused"| R
    C -->|"Read only"| T["Run tool"]
    C -->|"Has an effect"| H{"Person approves?"}
    H -->|"Yes"| T
    H -->|"No"| X["Stop and hand over"]
    T --> R{"Done, or limit<br/>reached?"}
    R -->|"Continue"| MO
    R -->|"Done"| E["Result and<br/>action record"]
    R -->|"Limit"| X
```

## 7. Real-world enterprise example

### An assistant for claims staff

**Need:** assessors spent about 25 minutes per complex claim searching 900 policy wording documents.

**The Architecture Vision for this small cycle:** *find the correct clause in under two minutes, with its source. The assessor decides.*

| Stage | Result |
|---|---|
| First demonstration | Impressive |
| Test with 120 real questions | 71% correct |
| Cause of most errors | Old document versions, since nobody owned the archive |
| After cleaning and adding valid dates | 92% correct. Same model |
| Remaining errors | Mostly answered "not found", as intended |

The most valuable work was finding an **owner for the documents**. The claims date also became a search condition: a claim from 2026 must use the wording valid in 2026.

### Two proposals the board treated differently

| Proposal | Decision | Reason |
|---|---|---|
| Agent collects missing documents and drafts a letter. A person sends it | **Approved** | Saves time. Errors are caught before any effect |
| Agent refuses small claims automatically | **Not approved** | Serious effect on customers, unclear explanation and legal position |

For the second, the board suggested the opposite: ordinary *rules* could pay simple, low-value claims quickly, while a person decides on every refusal.

### Data mesh: a partial yes

Meridian has four main domains and one data team. A complete mesh would cost more than the problem. It adopted *data products with owners* for Policy, Claims and Customer, and kept one central platform team. The board will review this if the data team's waiting time exceeds four weeks.

## 8. Java/Spring Boot implementation perspective

Spring AI offers interfaces for models, embeddings, vector stores and tool calling. Use it behind your own port, so that a change of model stays at the edge.

**Filter before the model.** Rights and dates are applied in the search. The model never receives what the user may not see:

```java
record Passage(String text, String source, Set<String> allowedRoles,
               LocalDate validFrom, LocalDate validTo) {

    boolean usableBy(Set<String> userRoles, LocalDate claimDate) {
        return userRoles.stream().anyMatch(allowedRoles::contains)
                && !claimDate.isBefore(validFrom)
                && !claimDate.isAfter(validTo);
    }
}
```

In production, send the same conditions to the search engine as a filter. If you filter only afterwards, the best permitted passages may never have been returned.

**Enforce limits in the tool gate**, whatever the model says:

```java
record ToolCall(String tool, int stepNumber) {}

final class ToolGate {

    enum Decision { RUN, ASK_PERSON, REFUSE }

    private static final Set<String> READ_ONLY = Set.of("findClause", "readClaim");
    private static final Set<String> NEEDS_APPROVAL = Set.of("sendLetter");
    private static final int MAX_STEPS = 10;

    static Decision check(ToolCall call) {
        if (call.stepNumber() > MAX_STEPS) {
            return Decision.REFUSE;
        }
        if (READ_ONLY.contains(call.tool())) {
            return Decision.RUN;
        }
        return NEEDS_APPROVAL.contains(call.tool()) ? Decision.ASK_PERSON : Decision.REFUSE;
    }
}
```

An unknown tool is refused. A refusal also counts as a step, so an agent that keeps asking for a forbidden tool soon reaches its limit and stops. The tool must also use the *user's* rights and not a powerful technical account. "Read only" is not always harmless either: a tool that reads private data and one that fetches any web address can together leak information.

**Testing:** language model answers vary, so combine ordinary tests for the gate and filters with an evaluation set for answer quality.

## 9. Azure/cloud implementation perspective

| Need | Azure option |
|---|---|
| Models from several providers, evaluation, agents | Microsoft Foundry, formerly Azure AI Foundry **[Verify]** current name and features |
| Search by meaning and keyword | Azure AI Search |
| Vectors beside relational data | Azure Database for PostgreSQL with `pgvector` |
| Data platform | Microsoft Fabric, Azure Databricks |
| Catalogue and classification | Microsoft Purview |
| Access without stored keys | Managed identities |
| Control of model traffic and cost | API Management in front of model endpoints |

Check for each model: the region where data is processed, whether data is kept, and the retirement date. **Models are retired much sooner than databases**, so plan replacement as normal work.

## 10. Architecture decisions and trade-offs

| Decision | You gain | You accept |
|---|---|---|
| Data mesh | Domain knowledge near the data | Repeated skills, coordination |
| RAG | Current knowledge with sources | Depends on document quality |
| Fine-tuning | Consistent style or a special task | Training data, repeated work. Poor for changing facts |
| Agent | Handles varied tasks | Less predictable, harder to test |
| Hosted model | Quick start, strong capability | Provider dependence, data questions |
| Self-hosted model | Control | Hardware, skills, updates |

## 11. Common mistakes

- Starting with "We need an agent", and not with a problem.
- Judging quality from a demonstration.
- Indexing every document without owners, dates or rights.
- Writing security rules only in the prompt.
- Giving an agent a general database or shell tool.
- Calling a data warehouse with a new name a data mesh.
- Having no plan for when the model is unavailable or retired.

## 12. Best practices

- State the task, the measure and the owner before choosing a model.
- Create the evaluation set first, from real cases.
- Start with a person deciding. Give more freedom only with evidence.
- Keep tools narrow, and enforce limits in code.
- Record model, prompt and content versions with every answer.
- Offer a way to correct and to object.
- Treat documents as owned data.

## 13. Interview questions

1. **How would you govern AI in a large company?**
   Use the existing governance and add what is new: an inventory of uses, risk classes, approved providers, evaluation evidence and a named business owner. Low-risk uses get a quick route.
2. **RAG or fine-tuning?**
   RAG for facts that change and need sources. Fine-tuning for behaviour or style in a narrow task. They can be combined. I measure RAG first.
3. **How do you protect an agent against prompt injection?**
   Assume that it will sometimes succeed. Separate trusted instructions from content, limit tools and data, check actions in code, require approval for effects, and monitor.
4. **When is data mesh a bad idea?**
   When there is no central bottleneck, domains lack data skills, or the organization expects a product to solve an ownership problem.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Who should normally be accountable for the business result of an AI solution?
   A) The model provider
   B) A named business owner
   C) The infrastructure team
   D) Nobody, since results vary
   **Answer: B.**
2. A new AI capability changes the way a business service works. Which statement fits the ADM best?
   A) Only the Technology Architecture is affected
   B) The impact should be examined across Business, Data, Application and Technology Architectures
   C) The ADM cannot be used
   D) Start in Phase G
   **Answer: B.**
3. **Scenario.** A business unit has built an AI assistant without architects. It is popular, but uses confidential data through an unapproved provider. What is the best response?
   A) Ignore it, because users are satisfied
   B) Assess the risk quickly, limit the immediate exposure, and work with the unit toward a compliant solution that meets the need
   C) Remove it and close the request
   D) Approve it permanently
   **Best answer: B.** Its popularity shows a real need. The exposure must still be stopped quickly.

## 15. Practical exercise

1. Choose one task that involves much reading or searching.
2. Collect 30 real questions with correct answers. This is your evaluation set.
3. Who owns the source documents? Check ten for date and correctness.
4. Decide between code, workflow, RAG and agent. Give the reason.
5. List every tool an agent would need, and class each one: run, ask a person, or refuse.
6. Write one sentence for customers that explains how the system is used.

**Check:** if you cannot collect 30 questions with agreed answers, the task is not yet clear enough to automate.

## 16. Summary and key takeaways

- Data mesh is about ownership before technology.
- Use the simplest approach that solves the task.
- Good retrieval and owned content matter more than a newer model.
- Enforce limits in code, never only in the prompt.
- A person or role stays accountable.

## 17. Further reading and official references

- [Data Mesh Principles and Logical Architecture, Zhamak Dehghani](https://martinfowler.com/articles/data-mesh-principles.html)
- [NIST AI Risk Management Framework](https://www.nist.gov/itl/ai-risk-management-framework)
- [OWASP GenAI Security Project](https://genai.owasp.org/)
- [Spring AI reference](https://docs.spring.io/spring-ai/reference/)
- [Azure: design and develop a RAG solution](https://learn.microsoft.com/azure/architecture/ai-ml/guide/rag/rag-solution-design-and-evaluation-guide)
- [EU AI Act, official text](https://eur-lex.europa.eu/eli/reg/2024/1689/oj)
