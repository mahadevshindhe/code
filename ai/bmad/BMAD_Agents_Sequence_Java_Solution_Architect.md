# BMAD Agents and Execution Sequence

## A practical operating guide for Java Solution Architects

**Audience:** Java Solution Architects and Technical Leads\
**Example stack:** Java 21+, Spring Boot, Maven/Gradle, PostgreSQL, REST
APIs\
**Reference date:** 20 December 2026

> **Version awareness:** BMAD evolves. This guide describes the current
> official BMAD Method agent model at the time of writing. Your
> installed skills and `/bmad` help are authoritative. Older tutorials
> may show different agents, names, or commands; do not mix versions.

## 1. How BMAD agents work

An **agent** is a specialist persona; a **skill/workflow** is a specific
job it performs.

  --------------------------------------------------------------------------
  Agent                   Skill ID                   Responsibility
  ----------------------- -------------------------- -----------------------
  BMad Agent              `bmad`                     Coordinates the
                                                     experience, inspects
                                                     project context,
                                                     recommends next steps,
                                                     routes to skills and
                                                     manages setup

  Mary -- Business        `bmad-agent-analyst`       Explores ideas,
  Analyst                                            researches, frames the
                                                     problem, creates briefs
                                                     and business cases

  John -- Product Manager `bmad-agent-pm`            Defines product
                                                     requirements, scope,
                                                     priorities, PRDs and
                                                     launch plans

  Sofia -- Product Owner  `bmad-agent-po`            Turns plans into
                                                     ordered
                                                     tickets/stories, checks
                                                     readiness, tracks work
                                                     and replans

  Sally -- UX Designer    `bmad-agent-ux-designer`   Designs user journeys,
                                                     screens, flows, visual
                                                     direction and UX
                                                     reviews

  Winston -- System       `bmad-agent-architect`     Makes technical
  Architect                                          decisions, designs
                                                     architecture, evaluates
                                                     trade-offs, plans
                                                     migrations and records
                                                     ADRs

  Amelia -- Developer     `bmad-agent-dev`           Implements approved
                                                     changes, explains code,
                                                     reviews diffs and
                                                     supports test workflows
  --------------------------------------------------------------------------

### Where is QA?

In the current core Method agent list, QA is not a seventh named
specialist like the six above. Testing and verification are supported by
skills/workflows such as code review, walkthrough and end-to-end test
generation. Optional modules, including Test Architect capabilities, can
add deeper test-specialist workflows.

Do not assume a Scrum Master, Technical Writer, or separate QA persona
exists in every current installation. Older tutorials and other modules
may use different lineups.

## 2. The four BMAD activities

  -----------------------------------------------------------------------
  Activity          Main question     Typical           Output
                                      participants      
  ----------------- ----------------- ----------------- -----------------
  Clarify           Why are we        Mary, sometimes   Clear intent,
                    building this?    John              problem, scope,
                                                        assumptions

  Plan              What should be    John, Sofia,      Requirements,
                    built, how, and   Sally when        UX/technical
                    in what order?    needed, Winston   decisions, ready
                                                        stories

  Build and verify  Does the          Amelia and        Reviewed, tested
                    implementation    verification      implementation
                    work?             skills; Sofia     
                                      tracks readiness  

  Learn and adjust  What did we learn Amelia            Epic review,
                    and what changes  retrospective     closure or
                    next?             workflow, Sofia   revised plan
  -----------------------------------------------------------------------

**This is adaptive, not a compulsory linear pipeline.** A small low-risk
code change may start at Build and Verify. An unclear business idea
starts at Clarify. A mid-flight scope change returns to Plan.

Ask the BMad Agent:

``` text
/bmad
What is the recommended next step for this project?
Inspect the current project artifacts and explain why.
Do not modify application code.
```

Depending on the coding tool, invoke the skill using `/bmad`, `$bmad`,
or the plain skill name.

## 3. Recommended sequence for a new Java application

For a new application with meaningful business and architecture
complexity, use this route. Skip steps that do not apply, but do not
skip decisions that materially affect the solution.

``` mermaid
flowchart TD
    A["Business idea / problem"] --> B["BMad Agent: recommend route"]
    B --> C["Mary: clarify problem and create brief"]
    C --> D["John: define PRD and requirements"]
    D --> E{"User experience needed?"}
    E -->|Yes| F["Sally: journeys, screens and UX decisions"]
    E -->|No| G["Winston: solution architecture"]
    F --> G
    G --> H["John: create epics and stories"]
    H --> I["Winston / Sofia: readiness and consistency review"]
    I --> J["Sofia: identify next ready story"]
    J --> K["Amelia: implement approved story"]
    K --> L["Verification: tests, review and walkthrough"]
    L --> M{"Accepted?"}
    M -->|No| K
    M -->|Yes| N["Sofia: update story status"]
    N --> O{"Epic complete?"}
    O -->|No| J
    O -->|Yes| P["Amelia: epic retrospective"]
    P --> Q["Sofia: validate and close or replan"]
```

### Sequence at a glance

  --------------------------------------------------------------------------
                  Order Agent / workflow  What it does      Human approval
                                                            gate
  --------------------- ----------------- ----------------- ----------------
                      0 BMad Agent        Inspect project   Confirm scope
                                          and recommend a   and route
                                          route             

                      1 Mary              Clarify idea,     Approve problem
                                          research and      and scope
                                          create brief if   
                                          useful            

                      2 John              Create/validate   Approve
                                          PRD or            requirements
                                          lightweight       
                                          specification     

                      3 Sally             Design UX,        Approve UX
                        (conditional)     journeys and      direction
                                          screens           

                      4 Winston           Create            Approve
                                          architecture and  architecture and
                                          technical         ADRs
                                          decisions         

                      5 John              Create epics and  Approve backlog
                                          stories from      
                                          requirements and  
                                          architecture      

                      6 Winston / Sofia   Check             Resolve gaps
                                          architecture and  before coding
                                          story readiness   

                      7 Sofia             Identify and      Approve story
                                          prepare the next  
                                          ready story       

                      8 Amelia            Implement that    Review code and
                                          story and its     test evidence
                                          tests             

                      9 Verification      Review code, run  Accept or
                        skills            tests,            request fixes
                                          walkthrough,      
                                          generate E2E      
                                          tests as needed   

                     10 Sofia             Track completion  Confirm story is
                                          and select next   done
                                          story             

                     11 Amelia            Review completed  Approve closure
                        retrospective +   epic and          or revised plan
                        Sofia             close/replan      
  --------------------------------------------------------------------------

For the exact next step, ask the installed BMad Agent to inspect the
project's current artifacts.

## 4. What each agent should produce

### 4.1 BMad Agent -- coordinator

**Skill:** `bmad`

Prompt:

``` text
I am the Java Solution Architect for this project.
Inspect the repository and all existing BMAD artifacts.
Tell me:
1. Which BMAD modules and agents are available?
2. Which planning/build activity are we in?
3. What artifacts are complete or missing?
4. What is the smallest sensible next workflow?
5. What decisions require my approval?
Do not edit code or planning artifacts yet.
```

**Architect responsibility:** Ensure the recommended route matches
project complexity, delivery risk and team constraints.

### 4.2 Mary -- Business Analyst

**Skill:** `bmad-agent-analyst`

Typical outputs: problem statement, stakeholders, user needs, project
brief, business case/PRFAQ when useful, assumptions and open questions.

Prompt:

``` text
Act as the business analyst for a new Order Management capability.
Help discover the business problem before proposing a technical solution.
Identify stakeholders, users, pain points, desired outcomes, business
rules, constraints, assumptions, risks and out-of-scope items.
Ask questions where information is missing. Produce a concise project
brief for review. Do not design the database or generate code.
```

**Exit gate:** Business problem, users, expected value and scope are
agreed.

### 4.3 John -- Product Manager

**Skill:** `bmad-agent-pm`

Typical outputs: PRD or lightweight specification, functional and
non-functional requirements, use cases, priorities and success measures.

Prompt:

``` text
Using the approved Order Management project brief, create requirements.
Include functional requirements with unique IDs, measurable NFRs,
user journeys, business rules, error scenarios, dependencies,
constraints, assumptions, acceptance criteria and out-of-scope items.
Mark unresolved business decisions clearly. Do not invent SLA,
compliance or performance targets. Recommend priorities and explain
trade-offs.
```

**Exit gate:** Requirements are testable, prioritized and approved.

### 4.4 Sally -- UX Designer (when applicable)

**Skill:** `bmad-agent-ux-designer`

Use Sally when the product includes user-facing screens, portals, mobile
experiences or meaningful interaction design. Skip for a backend-only
API unless interaction design is relevant.

Typical outputs: user journeys, information architecture,
screen/interaction flows, accessibility and usability considerations,
visual direction.

Prompt:

``` text
Design the user experience for the Order Management operations portal.
Cover search orders, view order details, create an order and handle
validation errors. Identify user roles, screen states, empty/loading/error
states, accessibility and responsive behavior. Align with approved
requirements and flag conflicts rather than silently changing scope.
```

**Exit gate:** UX decisions and flows are agreed and consistent with
requirements.

### 4.5 Winston -- System Architect

**Skill:** `bmad-agent-architect`

This is the key agent for the Java Solution Architect.

Typical outputs: system context and architecture views, module
boundaries, technology/build-vs-buy decisions, API/integration
contracts, data model, security/resilience/observability design,
deployment architecture, ADRs and migration plan.

Prompt:

``` text
Act as the system architect for the Order Management platform.

Constraints: Java 21+, Spring Boot, Maven, PostgreSQL, REST API,
Docker for local development.

Compare a modular monolith with microservices for this scope.
Recommend an approach and justify it against domain boundaries,
team ownership, deployment independence, operational complexity and cost.

Define:
1. System context and component architecture
2. Package/module boundaries
3. API contracts and error model
4. Domain model and database design
5. Transaction and data consistency approach
6. Security and identity integration
7. Resilience and failure handling
8. Logging, metrics, tracing and health checks
9. Deployment topology and configuration
10. Test strategy and quality attributes
11. Risks, trade-offs and ADRs

Use approved requirements. Separate facts from assumptions.
Do not implement code until I approve the architecture.
```

**Exit gate:** Architecture is coherent, constraints are addressed, key
decisions are recorded and risks are visible.

### 4.6 Sofia -- Product Owner

**Skill:** `bmad-agent-po`

Typical outputs: initiative/epic/story breakdown and ordering, story
readiness/validation, ticket consistency, next-story recommendation,
scope-change handling, epic validation and closure.

Prompt:

``` text
Review the approved requirements, UX decisions (if any), architecture
and ADRs. Create or validate a prioritized backlog of small stories.
For each story include business value, scope, dependencies, acceptance
criteria, API/data impact, test expectations and Definition of Done.
Identify stories that are not ready and explain what is missing.
Do not add scope unsupported by approved requirements.
```

**Exit gate:** The next story is small, understandable, testable and
consistent with approved artifacts.

### 4.7 Amelia -- Developer

**Skill:** `bmad-agent-dev`

Use Amelia to implement one approved story at a time.

Typical outputs: application code, unit/integration tests, build/test
results, implementation notes and changed-file summary.

Prompt:

``` text
Implement only the next approved Order Management story.

Before changing files:
1. Read the story, acceptance criteria, architecture and relevant ADRs.
2. Inspect existing code and conventions.
3. Identify impacted packages, API contracts, database objects and tests.
4. Report ambiguity or architecture conflicts and ask before proceeding.

Then implement the story using Java and Spring Boot.
Add appropriate unit and integration tests.
Run relevant Maven checks and report exact commands, results,
failures and files changed.
Do not silently alter approved architecture decisions.
```

**Exit gate:** Implementation meets acceptance criteria and has real
test/build evidence.

## 5. Verification: QA, testing and review

Do not assume every BMAD installation has a separate core QA agent. Use
verification skills available in your installed version and add a
dedicated Test Architect module if deeper test strategy is required.

  -----------------------------------------------------------------------
  Verification            What to check           Evidence
  ----------------------- ----------------------- -----------------------
  Developer tests         Unit tests, edge cases, Test report
                          validation              

  Integration tests       Spring context,         Integration test
                          database, external      results
                          adapters                

  Code review             Correctness,            Review findings
                          maintainability,        
                          security, architecture  
                          fit                     

  API verification        Status codes, schema,   API/contract tests
                          error contract,         
                          compatibility           

  E2E tests               Critical user journeys  E2E execution report

  Non-functional tests    Performance,            Measured test evidence
                          resilience, security    

  Operational readiness   Health, logs, metrics,  Operations checklist
                          traces, runbook         
  -----------------------------------------------------------------------

Review prompt:

``` text
Review this completed story against its acceptance criteria,
approved architecture and project coding standards.

Inspect correctness, Java/Spring conventions, transaction boundaries,
API compatibility, security, database performance, test quality,
observability and operational concerns.

Prioritize findings by severity. Reference files and methods.
Do not claim tests passed unless you execute them and inspect results.
Do not make broad refactors outside the story scope.
```

Consider dedicated test-specialist workflows for high-risk financial
flows, complex integrations, regulated systems, large regression suites,
or performance/reliability/security test planning.

## 6. Repeatable story development cycle

``` mermaid
flowchart TD
    A["Sofia: select next ready story"] --> B["Human: approve story and scope"]
    B --> C["Amelia: inspect artifacts and implement"]
    C --> D["Run unit and integration tests"]
    D --> E["Code review / QA verification"]
    E --> F{"Issues found?"}
    F -->|Yes| G["Amelia: fix findings"]
    G --> D
    F -->|No| H["Human: verify acceptance criteria"]
    H --> I["Sofia: mark story complete"]
    I --> J{"More stories in epic?"}
    J -->|Yes| A
    J -->|No| K["Epic retrospective"]
    K --> L["Sofia: validate closure or replan"]
```

### Story Definition of Ready

-   [ ] Business value is clear.
-   [ ] Acceptance criteria are testable.
-   [ ] Dependencies are identified.
-   [ ] API/data impact is understood.
-   [ ] Architecture decisions are available.
-   [ ] Security and observability concerns are considered.
-   [ ] Story is small enough to review.

### Story Definition of Done

-   [ ] Acceptance criteria satisfied.
-   [ ] Code follows project conventions and approved architecture.
-   [ ] Unit and relevant integration tests pass.
-   [ ] Review findings resolved or explicitly accepted.
-   [ ] Security and data handling reviewed.
-   [ ] API/database documentation updated where needed.
-   [ ] Build/test evidence recorded.
-   [ ] Human reviewer accepts the story.
-   [ ] Story status and implementation notes updated.

## 7. Example: Order Management API -- complete handoffs

Imagine the requirement is: "A customer can create an order and retrieve
it."

  -------------------------------------------------------------------------------------------
  Step                    Agent                   Handoff artifact / decision
  ----------------------- ----------------------- -------------------------------------------
  1                       Mary                    Brief: customers need a reliable way to
                                                  place and track orders

  2                       John                    Requirements: create order, retrieve order,
                                                  validation, errors

  3                       Sally (if UI exists)    Operations portal flow and order details
                                                  screens

  4                       Winston                 Modular monolith decision, Spring Boot
                                                  boundaries, PostgreSQL schema, REST
                                                  contract

  5                       John                    Epics: Order Creation, Order Retrieval,
                                                  Validation and Observability

  6                       Sofia                   Story 1: create order, acceptance criteria
                                                  and test cases

  7                       Amelia                  Controller/application/domain/persistence
                                                  implementation and tests

  8                       Verification skills     Review, tests, API contract checks and
                                                  findings

  9                       Sofia                   Story accepted and marked complete

  10                      Repeat                  Retrieve-order story, then remaining
                                                  stories

  11                      Amelia + Sofia          Epic retrospective, close or replan
  -------------------------------------------------------------------------------------------

**Architecture guidance:** Start with a modular monolith unless
independent deployment, scaling, ownership or domain boundaries justify
service separation.

**Data consistency:** For one service writing to one relational
database, use a database transaction for the order and its items. If the
service later publishes events to a broker, evaluate the transactional
outbox pattern. Use Saga when a business transaction spans independently
owned services and needs coordinated compensation or recovery.

## 8. Brownfield sequence for an existing Java application

Do not start by asking agents to rewrite the repository. Begin with
discovery and impact assessment.

1.  **BMad Agent:** Inspect artifacts and recommend a brownfield route.
2.  **Mary:** Document business context and pain points, if unclear.
3.  **Winston:** Audit modules, dependencies, architecture,
    integrations, security and migration constraints.
4.  **John:** Define modernization goals, scope, priorities and success
    measures.
5.  **Sofia:** Break modernization into incremental, dependency-aware
    stories.
6.  **Amelia:** Implement one bounded migration story at a time.
7.  **Verification:** Run regression, integration, compatibility,
    security and performance checks as appropriate.
8.  **Retrospective / Sofia:** Capture learning and update the roadmap.

Brownfield prompt:

``` text
Inspect this existing Java repository without modifying files.

Report verified facts separately from assumptions:
- Java and Spring versions
- Build system and dependency inventory
- Modules, entry points and package boundaries
- Databases, messaging and external integrations
- Configuration and secrets handling
- Test structure and current build status
- Architecture risks and modernization constraints

Recommend a phased modernization roadmap with dependencies,
risks, validation evidence and rollback considerations.
Do not upgrade dependencies or rewrite code yet.
```

## 9. Practical rules for a Java Solution Architect

1.  **You own architecture decisions.** The architect agent proposes;
    you approve.
2.  **Keep one source of truth.** Agents must use current approved
    requirements, architecture, ADRs and stories.
3.  **Use focused conversations** for substantial workflows when context
    becomes too large; point new sessions to project artifacts.
4.  **Do not silently change scope.** Route requirement changes through
    planning and story updates.
5.  **Implement in small increments.** Prefer a working, tested use case
    over a large unverified code dump.
6.  **Require evidence.** Inspect actual test/build results.
7.  **Review security and operations early.**
8.  **Use the smallest appropriate route.** A one-line fix does not need
    a full PRD and architecture cycle.
9.  **Keep humans in control** of merges, production access, secrets,
    infrastructure changes and releases.
10. **Ask `/bmad` what is next** when unsure.

## 10. Reusable prompt to run the agent sequence

``` text
I am the Java Solution Architect for this project.

Use the installed BMAD Method agents and workflows. First inspect
the repository and tell me which BMAD version/modules are installed.

Guide me through the appropriate sequence:
1. Business clarification (Mary), if needed
2. Product requirements (John)
3. UX design (Sally), only if needed
4. Architecture and ADRs (Winston)
5. Epics and stories (John)
6. Story validation and sequencing (Sofia)
7. Implementation (Amelia)
8. Verification using available review and test workflows
9. Epic retrospective and closure/replanning

At every handoff:
- State the input artifacts.
- State the expected output.
- Identify unresolved decisions.
- Check consistency with approved artifacts.
- Stop for my approval at material business and architecture gates.

Do not assume every step is mandatory. Recommend the smallest
workflow appropriate to project complexity and risk.
Do not generate application code before required planning and
architecture decisions are approved.
Implement one approved story at a time and report actual test evidence.
```

## 11. Official documentation

-   [How BMad Works](https://docs.bmad-method.org/start/how-bmad-works/)
    -- four activities, adaptive routes and role responsibilities.
-   [Skills and
    Agents](https://docs.bmad-method.org/reference/skills-and-agents/)
    -- current core agent and Method agent IDs.
-   [BMAD Method GitHub
    repository](https://github.com/bmad-code-org/BMAD-METHOD) -- source,
    releases and module information.

## Final takeaway

**Mary clarifies the problem → John defines what to build → Sally
designs UX when needed → Winston decides how to build it → John and
Sofia make the work actionable → Amelia implements → verification proves
it works → Sofia and the team close or replan.**

Use the BMad Agent to select the correct route for the project you
actually have. BMAD is adaptive: follow the sequence when it adds value,
and skip roles/workflows that are not relevant.
