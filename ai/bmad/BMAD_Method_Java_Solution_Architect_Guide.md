# BMAD Method for Java Solution Architects

## A practical guide to AI-assisted architecture and Spring Boot delivery

**Audience:** Java Solution Architects, Technical Leads, Engineering
Managers\
**Example stack:** Java 21+, Spring Boot 3.x, Maven, PostgreSQL, Docker,
REST\
**AI coding tools:** Claude Code, Codex, Cursor, or another tool
supported by the current BMAD installer

> **Version note (December 2026):** BMAD evolves. This guide follows the
> current BMAD documentation and installer approach (`npx bmad-method`
> and the `bmad` setup agent). Older tutorials may describe BMAD v4/v6
> commands, agent names, folders, or workflows. Do not mix instructions
> from different major versions. Check the official documentation before
> installing or upgrading.

------------------------------------------------------------------------

## 1. What is BMAD?

BMAD (Breakthrough Method for Agile AI-Driven Development) is a
structured way to collaborate with AI agents across the software
delivery lifecycle. Instead of asking an AI assistant to immediately
generate code from a vague request, you work through explicit product,
requirements, architecture, implementation, and validation decisions.

BMAD provides specialist guidance and workflows. The human team remains
accountable for requirements, architecture choices, security, code
review, testing, and release decisions.

### Why a Java Solution Architect should use it

  -----------------------------------------------------------------------
  Architect responsibility            How BMAD can help
  ----------------------------------- -----------------------------------
  Understand business needs           Turn an idea into a brief,
                                      requirements, scope, and acceptance
                                      criteria

  Define system boundaries            Identify actors, capabilities,
                                      services, integrations, and
                                      ownership

  Design architecture                 Produce architecture options,
                                      diagrams, constraints, and decision
                                      records

  Define quality attributes           Make availability, performance,
                                      security, scalability, and
                                      operability measurable

  Guide implementation                Break architecture into epics,
                                      stories, and small implementation
                                      increments

  Review quality                      Check code and tests against
                                      requirements and architectural
                                      decisions

  Keep context consistent             Carry approved decisions and
                                      project artifacts into later work
  -----------------------------------------------------------------------

BMAD is not an architecture replacement, an autonomous delivery
guarantee, or a substitute for engineering governance. Treat its outputs
as proposals that require review.

------------------------------------------------------------------------

## 2. The BMAD way of working

At a high level, use a loop like this:

1.  **Understand** -- clarify the business problem, users, scope, and
    constraints.
2.  **Plan** -- define functional and non-functional requirements.
3.  **Design** -- decide boundaries, data, integrations, deployment, and
    quality attributes.
4.  **Break down** -- create epics and implementable stories with
    acceptance criteria.
5.  **Build** -- implement one approved story at a time.
6.  **Verify** -- run tests, review code, validate non-functional
    requirements, and update documentation.
7.  **Learn** -- incorporate feedback and revise the plan when
    assumptions change.

The current BMAD installer and agent help select the right workflows for
the project. The depth of planning should match the risk and complexity:
a small bug fix does not need the same documentation as a regulated,
multi-service platform.

### Choose an appropriate level of planning

  -----------------------------------------------------------------------
  Work type                           Suggested approach
  ----------------------------------- -----------------------------------
  Small defect or isolated change     A focused build workflow with clear
                                      acceptance criteria

  Small feature with known design     Lightweight specification, then
                                      build and verify

  New application or significant      Full requirements and architecture
  product capability                  planning before implementation

  Enterprise platform, sensitive      Deeper architecture, security,
  data, complex integrations          testing, operations, and governance
                                      reviews
  -----------------------------------------------------------------------

Ask BMAD to recommend the workflow for the actual change. Do not force
every task through a heavyweight process.

------------------------------------------------------------------------

## 3. Typical specialist responsibilities

Exact agent names and workflow availability depend on the installed BMAD
version and modules. Think in terms of these responsibilities rather
than assuming every installation has identical commands.

  -----------------------------------------------------------------------
  Responsibility          Expected contribution   Architect review focus
  ----------------------- ----------------------- -----------------------
  Analyst                 Problem framing,        Is the problem real and
                          discovery, research,    the scope bounded?
                          project brief           

  Product Manager         PRD, requirements,      Are requirements
                          priorities, success     testable and valuable?
                          measures                

  UX specialist           User journeys and       Are usability and
                          interaction             accessibility
                          requirements, when      considered?
                          needed                  

  Architect               Architecture proposal,  Is it secure, operable,
                          interfaces, data,       scalable, and
                          deployment, decisions   maintainable?

  Product Owner /         Requirement and story   Do stories trace back
  reviewer                consistency             to approved
                                                  requirements?

  Scrum / story planner   Break work into         Are stories small and
                          sequenced stories       independently
                                                  verifiable?

  Developer               Code and tests for an   Does implementation
                          approved story          follow the
                                                  architecture?

  QA / test specialist    Test strategy, risk     Is evidence sufficient
                          analysis, verification  for release?
  -----------------------------------------------------------------------

The names above describe roles, not a promise that all are separate
agents in every release.

------------------------------------------------------------------------

## 4. Install BMAD in a Java project

### Prerequisites

-   Git
-   Node.js 22 or later and npm
-   `uv` (used by BMAD setup/helper tooling)
-   A supported AI coding tool, such as Claude Code, Codex, or Cursor
-   A Java development environment (JDK 21+ for this example)
-   Maven or Gradle

Verify the local tools:

``` bash
node --version
npm --version
git --version
uv --version
java --version
mvn --version
```

### Start a sample Spring Boot project

Create or open a Git repository. For example:

``` bash
mkdir order-platform
cd order-platform
git init
```

Create a Spring Boot project using Spring Initializr or your
organization's approved project generator. Select Java 21, Maven, and
dependencies such as:

-   Spring Web
-   Spring Data JPA
-   Validation
-   PostgreSQL Driver
-   Spring Boot Actuator
-   Spring Boot Test

A sensible initial structure is:

``` text
order-platform/
├── pom.xml
├── src/
│   ├── main/
│   │   ├── java/com/example/orders/
│   │   └── resources/
│   └── test/
├── docs/
└── README.md
```

### Install the current BMAD modules

From the repository root, run the official interactive installer:

``` bash
npx bmad-method
```

Choose the software delivery module(s) and your AI coding tool in the
installer. The installer resolves required module dependencies. Follow
the prompts rather than copying an old installation command from a
different BMAD version.

Then open the repository in your chosen AI coding tool and run the BMAD
setup flow as directed by the installed `bmad` agent. In current
documentation, the setup entry point is commonly exposed as:

``` text
bmad setup
```

Ask the `bmad` agent for help or the recommended next workflow if the
command differs in your installed environment.

### Verify the installation

Ask the BMAD agent to:

``` text
Check the BMAD installation and project setup.
Show me the installed modules, available software-delivery workflows,
and the recommended first workflow for this existing Java repository.
Do not modify application code yet.
```

**Important:** Keep BMAD configuration and generated project artifacts
under version control when appropriate, but review generated files and
secrets before committing. Never commit API keys, access tokens,
credentials, or production data.

Official setup guide: https://docs.bmad-method.org/start/install-bmad/

------------------------------------------------------------------------

## 5. Sample project: Order Management REST API

We will use a deliberately small but realistic Java service as a
learning exercise.

### Business problem

A retailer needs an API to create and retrieve customer orders. An order
contains one or more items. The service stores orders in PostgreSQL and
exposes REST endpoints for an upstream application.

### Initial scope

**In scope**

-   Create an order.
-   Retrieve an order by ID.
-   List orders with pagination.
-   Validate customer and item details.
-   Calculate the order total on the server.
-   Persist order and order-item data.
-   Return consistent API errors.
-   Add unit and integration tests.
-   Expose health information.

**Out of scope for the first iteration**

-   Payment processing.
-   Inventory reservation.
-   Shipment orchestration.
-   Returns and refunds.
-   Multi-region active-active deployment.

These exclusions prevent the first exercise from expanding into a
complete commerce platform.

### Initial functional requirements

  -----------------------------------------------------------------------
  ID                      Requirement             Acceptance example
  ----------------------- ----------------------- -----------------------
  FR-01                   Create an order         Valid request returns
                                                  `201 Created` and an
                                                  order ID

  FR-02                   Validate order items    Empty items or invalid
                                                  quantities return
                                                  `400 Bad Request`

  FR-03                   Calculate total         Server calculates total
                                                  from item price and
                                                  quantity

  FR-04                   Retrieve order          Existing ID returns
                                                  order details; unknown
                                                  ID returns `404`

  FR-05                   List orders             Results support
                                                  pagination and stable
                                                  ordering
  -----------------------------------------------------------------------

### Initial non-functional requirements

These are example targets for discussion, not universal defaults.
Confirm them with product and operations teams.

  -----------------------------------------------------------------------
  Area                                Example target / decision
  ----------------------------------- -----------------------------------
  Performance                         Agree a p95 latency target under a
                                      defined load

  Availability                        Define service SLO and dependency
                                      failure behavior

  Security                            Validate input; authenticate and
                                      authorize callers; protect secrets

  Resilience                          Set connection and request
                                      timeouts; define retry boundaries

  Observability                       Structured logs, metrics, traces,
                                      correlation IDs

  Data integrity                      Transactional persistence and
                                      database constraints

  Maintainability                     Automated tests, clear module
                                      boundaries, documented API
  -----------------------------------------------------------------------

------------------------------------------------------------------------

## 6. Start BMAD: prompts to use

Use these prompts as conversation starters with the installed BMAD
agent. The agent may guide you to a specific workflow or ask clarifying
questions. Answer those questions rather than skipping them.

### Step 1 --- Initialize and understand the project

``` text
I am a Java Solution Architect. I want to build an Order Management
REST API using Java 21, Spring Boot, Maven and PostgreSQL.

This is a learning project, but I want production-quality engineering
practices. Inspect the repository and recommend the appropriate BMAD
workflow and planning depth.

First clarify the business goals, users, assumptions, constraints,
scope and out-of-scope items. Do not generate application code yet.
```

**Architect checkpoint:** Confirm the business objective, scope, actors,
assumptions, and success measures before proceeding.

### Step 2 --- Create requirements

``` text
Help me define the requirements for the Order Management API.

Include:
- Actors and primary user journeys
- Functional requirements with unique IDs
- Non-functional requirements with measurable targets or open questions
- API capabilities and error scenarios
- Data retention and privacy questions
- Dependencies and external integrations
- Acceptance criteria
- Explicit assumptions, constraints and out-of-scope items

Flag every requirement that needs a business decision.
Do not invent compliance obligations or performance targets.
```

**Architect checkpoint:** Ensure requirements are testable. Replace
vague phrases such as "fast" and "highly available" with agreed
measurements.

### Step 3 --- Design the solution architecture

``` text
Act as the solution architect for this Order Management API.

Propose a maintainable Spring Boot architecture using Java 21,
Spring Data JPA and PostgreSQL.

Cover:
1. System context and external actors
2. Container/component responsibilities
3. Package and module boundaries
4. REST API contracts and error model
5. Domain model and database schema
6. Transaction boundaries and consistency
7. Validation and exception handling
8. Authentication and authorization approach
9. Logging, metrics, tracing and health checks
10. Deployment view and configuration/secrets management
11. Testing strategy
12. Key risks, trade-offs and architecture decision records

Compare a modular monolith with a microservices approach.
Recommend one for this scope and explain why.
Do not create code until I approve the architecture.
```

**Architect checkpoint:** For this small scope, a modular monolith is a
reasonable starting hypothesis. Require the design to justify any
microservice split using independent scaling, ownership, deployment, or
domain-boundary needs.

### Step 4 --- Create an architecture decision record (ADR)

``` text
Create an ADR for the decision to start with a modular monolith
rather than microservices.

Include:
- Context
- Decision drivers
- Options considered
- Decision
- Positive and negative consequences
- Conditions that would cause us to revisit the decision
```

Example decision topics:

-   Modular monolith vs microservices
-   JPA vs JDBC
-   Synchronous REST vs asynchronous messaging
-   Database-generated ID vs UUID
-   Flyway vs Liquibase
-   Outbox pattern vs direct event publication (if events are
    introduced)

### Step 5 --- Break the work into epics and stories

``` text
Using the approved requirements and architecture, create a delivery
backlog for the first release.

Group work into epics and small implementation stories.
Each story must include:
- User/business value
- Scope and dependencies
- Acceptance criteria
- API or data contract changes
- Unit, integration and negative test expectations
- Security and observability considerations
- Definition of Done

Keep stories small enough to implement and review independently.
Identify the recommended implementation order.
```

### Step 6 --- Implement one story at a time

``` text
Take the next approved story only.

Before coding:
- Read the approved requirements and architecture artifacts.
- Summarize the story and acceptance criteria.
- Identify impacted packages, APIs, database objects and tests.
- List any ambiguity or architecture conflict and ask me first.

Then implement the story in Spring Boot.
Follow existing project conventions.
Add or update unit and integration tests.
Run the relevant Maven checks and report exact results.
Do not silently change approved architecture decisions.
```

### Step 7 --- Review and verify

``` text
Review the implementation against the approved story and architecture.

Check:
- Correctness and acceptance criteria
- Java and Spring Boot conventions
- API validation and error responses
- Transaction handling and data integrity
- Security and sensitive-data handling
- Performance risks and database access patterns
- Test coverage and meaningful negative tests
- Logs, metrics, traces and health checks
- Maintainability and accidental complexity

List findings by severity with file references.
Do not claim tests passed unless they were actually executed.
```

------------------------------------------------------------------------

## 7. Example target architecture

For the first release, use a modular monolith. Keep business logic
independent of HTTP and persistence concerns.

``` mermaid
flowchart TB
    Client[Web / Mobile / Upstream Client]
    API[Spring Boot REST API]
    App[Application Services]
    Domain[Order Domain Model]
    Repo[Repository Interfaces]
    Adapter[JPA Repository Adapter]
    DB[(PostgreSQL)]

    Client --> API
    API --> App
    App --> Domain
    App --> Repo
    Repo --> Adapter
    Adapter --> DB
```

### Suggested package structure

``` text
com.example.orders
├── OrderApplication.java
├── order
│   ├── api
│   │   ├── OrderController.java
│   │   ├── CreateOrderRequest.java
│   │   └── OrderResponse.java
│   ├── application
│   │   ├── CreateOrderService.java
│   │   └── GetOrderService.java
│   ├── domain
│   │   ├── Order.java
│   │   ├── OrderItem.java
│   │   └── OrderRepository.java
│   └── infrastructure
│       └── persistence
│           ├── JpaOrderRepository.java
│           └── SpringDataOrderRepository.java
└── shared
    └── error
        ├── ApiExceptionHandler.java
        └── ErrorResponse.java
```

This is one possible structure, not a mandatory framework. Keep the
design proportionate to the application.

### Example API contract

`POST /api/v1/orders`

Request:

``` json
{
  "customerId": "CUST-1001",
  "items": [
    {
      "productId": "PROD-101",
      "quantity": 2,
      "unitPrice": 1250.00
    }
  ]
}
```

Example success response (`201 Created`):

``` json
{
  "orderId": "ORD-10001",
  "customerId": "CUST-1001",
  "status": "CREATED",
  "totalAmount": 2500.00,
  "currency": "INR"
}
```

**Important design note:** In a real commerce system, do not blindly
trust a client-supplied unit price. Resolve prices from an authoritative
pricing/catalog service or a trusted server-side snapshot. The request
above keeps the first exercise simple; revise the contract before
production use.

### Example domain rules

-   An order must contain at least one item.
-   Quantity must be greater than zero.
-   Monetary values use `BigDecimal`, never `double`.
-   The server calculates the order total.
-   An order's initial status is `CREATED`.
-   An order must not be persisted if validation fails.

------------------------------------------------------------------------

## 8. Java implementation example

The following is a small illustrative starting point. Ask BMAD to
generate the complete implementation, tests, persistence mapping, and
error handling after the architecture is approved.

### Request DTO

``` java
package com.example.orders.order.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

public record CreateOrderRequest(
        @NotBlank String customerId,
        @NotEmpty List<@Valid ItemRequest> items
) {
    public record ItemRequest(
            @NotBlank String productId,
            @Positive int quantity,
            @Positive BigDecimal unitPrice
    ) {}
}
```

### Application service (illustrative)

``` java
package com.example.orders.order.application;

import com.example.orders.order.api.CreateOrderRequest;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

@Service
public class OrderPricingService {

    public BigDecimal calculateTotal(CreateOrderRequest request) {
        return request.items().stream()
                .map(item -> item.unitPrice()
                        .multiply(BigDecimal.valueOf(item.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
```

This example demonstrates calculation only. A production implementation
should obtain trusted prices server-side and place order creation,
persistence, and total calculation behind an appropriate
application/domain boundary.

### Architect's implementation checklist

-   [ ] Controller only handles HTTP concerns.
-   [ ] Application service coordinates the use case.
-   [ ] Domain rules are not buried in controllers.
-   [ ] Monetary values use `BigDecimal` with an explicit
    currency/rounding policy.
-   [ ] Database writes are transactional.
-   [ ] DTOs are not used as JPA entities.
-   [ ] API errors use a consistent response format.
-   [ ] Tests cover valid, invalid, boundary, and failure scenarios.
-   [ ] Database schema changes are versioned.
-   [ ] Secrets are externalized and never committed.

------------------------------------------------------------------------

## 9. Quality gates for a Java Solution Architect

Do not accept "the AI generated the code" as evidence of quality.

  -----------------------------------------------------------------------
  Gate                                Evidence to request
  ----------------------------------- -----------------------------------
  Requirements                        Approved requirements and
                                      acceptance criteria

  Architecture                        Context/container/component views
                                      and ADRs

  API                                 OpenAPI contract and compatibility
                                      considerations

  Code                                Readable implementation, review
                                      findings resolved

  Unit tests                          Business rules and edge cases
                                      tested

  Integration tests                   Database and framework integration
                                      verified

  Security                            Authentication, authorization,
                                      validation, secret handling
                                      reviewed

  Performance                         Workload assumptions and measured
                                      test results

  Operations                          Health checks, logs, metrics,
                                      traces, alerting and runbook

  Delivery                            Reproducible build, deployment
                                      configuration, rollback approach
  -----------------------------------------------------------------------

Useful Maven commands:

``` bash
# Compile and run tests
./mvnw clean verify

# Package the application
./mvnw clean package

# Run locally
./mvnw spring-boot:run
```

On Windows, use `mvnw.cmd` instead of `./mvnw`.

Use the actual wrapper and project configuration. Add tools such as
Testcontainers, ArchUnit, Checkstyle, SpotBugs, OWASP dependency
scanning, and contract testing where they add value.

------------------------------------------------------------------------

## 10. Brownfield modernization: applying BMAD to an existing Java system

BMAD can also help with legacy modernization. Do not start by asking it
to rewrite the whole repository.

A safer sequence:

1.  Inventory modules, Java versions, frameworks, dependencies, build
    plugins, and runtime assumptions.
2.  Map critical business flows and external integrations.
3.  Identify architecture constraints, cyclic dependencies, and
    high-risk components.
4.  Establish baseline tests and build reproducibility.
5.  Define a target state and incremental migration strategy.
6.  Create small migration stories with measurable exit criteria.
7.  Modernize one bounded area at a time.
8.  Run regression, compatibility, performance, and security checks.
9.  Record decisions and update the architecture documentation.

### Brownfield prompt

``` text
This is an existing Java application. Act as a modernization
architecture team.

First inspect the repository without changing files.
Report:
- Java and framework versions
- Build system and dependency inventory
- Application modules and entry points
- External integrations and data stores
- Test coverage and build status
- Potential security and dependency risks
- Architecture hotspots and migration constraints

Separate verified findings from assumptions.
Then propose an incremental modernization roadmap.
Do not upgrade dependencies or rewrite code until I approve the plan.
```

------------------------------------------------------------------------

## 11. Common mistakes to avoid

1.  **Starting with code:** clarify the problem and acceptance criteria
    first.
2.  **Over-planning small changes:** use a lightweight workflow when
    risk is low.
3.  **Treating AI output as fact:** verify dependencies, APIs, version
    compatibility, and generated code.
4.  **Allowing architecture drift:** keep approved ADRs and requirements
    available during implementation.
5.  **Building microservices by default:** start with clear domain
    boundaries; split only when justified.
6.  **Ignoring security and operations:** include them in requirements
    and story acceptance criteria.
7.  **Implementing too many stories at once:** work in small increments
    with review and test evidence.
8.  **Using stale tutorials:** check the installed BMAD version and
    current official docs.
9.  **Accepting unverified test claims:** inspect command output and CI
    evidence.
10. **Giving an agent unrestricted production access:** use least
    privilege and human approval for sensitive actions.

------------------------------------------------------------------------

## 12. A practical 5-session learning plan

  -----------------------------------------------------------------------
  Session                 Focus                   Deliverable
  ----------------------- ----------------------- -----------------------
  1                       Install BMAD,           Project brief and scope
                          initialize the Java     
                          repository, discover    
                          requirements            

  2                       Define functional and   Reviewed
                          non-functional          PRD/requirements
                          requirements            

  3                       Design architecture,    Architecture pack
                          data model, API, and    
                          ADRs                    

  4                       Create stories and      Working create-order
                          implement the first     API and tests
                          vertical slice          

  5                       Review quality,         Verification report and
                          security,               next-sprint backlog
                          observability, and      
                          deployment              
  -----------------------------------------------------------------------

At the end, you should be able to explain not only how the code was
produced, but why the architecture was selected and what evidence
supports its quality.

------------------------------------------------------------------------

## 13. Reusable master prompt

Use this when starting a new Java architecture exercise:

``` text
You are my BMAD-assisted software architecture and delivery partner.

My role: Java Solution Architect.
Preferred stack: Java 21+, Spring Boot, Maven or Gradle,
PostgreSQL, Docker, REST APIs.
Engineering priorities: maintainability, security, scalability,
resilience, observability, testability, and cost awareness.

Working rules:
1. First understand the business problem and ask clarifying questions.
2. Separate facts, assumptions, constraints, and open decisions.
3. Recommend planning depth based on project complexity and risk.
4. Do not generate application code before requirements and architecture
   are reviewed and approved.
5. Present architecture options and trade-offs, not just one answer.
6. Create ADRs for significant decisions.
7. Break implementation into small, testable stories.
8. Implement only the approved story in each iteration.
9. Add tests and run the relevant build/test commands.
10. Never claim a test, scan, or deployment succeeded without evidence.
11. Flag security, privacy, data consistency, and operational risks.
12. Keep documentation aligned with the implementation.

For each stage, show:
- Inputs
- Decisions required from me
- Proposed output/artifacts
- Risks and open questions
- Exit criteria

Start by asking me for the business problem and repository context.
```

------------------------------------------------------------------------

## 14. Official references

-   [BMAD Method -- official
    repository](https://github.com/bmad-code-org/BMAD-METHOD)
-   [BMAD documentation](https://docs.bmad-method.org/)
-   [Installation
    guide](https://docs.bmad-method.org/start/install-bmad/)
-   [Spring Boot
    documentation](https://docs.spring.io/spring-boot/index.html)
-   [Spring Initializr](https://start.spring.io/)
-   [OpenAPI specification](https://spec.openapis.org/oas/latest.html)
-   [Testcontainers for Java](https://java.testcontainers.org/)

**Final architect principle:** BMAD should make reasoning, decisions,
and delivery artifacts more explicit. The solution architect still owns
the quality of the decisions and the evidence that the delivered system
meets its requirements.
