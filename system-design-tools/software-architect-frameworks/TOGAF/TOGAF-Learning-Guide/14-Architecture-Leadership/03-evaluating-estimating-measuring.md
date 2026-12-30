# Evaluating, Estimating and Measuring

Previous: [Facilitating, negotiating and deciding](02-facilitating-negotiating-deciding.md) | [Module index](README.md)

## 1. Topic overview

This note covers **vendor evaluation**, **technology selection**, **estimation**, and **metrics and KPIs** for architecture.

## 2. Why it matters

These activities produce *numbers*, and numbers look more certain than they are. A vendor's score, an estimate and a KPI can each lead a company in the wrong direction with great confidence. Your job is to make the uncertainty visible.

## 3. Key concepts

- **Must-have:** without it, the option is out.
- **Proof of concept:** a small test of the greatest uncertainty.
- **Range estimate:** low, likely and high.
- **KPI:** a measure connected to a goal.
- **Goodhart's law:** when a measure becomes a target, it stops being a good measure.

## 4. TOGAF terminology

| Topic | Relation to TOGAF | Label |
|---|---|---|
| Solution Building Blocks | Vendors and products are candidates | [TOGAF] |
| Selecting building blocks | Series Guide G248 | [Series Guide] |
| Capability Assessment | Includes the maturity of the architecture practice | [TOGAF] |
| Governance performance measures | Part of governance records | [TOGAF] |
| Specific KPIs in this note | | [Practice] |

## 5. Detailed explanation

### Vendor evaluation

1. Describe the need as building blocks, without product names.
2. Agree on must-haves, criteria and weights *before* you see a demonstration.
3. Remove options that fail a must-have.
4. Let vendors show *your* scenarios with *your* data.
5. Speak to a customer who left them, not only the references they offer.
6. Test the greatest uncertainty.
7. Examine contract, exit and price in year four.

| Area | Question that shows most |
|---|---|
| Function | "Show us this unusual case" |
| Integration | "Can we see the API documentation today?" |
| Operation | "What happened in your last large outage?" |
| Security | "Who at your company can read our data?" |
| Company | "How many customers like us do you have?" |
| Exit | "Export everything now, please" |

### Technology selection

| Ask | Because |
|---|---|
| Which problem does it solve that we have now? | Novelty is not a need |
| Who else uses it at our size? | Unknown limits cost time |
| Can we hire and train for it? | Skills cost more than licences |
| Who maintains it, and under which licence? | Projects and licences change |
| What do we stop using? | Otherwise the list only grows |

Dan McKinley's advice, *choose boring technology*, suits most enterprises: spend your limited capacity for novelty where it makes a difference.

### Estimation

- Give a range, with the assumptions.
- Use past projects before opinions.
- Estimate the forgotten work: data, tests, security, training, parallel running, switching off.
- Update the estimate as you learn, and show how it changes.

**Three-point estimate:** *(low + 4 × likely + high) ÷ 6*. It moves the result toward the longer side when the risk is there. It is a simple aid, not a guarantee.

| When asked for a number at once | Say |
|---|---|
| "Just roughly" | "Between four and nine months. After two weeks of analysis I can halve that range" |
| "Can it be shorter?" | "Yes, if we remove one of these three things. Which one?" |

### Metrics and KPIs

| Level | Weak | Better |
|---|---|---|
| **Activity** | Number of diagrams | Days from question to decision |
| **Quality** | Number of rules | Share of services that meet standards without help |
| **Result** | Projects reviewed | Time to launch a product |
| **Cost** | Total cloud bill | Cost per claim |
| **Risk** | Number of risks recorded | Critical systems without support |

For each measure, ask: *How could someone improve this number and make things worse?* Then add a second measure as protection. For example, pair *deployment frequency* with *change failure rate*.

## 6. Architecture diagrams

```mermaid
flowchart TB
    N["Need as<br/>building blocks"] --> M["Must-haves and<br/>weights agreed"]
    M --> L["Long list"]
    L -->|"fails a must-have"| X["Out, with a reason"]
    L --> S["Short list: 2 or 3"]
    S --> D["Your scenarios,<br/>your data"]
    D --> P["Test the greatest<br/>uncertainty"]
    P --> C["Contract, exit,<br/>year-four price"]
    C --> R["Decision and ADR"]
    P -->|"none is good enough"| N
```

## 7. Real-world enterprise example

### Choosing a customer matching product

Meridian needed a matching engine for WP2. Five products were considered. Two failed a must-have, since they processed data outside the approved regions (CON-03).

| Criterion | Weight | A | B | C |
|---|---|---|---|---|
| Match quality on our data | 40% | 3 | 5 | 4 |
| Explains each match | 25% | 2 | 4 | 5 |
| Integration | 20% | 5 | 3 | 4 |
| Five-year cost | 15% | 5 | 2 | 3 |
| **Weighted total** | | **3.45** | **3.90** | **4.10** |

A had the best demonstration. With 10,000 of Meridian's own records, it missed most Northway customers whose addresses were in an old format.

C and B were close. The team therefore looked at the consequence of being wrong. Staff must explain to customers why two records were joined, and C's explanations were clearer. **When scores are close, the decision comes from judgement, and the ADR should say so.**

### An estimate that improved

| Time | Estimate for WP2 | What was learned |
|---|---|---|
| First idea | 4 to 14 months | |
| After the matching trial | 6 to 11 months | Data quality is worse than expected |
| After design | 7 to 9 months | Two source systems could be left out |
| Real | 8 months | |

The first range annoyed the sponsor. At the end, the sponsor said that it was the first IT estimate that had ever contained the real answer.

### A KPI that failed

Meridian first measured *number of exceptions*, with the aim to reduce it. It fell by half. Teams had simply stopped reporting them. It was replaced with *share of exceptions closed on time*, together with a yearly check for departures that nobody had reported.

## 8. Java/Spring Boot implementation perspective

A technology test should answer one question, with a result agreed in advance:

| Question | Test | Decision rule |
|---|---|---|
| Will virtual threads remove our limit? | Same load, thread pool against virtual threads | Adopt if 95th percentile falls by 30%, and the database pool copes |
| Is native image worth it? | Start time, throughput, build time | Only for functions that start often |
| Can this library read our files? | 1,000 real files | At least 99.5% without error |

Estimate support in code, for a quick check in a workshop:

```java
record Estimate(double low, double likely, double high) {

    Estimate {
        if (low > likely || likely > high) {
            throw new IllegalArgumentException("Expected low <= likely <= high");
        }
    }

    double expected() {
        return (low + 4 * likely + high) / 6;
    }
}
```

For tasks of 4, 6 and 14 weeks, the expected value is 7 weeks, and not 6. The long side has weight.

## 9. Azure/cloud implementation perspective

| Topic | Point to check |
|---|---|
| Service selection | Available in both regions? General availability or preview? |
| Commitment | Published service level, limits and quotas |
| Price | Use the calculator, then a two-week test with real load |
| Exit | How do we export data, and at what cost? |
| Lifecycle | How much notice before retirement? |
| Measures | Azure Monitor for service levels, Cost Management for unit cost |

Do not base a production design on a preview feature, unless you can continue without it.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| One supplier or several | Simple and cheaper against less dependent |
| Best product or best fit with existing ones | Function against integration |
| Early number or later precision | Planning against correctness |
| Few or many KPIs | Focus against coverage |

## 11. Common mistakes

- Choosing first, and then building the scoring table.
- Letting the demonstration set the criteria.
- Giving a single number too early.
- Forgetting the work of switching off.
- Measuring what is easy.
- Keeping a KPI after people have learned to satisfy it without improving.

## 12. Best practices

- Fix criteria and weights before demonstrations.
- Test with your own difficult data.
- Try the export before you sign.
- Compare each estimate with the real result, and share the difference.
- Use three to five KPIs, each with an owner and an action.

## 13. Interview questions

1. **How do you select between two similar products?**
   Must-haves, weighted criteria agreed in advance, our own scenarios, and a test of the greatest uncertainty. If they remain close, I look at exit and the consequences of being wrong.
2. **How do you measure the value of an architecture team?**
   By results others feel: time to decide, time to launch, systems switched off, critical systems without support, and whether teams would choose to ask us again.
3. **You are asked for an estimate in five minutes. What do you say?**
   A wide, honest range with the main assumption, and how much time I need to make it narrower.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. In TOGAF terms, candidate products that could realize an ABB are considered as:
   A) Solution Building Blocks
   B) Stakeholders
   C) Principles
   D) Architecture Contracts
   **Answer: A.**
2. What should guide the selection of a product?
   A) The vendor's roadmap only
   B) Requirements and architecture, with trade-offs understood
   C) The most recent technology
   D) The number of features
   **Answer: B.**
3. **Scenario.** A department has already chosen a product and asks the architect to "write the architecture around it". What is the best response?
   A) Do so without comment
   B) Clarify the requirements and assess the product's fit, risks and alternatives, so that the decision is informed
   C) Refuse to work with the department
   D) Choose a different product alone
   **Best answer: B.**

## 15. Practical exercise

1. Write criteria and weights for a product you will soon need. Ask two others to set weights alone, then compare.
2. Write three difficult scenarios for a vendor demonstration.
3. Estimate a task with three points. Later, compare it with reality.
4. For two of your KPIs, describe how someone could cheat.
5. Add a second measure to protect each.

**Check:** change the weights by 10 points. If the winner changes, say so in the decision.

## 16. Summary and key takeaways

- Criteria first, demonstration second.
- Test what you are least sure about.
- Honest ranges build trust.
- Every measure can be gamed, so use pairs.
- Close scores need judgement, openly recorded.

## 17. Further reading and official references

- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- [Choose Boring Technology, Dan McKinley](https://mcfunley.com/choose-boring-technology)
- [Thoughtworks Technology Radar](https://www.thoughtworks.com/radar)
- [DORA](https://dora.dev/)

---

**You have finished Level 6.** The [capstone](../15-Capstone-Enterprise-Modernization/README.md) now brings everything together.
