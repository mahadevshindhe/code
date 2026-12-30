# Standards, Compliance and Contracts

Previous: [Governance and the Architecture Board](01-governance-and-architecture-board.md) | [Module index](README.md) | Next: [Decisions, exceptions and technical debt](03-decisions-exceptions-technical-debt.md)

## 1. Topic overview

This note covers how expectations are set through **principles** and **standards**, agreed through **contracts**, and checked through **compliance assessments**.

## 2. Why it matters

A standard nobody checks is a suggestion. A check against unpublished rules is unfair. These four pieces work only as a set, and the most common failure is to have one or two of them.

## 3. Key concepts

| Piece | Purpose | Example |
|---|---|---|
| **Principle** | Why | One Source for Each Fact |
| **Standard** | What, precisely | Data is shared only through APIs or events |
| **Contract** | Who promises what | Claims agrees to the rule, and architecture agrees to provide answers in two days |
| **Compliance assessment** | Whether | The access report shows no direct reads |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Compliance | How well an implementation follows the stated architecture | [TOGAF] |
| Architecture Compliance Review | A check of a project against established criteria, spirit and business objectives | [TOGAF] |
| Compliance Assessment | The deliverable that records the result | [TOGAF] |
| Architecture Contract | Joint agreement on deliverables, quality and fitness for purpose | [TOGAF] |
| Standards Library | Holds the standards that new architectures must comply with. Called *Standards Information Base* in 9.x | [TOGAF], 10th Edition name **[Verify]** |

The six conformance levels, from *irrelevant* to *non-conformant*, are explained in [Phase G](../03-Architecture-Development-Method/Phase-G-Implementation-Governance/README.md).

## 5. Detailed explanation

### Standards

TOGAF describes standards with a lifecycle **[TOGAF]**:

| Status | Meaning |
|---|---|
| **Proposed / Trial** | Being considered, or tested in limited use |
| **Provisional / Draft** | Likely, but not fully proven |
| **Standard / Active** | Use for new work |
| **Phasing-out / Deprecated** | Near the end of use. Plan to move |
| **Retired / Obsolete** | No longer accepted |

A useful standard states:

- the rule, in one or two sentences
- the reason
- when it applies, and when it does not
- how to comply easily, for example with a template
- how compliance is checked
- the owner and next review date

If you cannot describe how to check it, rewrite it as a guideline.

### Where standards come from

| Source | Example |
|---|---|
| Legal and regulatory | Data retention |
| Industry | OpenAPI, OAuth 2.0 |
| Organizational | PostgreSQL for relational data |

Legal requirements normally cannot be waived by an Architecture Board.

### When to review

| Time | Purpose |
|---|---|
| Early design | Cheapest moment to change |
| Before a hard-to-reverse step | Such as a data migration |
| Before release | Confirm the evidence |
| After release | Learn |

### Compliance review steps, simplified

1. Request the review and identify the scope.
2. Choose the reviewers and a tailored checklist.
3. Interview the team and study the evidence.
4. Compare with the criteria.
5. Discuss the findings with the team first.
6. Record the assessment and agree actions.
7. Follow up.

Step 5 prevents errors of fact and surprises in public.

### Checklists

TOGAF offers checklist topics such as software services, applications, information management, security and system management **[TOGAF]**. Tailor them. Twelve relevant questions are better than 120 general ones.

### Contracts

A contract is most valuable where trust or shared context is missing, such as with a supplier. Within one company, a page of mutual commitments is usually enough. See the [worked example](../05-Architecture-Content-Framework/04-worked-document-set.md#5-architecture-contract).

## 6. Architecture diagrams

```mermaid
flowchart TB
    S["Standard published<br/>with reason and check"] --> E{"Can a machine<br/>check it?"}
    E -->|"Yes"| A["Automated check<br/>on every change"]
    E -->|"No"| R["Human review<br/>at key moments"]
    A --> C["Compliance<br/>record"]
    R --> C
    C --> Q{"Many departures?"}
    Q -->|"No"| K["Keep the standard"]
    Q -->|"Yes"| V["Review the standard"]
    V --> S
```

## 7. Real-world enterprise example

### Rewriting a poor standard

**Before:** "All services must be secure, resilient and follow best practice."

Nobody could comply with it, or break it.

**After:**

| Part | Content |
|---|---|
| **Rule** | Each remote call has a timeout no longer than the caller's own limit |
| **Reason** | In March, one slow service stopped three others |
| **Applies to** | All synchronous calls between services |
| **Not to** | Batch transfers |
| **Easy route** | The shared HTTP client starter sets it |
| **Check** | Build test for configured timeouts, and a failure test for Tier 1 |
| **Owner, review** | Platform lead, yearly |

### Compliance dashboard

| Standard | Compliant services | Observation |
|---|---|---|
| Timeouts on calls | 19 of 20 | One exception, ends in May |
| Supported Java version | 18 of 20 | Two in progress |
| API described with OpenAPI | 20 of 20 | Generated by the template |
| Events registered in the catalogue | 9 of 20 | **Investigate the standard** |

The last row looked like poor discipline. Interviews showed that registration took a day of manual forms. After it was automated from the build, compliance reached 20 of 20 without a single reminder.

**Low compliance is information about the standard as well as about the teams.**

## 8. Java/Spring Boot implementation perspective

Deliver standards as working code where possible:

| Standard | Easy route | Check |
|---|---|---|
| Dependency versions | Shared BOM | Maven Enforcer |
| Log format and trace identifiers | Starter | Integration test in the template |
| Error format | Shared handler using problem details (RFC 9457) | Contract test |
| Authentication | Starter with secure defaults | Test that anonymous calls fail |
| Module boundaries | Template structure | ArchUnit, Spring Modulith |

Example of a check for one common rule. Fields injected with `@Autowired` hide dependencies and make testing harder:

```java
@AnalyzeClasses(packages = "com.meridian", importOptions = DoNotIncludeTests.class)
class SpringStandardsTest {

    @ArchTest
    static final ArchRule use_constructor_injection =
        noFields().should().beAnnotatedWith(Autowired.class)
            .because("constructor injection makes dependencies visible (STD-014)");
}
```

The text in `because` appears when the build fails, so the developer learns the reason and where to read more.

## 9. Azure/cloud implementation perspective

| Policy effect | Use for |
|---|---|
| **Audit** | A new standard, to learn its effect |
| **Deny** | Rules that must never be broken |
| **DeployIfNotExists** | Adding settings automatically, such as diagnostics |
| **Modify** | Correcting tags |

Introduce a rule in this order: *audit*, share the results, help teams correct them, then *deny*. Going straight to *deny* may stop an urgent release for a reason nobody has heard of.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Few strict standards or many flexible ones | Clear against complete |
| Prevent or detect | Safe but may block, against flexible but late |
| Central or community ownership | Consistent against better accepted |
| Formal or light contract | Evidence against speed |

## 11. Common mistakes

- Writing standards that cannot be checked.
- Publishing rules without an easy way to follow them.
- Never retiring a standard.
- Presenting findings to the board before the team has seen them.
- Using a general checklist without tailoring it.
- Treating every departure as equally serious.

## 12. Best practices

- Give each standard a reason, a check and an owner.
- Provide a template or library with each new standard.
- Review early, in conversation.
- Classify findings: *must fix*, *accepted until a date*, or *advice*.
- Ask what the standard costs when compliance is low.

## 13. Interview questions

1. **How do you introduce a new technical standard?**
   Show the problem, write it with some teams, provide an easy route, measure in audit mode, support adoption, and enforce only when it is practical.
2. **How do you run a compliance review?**
   Agree the criteria in advance, look at evidence, discuss findings with the team, classify by severity, record actions and follow up.
3. **When should a standard be retired?**
   When its reason no longer applies, a better option is proven, or repeated exceptions show that it does not fit.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. What is a main purpose of an Architecture Compliance Review?
   A) To assess the performance of individual developers
   B) To find errors in the architecture and its use early, and reduce cost and risk
   C) To approve salaries
   D) To replace testing
   **Answer: B.**
2. A standard that is still in use but should be replaced soon is best described as:
   A) Trial  B) Active  C) Phasing-out or deprecated  D) Retired
   **Answer: C.**
3. **Scenario.** Several projects fail the same compliance item. Each says that the required tool does not support its platform. What is the best action?
   A) Reject all the projects
   B) Review whether the standard is appropriate, and manage the current departures through dispensations
   C) Remove compliance reviews
   D) Record the projects as compliant
   **Best answer: B.**

## 15. Practical exercise

1. Take three existing standards and add a reason, a check and an owner to each.
2. Delete or downgrade any that cannot be checked.
3. Automate one check.
4. Write a 12-question checklist for your most common type of project.
5. Find the least followed standard, and ask three teams why.

**Check:** time how long a new team needs to comply with one standard. More than an hour suggests that an easier route is missing.

## 16. Summary and key takeaways

- Principles explain, standards specify, contracts commit and assessments check.
- Make the right way the easy way.
- Low compliance may mean a poor standard.
- Review early and discuss findings openly.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Enterprise Architecture Capability and Governance*
- [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
- [Azure Policy effects](https://learn.microsoft.com/azure/governance/policy/concepts/effect-basics)
- [RFC 9457: Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457.html)
