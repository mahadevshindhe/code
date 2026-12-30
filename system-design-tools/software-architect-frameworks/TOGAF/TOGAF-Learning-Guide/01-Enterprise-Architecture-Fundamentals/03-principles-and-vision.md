# Architecture Principles and Vision

Previous: [Scopes and roles](02-architecture-scopes-and-roles.md) | [Module index](README.md) | Next: [Capability, maturity and operating models](04-capability-maturity-operating-models.md)

## 1. Topic overview

Principles are lasting rules that guide decisions. A vision describes the outcome a piece of architecture work is aiming for. Together they let many teams decide independently and still move in the same direction.

## 2. Why it matters

You cannot attend every design meeting. A good principle makes the right decision likely when you are absent. A good vision lets a sponsor approve the direction before detailed work is paid for.

## 3. Key concepts

- **Principle:** a general rule that should rarely change.
- **Standard:** a specific, mandatory choice, which changes as technology does.
- **Guideline:** recommended practice that teams may depart from with good reason.
- **Vision:** a short, high-level description of the target and its value.

| Type | Example |
|---|---|
| Principle | Each data entity has one authoritative source |
| Standard | Services use PostgreSQL for relational data |
| Guideline | Prefer asynchronous integration when an immediate answer is not needed |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Enterprise Principles | Guide decision-making across the whole enterprise, not only IT | [TOGAF] |
| Architecture Principles | Govern architecture work, and build on enterprise principles | [TOGAF] |
| Architecture Vision | A high-level, aspirational view of the Target Architecture, produced in Phase A | [TOGAF] |
| Statement of Architecture Work | Defines the scope and approach for completing an architecture project | [TOGAF] |

## 5. Detailed explanation

### The structure of a principle

TOGAF recommends four parts **[TOGAF]**:

| Part | Purpose |
|---|---|
| **Name** | Short, memorable and free of technology names |
| **Statement** | The rule, clear and unambiguous |
| **Rationale** | The business benefit |
| **Implications** | What it costs, and what people must do differently |

**Implications** matter most and are most often left out. A principle with no cost is probably not guiding any decision.

### What makes a set of principles good

TOGAF gives five qualities **[TOGAF]**: *understandable*, *robust*, *complete*, *consistent* and *stable*.

A further test **[Practice]**: could a reasonable organization choose the opposite? "Systems should be secure" fails, since nobody would choose insecurity. "Buy before build" passes, because some companies rightly prefer to build.

### Handling conflict between principles

Principles will conflict in real cases. "Reuse before build" may conflict with "each domain can release independently". Agree an order of priority in advance, or record the decision made in each case. Otherwise, people simply cite the principle that suits them.

### The Architecture Vision

A useful vision states:

1. the problem and who has it
2. the outcome and how it will be measured
3. what is in and out of scope
4. a high-level picture of the target
5. the main risks and assumptions

It must be short enough for a sponsor to read. Its job is to win informed agreement to continue.

## 6. Architecture diagrams

```mermaid
flowchart TB
    BG["Business goals and drivers"] --> EP["Enterprise Principles"]
    EP --> AP["Architecture Principles"]
    AP --> ST["Standards"]
    AP --> GL["Guidelines"]
    BG --> AV["Architecture Vision"]
    AP --> AV
    ST --> DD["Design decisions"]
    GL --> DD
    AV --> DD
    DD -->|"repeated exceptions"| AP
```

The feedback arrow is important. Repeated exceptions usually mean the rule is wrong, not the teams.

## 7. Real-world enterprise example

### Three principles for Meridian

**1. One Source for Each Fact**
- **Statement:** Every core data entity has one authoritative system. Others obtain it through that system's published interface.
- **Rationale:** Conflicting customer records cause reporting errors and block goal G2.
- **Implications:** ClaimsDesk and CustomerWeb must stop reading PolicyCore tables. Each entity needs a business owner. Some reads will be slightly out of date.

**2. Buy the Common, Build the Different**
- **Statement:** We buy capabilities that do not differentiate us, and build those that do.
- **Rationale:** Development capacity should go to pricing and claims experience.
- **Implications:** We adapt our processes to packages instead of customizing them heavily. We accept some vendor dependence and must plan for exit.

**3. Changes Can Be Released Independently**
- **Statement:** A change in one business domain does not require another domain to release.
- **Rationale:** Coordinated releases are the main cause of the nine-month product launch time (G1).
- **Implications:** Interfaces must stay backward compatible. Shared database tables must be removed. Teams need their own automated tests and pipelines.

### The vision, shortened

> Within three years, a Meridian customer sees every policy in one place, and a product manager can launch a standard product in six weeks. We achieve this by giving customer and product data clear owners, separating product configuration from PolicyCore, and retiring duplicate motor systems. Replacing BillingHub is out of scope. The main risk is migrating Northway policies without disrupting renewals.

No technology is named. A sponsor can agree or disagree with every sentence.

## 8. Java/Spring Boot implementation perspective

Some principles can be tested automatically. This ArchUnit test supports *Changes Can Be Released Independently* inside a modular application:

```java
@AnalyzeClasses(packages = "com.meridian")
class DomainBoundaryTest {

    @ArchTest
    static final ArchRule claims_uses_only_the_policy_api =
        noClasses().that().resideInAPackage("com.meridian.claims..")
            .should().dependOnClassesThat()
            .resideInAPackage("com.meridian.policy.internal..");
}
```

The test catches Java dependencies only. It will not detect ClaimsDesk querying a policy table through SQL, so separate database accounts and schema permissions are still needed.

## 9. Azure/cloud implementation perspective

| Principle or standard | Azure enforcement |
|---|---|
| Data stays in approved regions | Azure Policy with allowed locations |
| Every resource has an owner | Azure Policy that requires tags |
| No secrets in code | Managed identities and Key Vault, plus secret scanning in the pipeline |
| Least privilege | Azure role-based access control and Privileged Identity Management |

Start a new policy in *audit* mode to see its effect before switching to *deny*.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Few principles or many | Few are remembered. Many cover more cases but are ignored. Around ten is a sensible upper limit [Practice] |
| Strict or flexible | Strict gives consistency. Flexible needs trust and good judgement |
| Automate or review | Automation is quick and fair, but handles only measurable rules |
| Detailed or short vision | Detail reassures engineers, but slows agreement and ages quickly |

## 11. Common mistakes

- Writing a technology choice as a principle, such as "use microservices".
- Stating values nobody could disagree with.
- Omitting the implications, then being surprised by resistance.
- IT writing principles alone, without business ownership.
- A vision that lists projects instead of describing an outcome.

## 12. Best practices

- Write principles with the people who must follow them.
- Test each one against three real past decisions. If it would have changed none, remove it.
- Refer to principles by name in ADRs and reviews.
- Review them yearly, and after a change of strategy.
- Automate those that can be measured.

## 13. Interview questions

1. **Give an example of a good architecture principle.**
   State one with its rationale and implications, then describe a decision it changed. The implications show real experience.
2. **How do you get teams to follow principles?**
   Involve them in writing, explain the reason, make compliance the easy path through templates and platforms, automate checks, and provide a fair exception route.
3. **Two principles conflict in a project. What do you do?**
   Return to the business goals behind each, decide which matters more in this case, record why, and adjust the principles if the conflict recurs.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which set matches TOGAF's recommended format for a principle?
   A) Name, Owner, Cost, Date
   B) Name, Statement, Rationale, Implications
   C) Goal, Objective, Measure, Target
   D) Context, Decision, Status, Consequences
   **Answer: B.** D is a common ADR format, which is a useful distinction to remember.
2. In which phase is the Architecture Vision developed?
   A) Preliminary  B) Phase A  C) Phase B  D) Phase E
   **Answer: B.** Principles are normally established in the Preliminary Phase, then confirmed in Phase A.

## 15. Practical exercise

1. Write two principles for your own organization using all four parts.
2. For each, name a past decision it would have changed.
3. Ask a colleague to argue for the opposite principle.
4. Write a five-sentence vision for a current initiative without naming any technology.

**Check:** if your colleague cannot make a reasonable opposing case, the principle is too obvious to be useful.

## 16. Summary and key takeaways

- Principles let others make good decisions without you.
- Implications turn a slogan into a commitment.
- Principles last, while standards change.
- A vision wins agreement on an outcome, not on a design.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques* for Architecture Principles, and *Architecture Development Method* for Phase A
- [TOGAF Series Guide: Business Scenarios (G176)](https://publications.opengroup.org/guides/togaf/g176)
- [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
