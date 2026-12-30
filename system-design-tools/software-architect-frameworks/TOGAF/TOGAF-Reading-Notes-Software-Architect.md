# Reading Notes for Software Architect: TOGAF

## What is TOGAF?

TOGAF (The Open Group Architecture Framework) is not a software design pattern. It is an **enterprise architecture framework**: a method for aligning business goals, data, applications, and technology, and for governing how that alignment changes over time.

For a software architect, its value is mostly in Phases A to D and in the governance language it gives you with business and enterprise architects.

**One idea to remember:** Architecture = **Baseline (as-is) -> Target (to-be) -> Gap -> Roadmap**, repeated in cycles.

Every phase asks: Where are we? Where do we need to be? What is the gap?

---

## 1. The Core: ADM

The Architecture Development Method (ADM) is the core of TOGAF: a cycle that takes an architecture from first request to governed change. It has a Preliminary phase, then A to H, with Requirements Management at the centre.

| Phase | Question it answers | Software architect's main output |
| --- | --- | --- |
| Preliminary | How will we do architecture here? | Principles, e.g. API-first, buy before build, data ownership |
| A: Architecture Vision | Why change, for whom, how far? | Scope, stakeholders, high-level target, Statement of Architecture Work |
| B: Business Architecture | What business capabilities change? | Capability map, process and value-stream impact |
| C: Information Systems | What data and applications? | Data architecture + application architecture, integration map |
| D: Technology Architecture | On what platform? | Cloud, runtime, security, observability, standards |
| E: Opportunities and Solutions | What projects get us there? | Work packages, build vs buy vs reuse, transition states |
| F: Migration Planning | In what order, at what cost/risk? | Roadmap, dependencies, sequencing |
| G: Implementation Governance | Is delivery following the architecture? | Architecture contract, compliance reviews, dispensations |
| H: Change Management | Has the world changed enough to redo this? | Change requests, trigger for a new cycle |
| Requirements Management | What must stay true throughout? | Traced requirements, constraints, decisions |

**Memory hook:** E = What projects, F = What order, G = Did they follow it, H = Has the world changed?

## 2. Four Architecture Domains

Memorize **BDAT**: **B**usiness, **D**ata, **A**pplication, **T**echnology.

Interview trap: Data and Application are both inside Phase C, Technology is Phase D.

## 3. Key Artifacts

- **Architecture Principles:** Name, Statement, Rationale, Implications
- **Architecture Definition Document (ADD):** Baseline, target, and gap for B, C, D
- **Architecture Requirements Specification:** Functional and non-functional requirements
- **Architecture Roadmap:** Work packages over time
- **Architecture Repository:** Principles, models, standards, decisions
- **Architecture Contract:** Agreement between architecture and delivery teams in Phase G

## 4. Key Concepts

- **Stakeholder and concern:** Architecture is judged by stakeholder concerns
- **View and viewpoint:** Viewpoint = recipe, View = diagram for a specific audience
- **Building blocks:** ABB = logical capability, SBB = actual product/service
- **Gap analysis:** Added / Changed / Removed between baseline and target
- **Transition architecture:** Safe intermediate states, e.g. strangler fig
- **Governance vs compliance:** Governance sets rules, compliance checks projects
- **Dispensation:** Approved, time-boxed exception. Without expiry, it becomes permanent architecture

## 5. How to Use TOGAF as a Software Architect

1. Write 5 to 7 principles before choosing technology
2. Draw baseline and target for application and data, with gaps marked
3. Record decisions as ADRs and trace them to requirements
4. Put migration in transition states with exit criteria
5. Review delivery against principles: architecture review, fitness functions, automated checks

TOGAF describes method and deliverables, ArchiMate is a modelling language. Many teams pair TOGAF thinking with C4 diagrams and ADRs.

**Limits:** Heavy if applied literally, weak on detailed software design, silent on code-level patterns. It teaches how to justify, sequence, and govern choices at enterprise scale.

---

## 6. One-Page Cheat Sheet

**TOGAF in one line:** Baseline -> Target -> Gap -> Roadmap -> Govern -> Repeat

| Phase | Keyword | Output |
| --- | --- | --- |
| Preliminary | Principles | Architecture Principles |
| A Vision | Why + scope | Architecture Vision, Statement of Architecture Work |
| B Business | Capabilities | Capability map, gap analysis |
| C Data + App | Systems | Data model, application/integration map |
| D Technology | Platform | Technology standards, deployment view |
| E Opportunities | Projects | Work packages, transition states |
| F Migration | Roadmap | Sequenced roadmap, cost/risk |
| G Governance | Compliance | Architecture Contract, reviews |
| H Change | Trigger | Change request, new cycle |
| Centre | Requirements | Requirements traceability |

**Principle format:** Name | Statement | Rationale | Implications

---

## 7. Case Study 1: E-commerce Platform (A to H)

**Scenario:** Monolithic web store, orders fail during sale peaks, inventory in stores and online never matches.

### Preliminary: Principles
- API-first: versioned APIs, no direct DB access between teams
- Single source of truth for inventory: one inventory service owns stock
- Buy commodity, build differentiator: buy payments/search, build pricing/loyalty

### Phase A: Architecture Vision
- Stakeholders: Customers, Operations, Finance, Engineering
- Scope: Online store + inventory + order management. Out: POS, warehouse automation
- Vision: Event-driven platform, scales for peaks, real-time stock
- Success: Checkout p95 < 2s at 5x traffic, oversell < 0.1%

### Phase B: Business Architecture
Capabilities: Browse -> Cart -> Checkout -> Payment -> Fulfilment -> Returns, supported by Inventory, Pricing, Customer, Notification.
Gap: Inventory not a distinct capability, returns manual, pricing hardcoded.

### Phase C: Data + Application
- Services: Catalog, Cart, Order, Inventory, Pricing, Customer
- Bought: Payment provider, Search
- Integration: APIs for checkout, events `OrderPlaced`, `StockReserved`, `StockReleased`
- Data: Each service owns its data. Inventory owns stock, Order owns order state, Catalog is read projection
- Gap: Add inventory service/event bus/gateway, Change to reserve-then-confirm, Remove batch stock sync

### Phase D: Technology
- Containers on Kubernetes, autoscaling
- PostgreSQL per service, Redis cart/session, search index
- Kafka, outbox pattern
- OAuth2/OIDC, tracing, feature flags, contract tests
- REST/OpenAPI externally, schema registry for events

### Phase E: Opportunities and Solutions
Work packages: WP1 Inventory, WP2 Event backbone, WP3 Gateway/BFF, WP4 Order, WP5 Payment (buy), WP6 Catalog/Search, WP7 Cart/Pricing, WP8 Monolith decommission.

Build differentiators (Inventory, Order, Pricing), Buy commodity (Payments, Search, Notification), Reuse identity/observability/CI-CD.

Transitions:
1. Stabilize stock: monolith calls Inventory API. Exit: oversell < 0.5%
2. Stabilize checkout: Order + payment extracted. Exit: checkout p95 < 2s at 5x load
3. Target: Catalog/Cart/Pricing extracted, monolith retired

Each transition independently valuable and reversible.

### Phase F: Migration Planning
Sequence by dependency + value: enablers thin first, then Inventory, then Order+Payment, then Catalog/Cart.
Roadmap: Q1 Gateway/events/Inventory MVP, Q2 Inventory rollout/Order/payment, Q3 Catalog/Cart/Pricing, Q4 decommission.
Risks: dual-running cost, product data quality, open orders, eventual consistency for support.

### Phase G: Implementation Governance
Architecture Contract: no cross-service DB access, publish domain events, reserve-then-confirm, versioned APIs.
Gates: design, build (fitness functions in CI), go-live (load test, dashboards, rollback).
Dispensation example: direct Inventory DB read for 6 weeks, read-only replica, expiry ticket.

### Phase H: Change Management
- Simplification: replace Redis cart, update ADD
- Incremental: add BNPL, update C/D
- Re-architecting: marketplace model, new ADM cycle from A
Benefits check against Phase A metrics.

---

## 8. Interview Q&A: E-commerce

1. **Why TOGAF, not just microservices?** Microservices is C/D. TOGAF adds vision, capability, migration, governance.
2. **Architecture Vision?** Real-time stock, p95 <2s at 5x, oversell <0.1%, scope in/out explicit.
3. **One principle?** Single source of truth for inventory, implications: reserve via API, events, reconciliation view.
4. **Phase B?** Capability map, not org chart. Gap: inventory/pricing.
5. **Data vs Application in C?** Application = services/integrations. Data = ownership and projections.
6. **ABB vs SBB?** ABB payment capability, SBB specific provider.
7. **Reserve-then-confirm?** Hold stock during payment, release on timeout. Trade-off eventual consistency.
8. **Eventual consistency with stakeholders?** Make it visible: customer/support/finance views.
9. **Transitions in E?** Three transitions, each valuable if funding stops.
10. **Build vs buy?** Differentiation, compliance, time to peak.
11. **Phase F sequencing?** Inventory before Catalog: value + dependency.
12. **Biggest migration risk?** Dual-running, data quality, open orders. Strangler routing for rollback.
13. **Phase G without slowing teams?** Contract + automated fitness functions, manual gates only at design/go-live.
14. **Dispensation?** Time-boxed, expiry ticket.
15. **Phase H restart?** Incremental vs re-architecting change.

**Answer pattern:** Phase -> Decision -> Trade-off -> Metric

---

## 9. Case Study 2: Banking (A to H)

**Scenario:** 20-year-old core banking monolith, slow mobile app, 3-day onboarding, new products take 9 months, regulator wants real-time fraud and auditability.
Driver changes: e-commerce = scale/conversion, banking = regulation/risk/trust.

### Preliminary
- Core is system of record, channels are not
- API-first, event-driven, no batch as primary integration
- Security/audit by design: idempotent, traceable, compensating transaction, never delete
- Buy KYC/fraud/cards, build experience/credit decisioning

### Phase A
Stakeholders: Customers, Risk/Compliance, Operations, Regulator.
Scope: onboarding, payments, servicing. Out: core ledger replacement year 1, corporate banking.
Vision: API-led digital bank on existing core, 10-minute onboarding, real-time payments/fraud.
Success: onboarding 10 min, payment success >99.5%, fraud loss -30%, 100% audit trail.

### Phase B
Capabilities: Onboard -> Open Account -> Payments -> Cards -> Lending -> Servicing, supported by KYC/AML, Fraud, Limits, Notifications, Reporting.
Gap: manual duplicated KYC, fraud after payment, product-specific limits.

### Phase C
- Channels -> Gateway/BFF -> Experience APIs -> Domain services: Customer, Account, Payment Orchestration, Limits, Notification
- Bought: KYC, Fraud, Card processor, AML
- Core via anti-corruption layer
- Data: Core owns ledger/balances, Payment owns instruction/state, idempotency key + correlation ID + immutable event log, reporting as projection
- Gap: Add orchestration/fraud in-flow/event store, Change to real-time balance + pending view, Remove direct core table access/manual KYC/end-of-day fraud file

### Phase D
Containers, HA for payments, PostgreSQL, Kafka events `PaymentInitiated/Settled`, `FraudFlagged`, Redis never for balance, OAuth2/OIDC, mTLS, HSM, tokenization, circuit breakers, tracing as audit requirement.
Strong consistency for ledger, eventual for notifications/reporting.

### Phase E
WP1 Gateway + anti-corruption, WP2 Onboarding+KYC, WP3 Payment orchestration, WP4 Fraud/AML, WP5 Limits, WP6 Event backbone/reporting.
Transitions: 1 Read-only APIs, 2 New customers only, 3 Migrate existing, core headless. Regulatory exit criteria.

### Phase F
Fraud before instant payments. Q1 gateway/read APIs, Q2 onboarding/fraud shadow, Q3 instant payments pilot/limits, Q4 rollout/reporting.
Risks: duplicate payment, false positives, data residency, vendor lock-in. Mitigations: idempotency, shadow mode, state machine, exit clauses.

### Phase G
Contract: no direct core writes, idempotent money movement + audit event, fraud/AML before release, PII encryption/logging.
Gates with Risk, threat modelling, compliance, reconciliation. Rollback = compensating transaction.
Dispensation: some are regulator's call, not architect's.

### Phase H
Incremental: new rail/BNPL. Simplification: notification vendor. Re-architecting: core replacement/open banking = new cycle.
Triggers: regulation, core end-of-life, fraud shift, merger.

---

## 10. Final Revision: E-commerce vs Banking

| Phase | E-commerce | Banking |
| --- | --- | --- |
| Preliminary | API-first, inventory truth | Core is record, audit by design |
| A Vision | Real-time stock, p95 <2s | 10-min onboarding, 100% audit |
| B Business | Inventory missing | KYC duplicated, fraud late |
| C Data+App | Inventory owns stock | Core owns ledger, idempotency |
| D Technology | K8s, Kafka, Redis cart | K8s, Kafka, HSM, never cache balance |
| E Opportunities | Extract Inventory/Order/Catalog | Read APIs, new customers, migrate all |
| F Migration | Inventory before Catalog | Fraud before instant payments |
| G Governance | Fitness functions | Risk co-owns, compensation not rollback |
| H Change | Marketplace = new cycle | Core/open banking = new cycle |

### Contrasts
- Driver: scale/conversion vs regulation/risk/trust
- Consistency: eventual fine vs strong for ledger
- Worst failure: oversell vs duplicate debit/fraud/audit failure
- Transition: strangler both, banking pilots new customers first
- Dispensation: time-boxed vs regulator decides

**Strong answer example:** "Phase C, events for stock reservation, trade-off eventual consistency for support, metric oversell below 0.1%."

---

## 11. Practice Quiz

**Q1:** Your banking payment service timed out calling the core. Customer retries. How does your architecture prevent duplicate debit, and which TOGAF phase did you decide that in?

Hint: Idempotency key, payment state machine, Phase C/D decision, traced in Requirements Management, governed in G.
