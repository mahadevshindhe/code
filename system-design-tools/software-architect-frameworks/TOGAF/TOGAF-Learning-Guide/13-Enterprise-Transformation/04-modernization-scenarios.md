# Modernization Scenarios

Previous: [Value, cost and risk](03-value-cost-and-risk.md) | [Module index](README.md)

Five fictional situations to practise on. For each one, write your own answer *before* you read the suggested approach. Several good answers are possible. What matters is your reasoning.

Use the same six questions each time:

1. What is the real problem?
2. Who must agree?
3. What do I need to find out first?
4. What are the options, including doing nothing?
5. What is the first useful step?
6. What would make me change direction?

---

## Scenario 1: The end-of-support date

A hospital group runs patient appointments on a Java 8 application. The application server loses support in 11 months. The development team left two years ago. Users are satisfied with the functions.

**Tempting answer:** rewrite it as microservices.

<details>
<summary>Suggested approach</summary>

- **Real problem:** a date and a knowledge gap. *Not* missing functions.
- **Find out:** server-specific features in use, tests, who understands the rules, what extended support costs.
- **Options:** extended support, replatform to an embedded server, replace with a package, isolate.
- **First step:** write tests around the ten most important actions. In parallel, get a price for extended support as insurance.
- **Likely choice:** replatform with few changes. Consider a package later, without pressure.
- **Change direction if** the assessment finds deep use of server features that cannot be replaced within about six months.

**Lesson:** solve the problem you have. A rewrite in 11 months, without anyone who knows the rules, adds a second risk to the first.
</details>

---

## Scenario 2: The merger

Two retail banks merge. Each has its own core banking system, customer database and mobile application. The board has announced savings within 18 months.

**Tempting answer:** choose the technically better system for everything.

<details>
<summary>Suggested approach</summary>

- **Real problem:** a promise about savings, made before anyone examined the differences.
- **Who must agree:** both retail divisions, risk, finance and the regulator.
- **Find out:** which products exist only in one bank, contract end dates, data quality and legal separation rules.
- **Approach:** compare by *capability*, not by complete system. Combine simple common areas early, such as HR and email. Plan core banking over a longer time.
- **First step:** a shared read-only view of customers, which gives value and shows the data quality.
- **Tell the board early** which savings fit in 18 months, and which do not.

**Lesson:** an architect who says in month two that a promise is not realistic is helpful. One who says it in month 15 is not.
</details>

---

## Scenario 3: Too many microservices

An online retailer has 140 microservices and 45 developers. Releases take longer each year. Every incident involves at least six services.

**Tempting answer:** add a service mesh and a better monitoring tool.

<details>
<summary>Suggested approach</summary>

- **Real problem:** boundaries that do not match teams or business changes.
- **Find out:** which services change together, from version control. Which share a database? Who owns each one?
- **Options:** combine related services into about 15 to 25 larger units, improve the platform, or both.
- **First step:** take the group of services that most often changes together, and combine it into one modular application. Measure time to release before and after.
- **Governance:** a new service needs a stated reason and an owner.
- **Change direction if** the data shows that most services really do change alone.

**Lesson:** modernization sometimes means *fewer* parts.
</details>

---

## Scenario 4: The AI announcement

The CEO of a logistics company tells the press that customer service will be "fully handled by AI" next year. Customer service was not asked. Shipment data comes from five systems and often disagrees.

**Tempting answer:** begin with an AI platform.

<details>
<summary>Suggested approach</summary>

- **Real problem:** customers ask "Where is my shipment?" and nobody has one reliable answer.
- **Find out:** reasons for contact, by volume. How often do the five systems disagree?
- **Reframe with the CEO:** "Most customers get a correct answer at once, at any time." This keeps the ambition and allows sensible steps.
- **First step:** one reliable shipment status with clear ownership, shown on a web page. This alone may remove a large share of contacts.
- **Then:** an assistant for simple questions, using that status, with an easy way to reach a person.
- **Protect:** employees should hear the plan from their managers, and not from a newspaper.

**Lesson:** AI on top of data that disagrees gives wrong answers more quickly and more politely.
</details>

---

## Scenario 5: The stalled programme

A manufacturer is three years into a five-year modernization. Two thirds of the money is spent. New services handle 30% of orders, and the old system handles the rest. The sponsor has left.

**Tempting answer:** ask for more money to finish the plan.

<details>
<summary>Suggested approach</summary>

- **Real problem:** a five-year plan without useful stopping points, and now without an owner.
- **Find out:** what the 30% cost and gained, what is still needed by the *current* strategy, and the cost of running both systems.
- **Options:** finish as planned, finish a smaller target, stop at a stable state, or go back.
- **Ignore** the money already spent when choosing. Only future cost and value count.
- **First step:** a new sponsor and an honest one-page status. Then define a transition that could be reached in six months and run safely for years.
- **Likely choice:** a smaller target, such as all orders of one type, and removal of that part of the old system.
- **Change direction if** nobody in the business will sponsor it. That is also an answer.

**Lesson:** this is why transition architectures exist. They let you stop without failing.
</details>

---

## Compare your answers

| Question | Strong answers usually... |
|---|---|
| Real problem | Differ from the problem as first stated |
| First step | Give value *and* reduce uncertainty |
| Options | Include something small, and doing nothing |
| Change direction | Name evidence, not a feeling |

## Exercise

Write a sixth scenario from your own experience, with the names changed. Give it to a colleague without telling them what really happened. Then compare their approach with yours.
