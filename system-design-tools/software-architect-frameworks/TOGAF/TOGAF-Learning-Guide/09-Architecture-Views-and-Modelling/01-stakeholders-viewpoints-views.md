# Stakeholders, Viewpoints and Views

[Module index](README.md) | Next: [Diagram types in practice](02-diagram-types-in-practice.md)

## 1. Topic overview

No single diagram can show a whole architecture. Instead, you create several **views**, each answering the **concerns** of particular **stakeholders**. A **viewpoint** defines how a kind of view is made. This note explains these ideas and how to use them.

## 2. Why it matters

Most poor architecture diagrams are not wrong. They answer a question nobody in the room asked. When a meeting drifts into details, the cause is often one picture trying to serve five audiences. Starting from the concern fixes this, and also tells you what to leave out.

## 3. Key concepts

| Concept | Meaning | Meridian example |
|---|---|---|
| **Stakeholder** | A person or group with an interest in the system | Head of Claims |
| **Concern** | What matters to them | "Can customers report claims at night?" |
| **Viewpoint** | The rules for making a kind of view | "Show steps, systems used and what happens when each is unavailable" |
| **View** | The result for one real architecture | The claim registration flow |
| **Model** | The information a view is built from | Claims components and their dependencies |
| **Architecture description** | The full set of work products that express the architecture | The WP5 document set |

If you program: a viewpoint is like a class, and a view is like an instance.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Stakeholder | An individual, team, organization or class with an interest in a system | [TOGAF] |
| Concern | An interest in a system relevant to one or more stakeholders | [TOGAF] |
| Architecture view | A representation of a system from the perspective of a related set of concerns | [TOGAF] |
| Architecture viewpoint | A specification of the conventions for a particular kind of architecture view | [TOGAF] |
| Viewpoint library | A collection of viewpoint specifications held in the repository | [TOGAF] |

TOGAF bases these ideas on ISO/IEC/IEEE 42010. That standard was revised in 2022, and some of its terms changed. Use TOGAF's wording for a TOGAF exam.

## 5. Detailed explanation

### Concern and requirement are different

A concern is broader. "Is customer data safe?" is a concern. "Personal fields are encrypted at rest" is a requirement that comes from it. One concern may lead to many requirements.

### Defining a viewpoint

A useful viewpoint fits on half a page:

| Part | Question |
|---|---|
| Name | What do we call it? |
| Stakeholders and concerns | Who is it for, and what does it answer? |
| Content | Which elements and relationships appear? |
| Notation | Which symbols, and what do they mean? |
| Exclusions | What must *not* appear? |

The last row keeps views clean over time.

### Choosing views

1. List the stakeholders.
2. Write each concern as a question they would really ask.
3. Group similar questions.
4. Choose one view for each group.
5. Remove any view without a question.

### Power and interest

TOGAF's stakeholder management technique considers each stakeholder's power and interest **[TOGAF]**:

| | Low interest | High interest |
|---|---|---|
| **High power** | Keep satisfied | Key players |
| **Low power** | Minimal effort | Keep informed |

Do not use the grid to ignore people. Those with little formal power often know most about how the work is really done.

### Consistency between views

Views of the same system must agree. If the deployment view shows a component that the application view does not, one is wrong. A shared model prevents this better than careful drawing does.

## 6. Architecture diagrams

```mermaid
flowchart LR
    S["Stakeholder"] -->|"has"| C["Concern"]
    VP["Viewpoint"] -->|"frames"| C
    VP -->|"governs"| V["View"]
    V -->|"addresses"| C
    M["Model"] -->|"supplies"| V
    V -->|"is part of"| AD["Architecture<br/>description"]
    AD -->|"expresses"| A["Architecture"]
```

The architecture exists whether or not anyone describes it. The description is only our account of it.

## 7. Real-world enterprise example

For the Claims work package, Meridian first prepared one large diagram with 45 boxes. The board meeting lasted two hours and ended without a decision. The team then began again from questions:

| Stakeholder | Question | View |
|---|---|---|
| Board | What changes, and what is the risk? | Before-and-after on one page |
| Head of Claims | What will my staff do differently? | Claim flow by role |
| Security | Where does personal data go? | Data flow with trust boundaries |
| Operations | What do we run, and what if it fails? | Deployment with dependencies |
| Developers | What do we build? | Containers and contracts |

Five simple views replaced one complex drawing. Each presenter showed only the view needed, and the next board meeting took 25 minutes.

The work also uncovered a missing person. Nobody had listed the *broker support team*, who answered questions when brokers could not see a claim. Its concern led to a new claims status API for BrokerPortal.

## 8. Java/Spring Boot implementation perspective

Code can produce some views itself. With Spring Modulith:

```java
class ArchitectureDocumentationTest {

    private final ApplicationModules modules =
            ApplicationModules.of(ClaimsApplication.class);

    @Test
    void modulesRespectTheirBoundaries() {
        modules.verify();
    }

    @Test
    void writesModuleDiagrams() {
        new Documenter(modules).writeModulesAsPlantUml();
    }
}
```

The first test checks the structure, and the second draws it. The developer view then matches the code, because it *comes from* the code.

Generated views suit developers. They are rarely right for executives, whose questions are about purpose and risk, which code does not record.

## 9. Azure/cloud implementation perspective

| Concern | Live source for a view |
|---|---|
| What is running? | Azure Resource Graph |
| What calls what? | Application Insights application map |
| Is it meeting its targets? | Service level dashboard |
| Who has access? | Microsoft Entra and role assignments |
| What does it cost? | Cost Management by tag |

Use live sources for *current state*, and drawings for *intention*. A difference between the two is worth investigating.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Many views or few | Each fits its audience, but more must be kept consistent |
| Shared model or separate drawings | Consistent but needs a tool, against quick but likely to drift |
| Formal or informal notation | Precise against easy to read |
| Standard viewpoints or custom | Comparable across projects against tailored |

## 11. Common mistakes

- Drawing first, then looking for an audience.
- One diagram for everyone.
- Mixing levels, such as a business unit beside a database table.
- Showing technology to a stakeholder who asked about risk.
- Using colours or arrows without a legend.
- Listing only supporters as stakeholders.

## 12. Best practices

- Put the question in the title: "What happens to a claim if PolicyCore is down?"
- Aim for one main message in each view.
- Include a legend, date, owner and status.
- Test the view with one person from its audience.
- Reuse a small set of viewpoints across projects.

## 13. Interview questions

1. **What is the difference between a view and a viewpoint?**
   A viewpoint defines how to make a kind of view, for which concerns. A view applies it to one real system.
2. **How do you present the same architecture to a CFO and to engineers?**
   Begin with their questions. The CFO sees cost, risk, timing and value. Engineers see structure, contracts and constraints. Both views come from the same facts.
3. **How do you find missing stakeholders?**
   Follow the work and the data: who enters it, uses it, supports it, audits it and is harmed when it fails.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which statement is correct?
   A) A view is a template for making viewpoints
   B) A viewpoint specifies the conventions for a kind of view
   C) A concern is the same as a requirement
   D) Each architecture needs exactly four views
   **Answer: B.**
2. A stakeholder with high power and low interest should generally be:
   A) Ignored  B) Kept satisfied  C) Treated as a key player  D) Given minimal effort
   **Answer: B.**
3. **Scenario.** The security team rejects an architecture because "the documents do not show how data is protected". The information exists, spread over six diagrams. What is the best action?
   A) Send all six diagrams again
   B) Create a view that addresses the security concern directly, using the same underlying information
   C) Ask the sponsor to overrule security
   D) Add security notes to every diagram
   **Best answer: B.**

## 15. Practical exercise

1. Take a diagram you made recently, and write the question it answers.
2. Name the person who would ask it.
3. Remove everything that does not help to answer it. How much is left?
4. Write a half-page viewpoint for a view you make often.
5. List the stakeholders of a current project, then find two you had missed.

**Check:** show the reduced diagram for 30 seconds. Can someone tell you the main message?

## 16. Summary and key takeaways

- Start with the question.
- A viewpoint is the rule, and a view is the result.
- Different audiences need different views of the same facts.
- What you leave out makes a view useful.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*, and *ADM Techniques* for stakeholder management
- [ISO/IEC/IEEE 42010:2022, IEEE page](https://standards.ieee.org/standard/42010-2022.html)
- [Spring Modulith documentation](https://docs.spring.io/spring-modulith/reference/)
