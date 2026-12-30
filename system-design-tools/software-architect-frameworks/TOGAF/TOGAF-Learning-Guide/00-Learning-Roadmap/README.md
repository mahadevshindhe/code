# Learning Roadmap

[Back to the guide](../README.md)

Seven levels, each building on the one before. Move on when you can do the **exit check** without notes, not when you finish reading.

```mermaid
flowchart LR
    L1["1. EA<br/>Fundamentals"] --> L2["2. Framework<br/>and ADM"]
    L2 --> L3["3. Domains<br/>and Content"]
    L3 --> L4["4. Governance,<br/>Repository,<br/>Techniques"]
    L4 --> L5["5. Cloud-Native<br/>and Modern"]
    L5 --> L6["6. Enterprise<br/>Transformation"]
    L6 --> L7["7. Capstone and<br/>Certification"]
```

## What changes as you move from Solution to Enterprise Architect

You already make sound decisions within one system. The new skill is making decisions that hold across many systems, teams and years.

| | Solution Architect | Enterprise Architect |
|---|---|---|
| **Scope** | One solution or programme | The whole enterprise or a major segment |
| **Main question** | How should we build this? | What should we build, change or retire, and in what order? |
| **Starting point** | Requirements | Strategy and business capabilities |
| **Time horizon** | The delivery timeline | Several years, through transition states |
| **Typical output** | Solution design, ADRs | Target architecture, roadmap, principles, standards |
| **Influence through** | Design authority | Governance, funding and persuasion |

These are typical patterns **[Practice]**. Titles vary between companies.

## Choose a route

| Your goal | Route |
|---|---|
| **Full development** (recommended) | Levels 1 to 7 in order |
| **Certification first** | 1, 2, 3, 4, then `16`. Return to 5, 6 and the capstone afterwards |
| **A modernization project now** | 1, 2, then 6 and the capstone. Use 3 to 5 as reference |

---

## Level 1: Enterprise Architecture Fundamentals

**Folders:** `01-Enterprise-Architecture-Fundamentals`, `02-TOGAF-Framework-Overview`

**Objectives**
- Explain what Enterprise Architecture (EA) is for, in business terms.
- Separate the enterprise, solution, software and technical architecture roles.
- Describe how TOGAF 10 is organized and how it differs from 9.2.

**Topics, in order**
1. What EA is and why organizations need it
2. EA vs Solution vs Software Architecture, and the matching roles
3. Aligning business strategy and IT strategy
4. Architecture principles, vision and capability
5. Operating models: centralized, decentralized and federated
6. Maturity models
7. EA frameworks compared
8. TOGAF history, structure, and 9.2 vs 10

**Exercises**
1. List 10 to 15 applications from a landscape you know. For each, record its owner, the business capability it supports, its technology and its age. Note what you could not find out: those gaps are a reason EA exists.
2. Write three architecture principles for Meridian Insurance. Give each a name, statement, rationale and implications.

**Outcomes:** You can justify EA to a sceptical executive and explain TOGAF's structure on a whiteboard.

**Self-assessment**
1. Two business units want to buy separate customer platforms. What does an EA consider that a Solution Architect may not?
2. When does a decentralized architecture model work better than a centralized one?
3. What is the difference between Fundamental Content and a Series Guide?
4. What makes "use microservices" a poor architecture principle?

**Exit check:** Explain EA's value in two minutes without using the words *framework*, *governance* or *alignment*.

---

## Level 2: TOGAF Framework and ADM

**Folder:** `03-Architecture-Development-Method`

**Objectives**
- Explain every ADM phase: its purpose, inputs, activities and outputs.
- Tailor and iterate the ADM instead of following it as a waterfall.
- Show how Requirements Management connects to every phase.

**Topics, in order**
1. The ADM as a whole, and iteration
2. Preliminary Phase and Phase A: set up and agree the work
3. Phases B, C and D: develop the architectures
4. Phases E and F: turn gaps into a plan
5. Phases G and H: govern delivery and manage change
6. Requirements Management
7. Tailoring the ADM to size, risk and delivery style

| Phases | The question they answer |
|---|---|
| Preliminary | Are we ready and equipped to do architecture here? |
| A | What are we trying to achieve, for whom, and is it approved? |
| B, C, D | Where are we now, where do we need to be, and what is the gap? |
| E, F | What work closes the gap, and in what order? |
| G | Is what is being built what we agreed? |
| H | Has something changed enough to need a new cycle? |

**Exercises**
1. Take a project you delivered and map its real activities to ADM phases. Which phases were skipped, and what did that cost?
2. Draft a one-page Architecture Vision for Meridian's modernization: problem, stakeholders, scope, target outcome and main risks.

**Outcomes:** You can choose the right phase for a situation and tailor the ADM with reasons.

**Self-assessment**
1. A regulation changes during Phase F. Where does the change enter the ADM, and what might be revisited?
2. Why do B, C and D each compare a baseline with a target?
3. What is the difference between the work of Phase E and Phase F?
4. How does Phase G differ from project management?

**Exit check:** Draw the ADM from memory and give one key output for each phase.

---

## Level 3: Architecture Domains and Content Framework

**Folders:** `04-Architecture-Domains`, `05-Architecture-Content-Framework`, `09-Architecture-Views-and-Modelling`

**Objectives**
- Develop Business, Data, Application and Technology architectures that trace to each other.
- Tell deliverables, artifacts and building blocks apart.
- Choose views that answer stakeholder concerns.

**Topics, in order**
1. Business Architecture: capabilities, value streams, organization
2. Data Architecture: ownership, governance, integration
3. Application Architecture: portfolio, interfaces, rationalization
4. Technology Architecture: platform, security, resilience
5. Deliverables, artifacts and building blocks (ABBs and SBBs)
6. Catalogs, matrices and diagrams
7. Stakeholders, concerns, viewpoints and views
8. Notations: ArchiMate, UML and C4, and how each relates to TOGAF

Spend the most time on Business Architecture. It is usually the largest gap for an architect with a Java background.

**The content terms, by example**

| Term | Meaning | Meridian example |
|---|---|---|
| Deliverable | A formally agreed and reviewed work product | Architecture Definition Document |
| Artifact | A catalog, matrix or diagram describing part of the architecture | Application/data matrix |
| Architecture Building Block (ABB) | A required capability, independent of product | "Event streaming" |
| Solution Building Block (SBB) | What realizes the ABB | Apache Kafka, or Azure Event Hubs |

**Exercises**
1. Build a two-level capability map for Meridian. Mark each capability as differentiating or commodity.
2. Trace one capability down through its data, applications and technology. Each break in the chain is a finding.
3. Write one ABB with two competing SBBs, and say how you would choose.

**Outcomes:** You can produce a consistent four-domain description and defend every diagram in it.

**Self-assessment**
1. How does a business capability differ from a business process?
2. Two services write to the same customer table. Which domains does this concern, and why?
3. Is a C4 container diagram a TOGAF artifact? Explain the nuance.
4. Can one deliverable contain many artifacts?

**Exit check:** For any diagram you draw, name the stakeholder and the concern it addresses.

---

## Level 4: Governance, Repository and Techniques

**Folders:** `06-Architecture-Techniques`, `07-Architecture-Governance`, `08-Architecture-Repository`

**Objectives**
- Apply ADM techniques to real decisions.
- Run an architecture review that improves delivery instead of blocking it.
- Organize architecture assets so that teams reuse them.

**Topics, in order**
1. Principles, stakeholder management and business scenarios
2. Gap analysis, interoperability and trade-off analysis
3. Risk management and transformation readiness
4. Architecture Board, contracts and compliance
5. ADRs, exceptions and technical debt **[Practice]**
6. Architecture Repository
7. Enterprise Continuum: from generic to organization-specific

**Exercises**
1. Make a stakeholder power/interest grid for Meridian. Decide what each group needs to see.
2. Review a Spring Boot service you know against ten criteria you choose. Classify each finding as must fix, accepted with an expiry date, or advisory.
3. Do a gap analysis between a current and target application list: retained, changed, new and removed.

**Outcomes:** You can chair a review, record its decision and handle an exception fairly.

**Self-assessment**
1. A team needs to break a standard to meet a legal deadline. What do you do?
2. What is the difference between the Enterprise Continuum and the Architecture Repository?
3. What makes an architecture contract useful instead of ceremonial?
4. How would you tell that a review board is adding delay without value?

**Exit check:** Run a mock review and issue a written decision that a team could act on.

---

## Level 5: Cloud-Native and Modern Software Architecture

**Folders:** `10-Modern-Software-Architecture`, `11-Cloud-and-Azure-Architecture`, `12-Agile-and-DevOps-Architecture`

This level uses your existing strengths. The new part is linking each technical choice to an enterprise reason.

**Objectives**
- Place modern architecture styles within the four domains.
- Use the ADM to guide a Java migration to Azure.
- Keep governance effective at Agile delivery speed.

**Topics, in order**
1. Monolith, modular monolith, SOA and microservices
2. DDD, hexagonal and clean architecture
3. Event-driven, API-led and integration architecture
4. Data mesh, platform engineering and Zero Trust
5. AI, RAG and agentic architectures
6. Azure landing zones, networking and identity
7. AKS, App Service, messaging, data and observability
8. Resilience, disaster recovery and hybrid cloud
9. Iterative ADM, fitness functions and automated governance

**Exercises**
1. Decide whether Meridian's policy module should become a microservice, a module in a modular monolith, or stay as it is. Write an ADR.
2. Turn one architecture rule into an automated test, for example an ArchUnit rule that stops domain code depending on Spring.
3. Sketch an Azure landing zone for Meridian and link each main choice to a requirement.

**Outcomes:** You can explain when *not* to use microservices, Kubernetes or an AI agent.

**Self-assessment**
1. Which organizational conditions make microservices a poor choice?
2. When would you choose App Service over AKS?
3. Which governance checks belong in a pipeline, and which need people?
4. What new risks does an agentic system bring to each of the four domains?

**Exit check:** Defend one technology choice to a CFO using cost, risk and business outcome only.

---

## Level 6: Enterprise Architecture Transformation

**Folders:** `13-Enterprise-Transformation`, `14-Architecture-Leadership`

**Objectives**
- Build a roadmap whose every step delivers value.
- Make portfolio, build-vs-buy and legacy decisions.
- Influence people who do not report to you.

**Topics, in order**
1. Current, target and transition architectures
2. Portfolio rationalization
3. Build vs buy, and vendor evaluation
4. Legacy modernization and technology lifecycle
5. Cost, value realization and risk
6. Communication, facilitation and negotiation
7. Architecture metrics and KPIs

**Exercises**
1. Classify your Level 1 application list as tolerate, invest, migrate or eliminate **[Practice]**. Justify the hardest two.
2. Design two transition architectures between Meridian's current and target states. Each must run safely in production if funding stops there.
3. Present the same roadmap in one page to a CEO, and in one page to engineering leads.

**Outcomes:** You can lead a roadmap discussion with both executives and engineers.

**Self-assessment**
1. Why is a transition architecture more than a project milestone?
2. The business wants features and you need to retire a platform. How do you negotiate?
3. Which architecture metrics could be gamed, and how?
4. When is leaving a legacy system alone the right decision?

**Exit check:** Present a roadmap and answer "what happens if we do nothing?" with evidence.

---

## Level 7: Capstone and Certification

**Folders:** `15-Capstone-Enterprise-Modernization`, `16-Certification-Preparation`

**Objectives**
- Apply the ADM end to end to one modernization.
- Prepare for the certification exams.

### Capstone sequence

| Step | ADM phase | Output |
|---|---|---|
| 1 | Preliminary, A | Principles, governance model, Architecture Vision |
| 2 | B | Business Architecture |
| 3 | C | Data and Application Architectures |
| 4 | D | Technology Architecture |
| 5 | B to D | Current state, target state and gap analysis |
| 6 | E, F | Roadmap, transition architectures and migration strategy |
| 7 | G, H | Review checklist, compliance approach and change triggers |
| 8 | All | Architecture Definition Document and ADRs |

### Certification

The Open Group lists these routes to **TOGAF Enterprise Architecture Practitioner**:

| Starting point | Exam |
|---|---|
| No TOGAF certification | Part 1 (OGEA-101) then Part 2 (OGEA-102), or the combined exam (OGEA-103) |
| TOGAF Enterprise Architecture Foundation | Part 2 (OGEA-102) |
| TOGAF 9 Certified | Bridge exam (OGEA-10B) |

Exam format, **[Verify]**. These figures come from search results, because the official exam pages could not be opened when this was written:

| Exam | Questions | Time | Style |
|---|---|---|---|
| OGEA-101 | 40 | 60 min | Multiple choice, closed book |
| OGEA-102 | 8 | 90 min | Scenario-based, open book (electronic copy supplied) |
| OGEA-103 | 48 | 150 min | Both parts combined |

Sources disagreed on the Part 1 pass mark: 60% in one and 55% in another. Check the current figures with The Open Group before booking.

**Exercises**
1. Complete the capstone, then review it with your own Level 4 checklist.
2. Answer scenario questions by ranking all the options before choosing. Explain why the second-best option loses.
3. Keep an error log by ADM phase and revise the weakest phase first.

**Outcomes:** You have a portfolio-quality architecture and are ready to book an exam.

**Self-assessment**
1. Can you trace every capstone roadmap item to a gap, and every gap to a business goal?
2. Which capstone decisions would you reverse if the budget were halved?
3. Can you say which of your answers are TOGAF, and which are your own practice?

**Exit check:** Present the capstone in 20 minutes and take challenges from another architect.

---

## Progress tracker

- [ ] Level 1: Enterprise Architecture Fundamentals
- [ ] Level 2: TOGAF Framework and ADM
- [ ] Level 3: Domains and Content Framework
- [ ] Level 4: Governance, Repository and Techniques
- [ ] Level 5: Cloud-Native and Modern Software Architecture
- [ ] Level 6: Enterprise Transformation
- [ ] Level 7: Capstone and Certification

## References

- [TOGAF Standard, 10th Edition (C220)](https://publications.opengroup.org/c220)
- [TOGAF certification portfolio](https://www.opengroup.org/certifications/togaf-certification-portfolio)
- [OGEA-101 exam plan](https://help.opengroup.org/hc/en-us/articles/32158230604050-What-Is-the-Exam-Plan-for-the-OGEA-101-TOGAF-Enterprise-Architecture-Part-1-Exam)
- [OGEA-102 exam plan](https://help.opengroup.org/hc/en-us/articles/32158246401042-What-Is-the-Exam-Plan-for-the-OGEA-102-TOGAF-Enterprise-Architecture-Part-2-Exam)
- Series Guides most useful for this path: [Business Capabilities, Version 2 (G211)](https://publications.opengroup.org/guides/togaf/g211), [Value Streams (G178)](https://publications.opengroup.org/guides/togaf/g178), [Applying the TOGAF ADM using Agile Sprints (G210)](https://publications.opengroup.org/guides/togaf/g210), [Microservices Architecture (G21I)](https://publications.opengroup.org/guides/togaf/g21i), [Integrating Risk and Security (G152)](https://publications.opengroup.org/guides/togaf/g152)
