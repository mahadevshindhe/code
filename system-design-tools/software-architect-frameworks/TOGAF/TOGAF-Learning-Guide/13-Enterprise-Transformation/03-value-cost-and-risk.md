# Value, Cost and Risk

Previous: [Portfolio and legacy decisions](02-portfolio-and-legacy.md) | [Module index](README.md) | Next: [Modernization scenarios](04-modernization-scenarios.md)

## 1. Topic overview

This note covers the financial and risk side of architecture: **business case**, **cost optimization**, **business value realization** and **architecture risk assessment**.

## 2. Why it matters

Technical arguments rarely win funding, and they should not have to. Leaders compare your proposal with a new sales office or a marketing campaign. If you can express architecture as *value, cost, risk and time*, it can take part in that comparison.

## 3. Key concepts

- **Benefit:** a measurable improvement with an owner.
- **One-time cost** and **running cost.**
- **Payback:** the time until benefits equal the investment.
- **Discounting:** money next year is worth less than money today.
- **Cost of delay:** what waiting costs.
- **Leading measure:** shows early whether the benefit is coming.

## 4. TOGAF terminology

| Topic | Relation to TOGAF | Label |
|---|---|---|
| Benefits diagram | An artifact that connects changes with benefits | [TOGAF] |
| Business Value Assessment | Technique for comparing value and risk of projects in Phase F | [TOGAF] |
| Value realization | Checked in Phases G and H | [TOGAF] |
| Risk classification, initial and residual | Risk management technique | [TOGAF] |
| Net present value, FinOps | Finance and industry terms | [Practice] |

## 5. Detailed explanation

### Kinds of benefit

| Kind | Example | How to treat it |
|---|---|---|
| **Certain saving** | Licence ends | Count it |
| **Probable saving** | Less manual work | Count only if the capacity is really used elsewhere |
| **Growth** | More products sold | Show separately, with a range |
| **Risk reduction** | Lower chance of a long outage | Describe the chance and effect |
| **Option** | A later step becomes possible | Explain, and do not invent a number |

Mixing them in one large total destroys trust. When one number is doubtful, every number is.

### A simple business case

1. What happens if we do nothing? *This also has a cost.*
2. What are the options, including a small one?
3. What does each cost over its lifetime?
4. Which benefits, when, and who confirms them?
5. What must be true for this to work?
6. What would make us stop?

### Cost optimization

Work in this order:

1. **Remove** what nobody needs.
2. **Reduce** size and running hours.
3. **Redesign** what is expensive by structure.
4. **Commit** to lower prices when use is stable.

Many organizations begin with step 4, and so receive a discount on waste.

Express cost per business unit: per claim, per policy, per order. A rising bill may be good news if cost *per claim* is falling.

### Value realization

Benefits do not arrive with the software. Somebody must change how they work.

| Before | During | After |
|---|---|---|
| Measure today's value | Watch leading measures | Compare at 3, 6 and 12 months |
| Name a benefit owner in the business | Adjust | Learn, and correct the roadmap |

### Architecture risk

Write a risk as **cause, event, effect**. Then record owner, response, and initial and residual level. See [risk management](../06-Architecture-Techniques/03-readiness-and-risk.md).

Portfolio-level questions:

- Which one person, supplier or system would hurt most if lost?
- Which assumption do many projects share?
- Which risks are we accepting without having said so?

## 6. Architecture diagrams

```mermaid
flowchart LR
    CH["Change:<br/>product rules as data"] --> AB["Ability:<br/>managers configure"]
    AB --> OU["Outcome:<br/>shorter launch"]
    OU --> BE["Benefit:<br/>earlier income"]
    PR["Also needed:<br/>faster legal approval"] --> OU
    TR["Also needed:<br/>training"] --> AB
    AB -.->|"leading measure"| M1["Changes made<br/>without a developer"]
    OU -.->|"result measure"| M2["Weeks to launch"]
```

The *Also needed* boxes are often missing from technical plans. At Meridian, the first one decided the result.

## 7. Real-world enterprise example

### The programme in numbers

All figures are invented for teaching, in millions of euros.

| Work package | Cost |
|---|---|
| WP1 Platform foundation | 1.4 |
| WP2 Customer foundation | 2.1 |
| WP3 PolicyCore upgrade | 1.2 |
| WP4 Product configuration | 1.8 |
| WP5 Claims independence | 2.0 |
| WP6 Northway migration | 3.1 |
| WP7 Retirement | 0.9 |
| **Subtotal** | **12.5** |
| Contingency, about 15% | 1.9 |
| **Total** | **14.4** |

| Yearly effect after the target is reached | Amount | Certainty |
|---|---|---|
| Northway platform and support end | +2.2 | High |
| Old database and server costs end | +0.9 | High |
| Less manual entry and correction | +0.4 | Medium |
| New cloud and platform running cost | −1.1 | High |
| **Net saving** | **+2.4** | |
| Earlier product income | +1.9 | Low |
| **With growth** | **+4.3** | |

| Case | Years to pay back after the target |
|---|---|
| Savings only | 14.4 ÷ 2.4 = **6.0** |
| With growth | 14.4 ÷ 4.3 = **3.3** |

The CFO's first reaction was that six years is long. The architects did not raise the numbers. They added the row that was missing: *doing nothing*. Unsupported software, two motor platforms and rising specialist costs were estimated at 1.0 million more each year, together with a growing risk of a serious failure. The decision was to fund Transition 1 and to look at evidence before continuing.

### Letters: a small decision that changed twice

Meridian compared building and buying a letter service over five years. Amounts are in thousands of euros.

| | Build | Buy |
|---|---|---|
| At the start | 300 | 60 |
| Each year | 90 | 140 |
| Simple total | **750** | 760 |
| Discounted at 8% | 659 | **619** |
| With an exit cost of 80 in year 5 | **659** | 673 |

The answer changed with each assumption. The honest conclusion is that *cost does not decide this one*. Meridian bought the service, because its developers were needed for product configuration.

## 8. Java/Spring Boot implementation perspective

The calculation above, in code, so that you can test your own assumptions:

```java
record CostPlan(double start, double perYear, double exit) {

    /** Total in today's money. Yearly and exit costs are paid at the end of a year. */
    double presentCost(int years, double rate) {
        double total = start;
        for (int year = 1; year <= years; year++) {
            total += perYear / Math.pow(1 + rate, year);
        }
        return total + exit / Math.pow(1 + rate, years);
    }
}
```

Use `BigDecimal` for real accounting. For comparing options, whose inputs are estimates anyway, `double` is enough.

Costs that developers influence:

| Choice | Effect on cost |
|---|---|
| Memory requested by each JVM | Number of nodes |
| Log level and content | Monitoring bill, often a surprise |
| Queries without an index | Database size |
| Many small remote calls | Compute and delay |
| Test environments at night | Paying for sleep |

## 9. Azure/cloud implementation perspective

| Step | Azure option |
|---|---|
| Remove | Advisor, unattached disks, old snapshots |
| Reduce | Smaller sizes, autoscaling, schedules for non-production |
| Redesign | Serverless for irregular work, storage tiers |
| Commit | Reservations, savings plans |
| Show | Cost Management, tags for owner and product, budgets |

The FinOps approach makes each team responsible for its own use, with a small central group that helps. Show cost to the people who can change it.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Lower cost now or later | Immediate saving against lifetime cost |
| Count uncertain benefits or not | Attractive case against credibility |
| Reserve capacity or stay flexible | Price against freedom |
| Reduce a risk or accept it | Cost now against possible cost later |

## 11. Common mistakes

- Promising savings that need people to leave, without saying so.
- Adding certain and uncertain benefits.
- Forgetting parallel running and exit costs.
- Omitting the option of doing nothing.
- Measuring delivery, and never the benefit.
- Optimizing the bill for a system that should be switched off.

## 12. Best practices

- Show savings, growth and risk in separate rows.
- Let finance check the numbers *before* the meeting.
- Give ranges, and name the assumption that matters most.
- Give each benefit a business owner.
- Fund in steps, with evidence.
- Report disappointing results early and plainly.

## 13. Interview questions

1. **How do you justify architecture investment to a CFO?**
   Compare options, including doing nothing. Show certain savings first, growth separately, risks with likely effect, and a first step small enough to test the assumptions.
2. **Cloud cost is 40% above plan. What do you do?**
   Find which workloads and why. Compare with business volume. Remove waste, correct size, and then see whether the design is the cause. I also check the original estimate.
3. **A project delivered on time, but the benefit did not appear. Whose problem is it?**
   It is shared. I look for what else was needed, such as a process or skill. The benefit owner leads, and architecture should use the lesson to correct the roadmap.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. In which phase are work packages prioritized using business value, cost and risk?
   A) Phase B  B) Phase D  C) Phase F  D) Phase H
   **Answer: C.**
2. Which diagram relates change opportunities to their benefits?
   A) Benefits diagram
   B) Environments and Locations diagram
   C) Class diagram
   D) Data Lifecycle diagram
   **Answer: A.**
3. **Scenario.** After implementation, a key benefit has not been reached. What should the architect recommend?
   A) Declare success, because the system works
   B) Assess the cause through value realization and change management, and decide whether business, process or architecture change is needed
   C) Remove the goal
   D) Buy more servers
   **Best answer: B.**

## 15. Practical exercise

1. Write a one-page business case with three options, one of which is doing nothing.
2. Separate benefits by certainty.
3. Change your most doubtful assumption by 30%. Does the answer change?
4. Calculate the cost per business unit of one system.
5. For a finished project, compare the promised benefit with the real one.

**Check:** ask someone from finance to attack your case for ten minutes. Correct what they find.

## 16. Summary and key takeaways

- Doing nothing is an option with a cost.
- Keep certain and uncertain benefits apart.
- If small assumptions change the answer, decide on something else.
- Remove before you optimize.
- Benefits need an owner in the business.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*
- [FinOps Framework](https://www.finops.org/framework/)
- [Azure Well-Architected: Cost Optimization](https://learn.microsoft.com/azure/well-architected/cost-optimization/)
- This guide: [Deciding and planning](../06-Architecture-Techniques/04-deciding-and-planning.md)
