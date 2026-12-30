# Readiness and Risk

Previous: [Analysing the change](02-analysing-the-change.md) | [Module index](README.md) | Next: [Deciding and planning](04-deciding-and-planning.md)

## 1. Topic overview

**Business Transformation Readiness Assessment** asks whether the organization can carry out and absorb the change. **Risk management** asks what could go wrong and what to do about it. The first examines the organization, and the second examines uncertainty.

## 2. Why it matters

A strong design still fails in an organization that is not ready for it. Architects often see the signs early, such as an absent sponsor or exhausted teams, but treat them as somebody else's subject. These techniques give you a neutral way to raise them.

## 3. Key concepts

- **Readiness factor:** a condition that change depends on, such as funding or leadership.
- **Initial risk:** the level before any action.
- **Mitigation:** action that lowers likelihood or effect.
- **Residual risk:** the level that remains afterwards.
- **Risk owner:** the person who accepts the residual risk.

A **risk** may happen. An **issue** has happened. An **assumption** is something you treat as true and have not confirmed.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Business Transformation Readiness Assessment | A technique for evaluating an organization's readiness to undergo change | [TOGAF] |
| Readiness factor | An element that affects successful transformation | [TOGAF] |
| Initial level of risk | Risk before mitigation | [TOGAF] |
| Residual level of risk | Risk after mitigation | [TOGAF] |
| Risk appetite | How much risk an organization is willing to accept | [Practice] |

## 5. Detailed explanation

### Readiness factors

TOGAF lists factors such as these **[TOGAF]**:

| Factor | A direct question |
|---|---|
| Vision | Can managers explain the aim in the same way? |
| Desire, willingness and resolve | Will people continue when it becomes difficult? |
| Need | Is there a clear reason to change? |
| Business case | Do the benefits justify the cost? |
| Funding | Is the money really committed? |
| Sponsorship and leadership | Does the sponsor give time as well as approval? |
| Governance | Can decisions be made quickly? |
| Accountability | Does each result have one owner? |
| Workable approach and execution model | Is there a realistic way of working? |
| IT capacity to execute | Are there enough skilled people in IT? |
| Enterprise capacity to execute | Can the business take part, beyond its daily work? |
| Enterprise ability to implement and operate | Can we run the result afterwards? |

For each factor, assess three things: how **urgent** it is, the current **readiness**, and how **difficult** it is to improve.

An urgent factor that is weak and easy to fix is where to start. One that is urgent, weak and difficult may change the target itself.

### Risk management process

1. **Classify** the risk.
2. **Identify** it.
3. Make an **initial assessment**.
4. **Mitigate**, and assess the residual level.
5. **Monitor** it.

### Assessing the level

TOGAF's example scheme combines effect and frequency **[TOGAF]**:

| Effect | Meaning (simplified) |
|---|---|
| Catastrophic | Could threaten the organization's survival |
| Critical | Serious loss |
| Marginal | Noticeable, but limited |
| Negligible | Minor |

Frequency runs through *frequent*, *likely*, *occasional*, *seldom* and *unlikely*. The combined level is *extremely high*, *high*, *moderate* or *low*. An organization that already has a risk scale should use its own.

### Writing a clear risk

> **Because** [cause], **there is a risk that** [event], **which would lead to** [effect].

"Data migration" is a topic, not a risk. "Because Northway records lack birth dates, there is a risk that customers are matched to the wrong person, which would lead to a privacy breach" can be acted on.

### Responses

| Response | Example |
|---|---|
| Avoid | Remove the feature from scope |
| Reduce | Test with a sample first |
| Transfer | Insurance or a supplier contract |
| Accept | Record it, with an owner |

Transferring cost does not transfer responsibility. If a supplier loses customer data, customers will still hold you accountable.

## 6. Architecture diagrams

```mermaid
flowchart LR
    I["Identify<br/>cause, event, effect"] --> A["Initial level"]
    A --> D{"Acceptable?"}
    D -->|"Yes"| AC["Accept<br/>named owner"]
    D -->|"No"| M["Mitigate"]
    M --> R["Residual level"]
    R --> E{"Acceptable?"}
    E -->|"Yes"| AC
    E -->|"No"| X["Change the plan<br/>or escalate"]
    AC --> W["Monitor<br/>warning sign"]
    W -->|"sign appears"| A
```

## 7. Real-world enterprise example

### Meridian's readiness, before WP4 and WP5

| Factor | Urgency | Readiness | Difficulty to fix | Finding |
|---|---|---|---|---|
| Vision | High | Good | None | Managers describe it consistently |
| Sponsorship | High | Good | None | COO attends every review |
| Funding | High | Fair | Easy | Approved to Transition 1 only |
| IT capacity | High | **Low** | Moderate | Two people understand PolicyCore |
| Enterprise capacity | High | **Low** | Moderate | Claims staff are also training new colleagues |
| Ability to operate | Medium | Fair | Moderate | No night support for the new platform |

The plan changed in three ways: a paid knowledge-transfer period, temporary staff for Claims, and a support agreement before the first Tier 1 release. None of these was technical. The steering group later said they contributed more than any design choice.

### Risk register extract

| Risk | Initial | Mitigation | Residual | Owner | Warning sign |
|---|---|---|---|---|---|
| Because Northway records lack birth dates, customers may be matched wrongly, leading to a privacy breach | Extremely high | Merge only high-confidence matches. Review the rest | Moderate | Head of Customer Service | Sample error rate above 0.5% |
| Because two people know PolicyCore, one leaving could stop WP2 | High | Pair work, recorded walkthroughs, retention agreement | Moderate | CIO | Either takes extended leave |
| Because cover events may be delayed, valid claims may wait | High | Manual review after 15 minutes | Low | Head of Claims | Review queue over 50 |

### The uncomfortable one

An architect wrote: "Because the Northway managing director has not agreed to the retirement, WP6 may be stopped after money has been spent." It was politically difficult to put in writing, but it led to an early conversation. The result was a formal agreement on classic-car cover, which became a requirement. Had it stayed unspoken, WP6 would probably have failed in its first month.

## 8. Java/Spring Boot implementation perspective

Typical risks in a Java modernization:

| Risk | Early test |
|---|---|
| Rules exist only in PolicyCore code | Characterization tests that record present behaviour |
| New calculation differs from the old | Run both, and compare the results |
| Library does not support the new Java version | Trial upgrade in the first two weeks |
| Performance falls after a split | Load test the first extracted slice |

**Running both in parallel** is one of the strongest mitigations:

```java
final class PremiumComparison {

    private final BigDecimal tolerance;

    PremiumComparison(BigDecimal tolerance) {
        this.tolerance = tolerance;
    }

    /** The old result stays authoritative until differences are explained. */
    BigDecimal choose(BigDecimal oldPremium, Supplier<BigDecimal> newCalculation,
                      Consumer<String> report) {
        try {
            BigDecimal newPremium = newCalculation.get();
            BigDecimal difference = oldPremium.subtract(newPremium).abs();
            if (difference.compareTo(tolerance) > 0) {
                report.accept("Premium differs: old=" + oldPremium + ", new=" + newPremium);
            }
        } catch (RuntimeException e) {
            report.accept("New calculation failed: " + e.getMessage());
        }
        return oldPremium;
    }
}
```

A failure in the new code cannot affect a customer. This is safe only when the new calculation has **no side effects**. Do not run a payment twice to compare the results. Avoid personal data in the report.

## 9. Azure/cloud implementation perspective

| Cloud risk | Possible mitigation |
|---|---|
| Cost grows without notice | Budgets, alerts, ownership tags |
| Exposed by mistake | Azure Policy, private endpoints |
| Regional failure | Tested recovery in another region |
| Service retired by the provider | Follow notices, plan yearly upgrades |
| Skills shortage | Training before launch, temporary partner |
| Difficult exit | Record exit cost, keep data export tested |

Readiness for cloud includes finance and support. A team that can deploy in minutes but has nobody on call is not ready for a Tier 1 service.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Continue when readiness is low | Keeps momentum, but raises the chance of failure |
| Delay to improve readiness | Better foundation, but cost of delay |
| Number scores or words | Easy to sort, but may suggest false precision |
| Long or short risk list | Complete against useful. Give attention to the top ten |

## 11. Common mistakes

- Completing the readiness assessment and changing nothing.
- Listing topics instead of risks.
- Giving the project manager every risk.
- Showing only residual risk, which hides how much depends on the mitigation.
- Omitting political or personal risks that everybody knows about.
- Reviewing the register only at the start.

## 12. Best practices

- Ask several levels of the organization, since managers and staff often rate readiness differently.
- Give each significant risk a warning sign.
- Test the riskiest assumption first.
- Let the business owner accept business risk.
- Close risks that have passed.
- Describe sensitive risks as conditions, not as faults in a person.

## 13. Interview questions

1. **How do you assess whether an organization is ready for a transformation?**
   Look at vision, sponsorship, funding, capacity, governance and ability to operate. Compare opinions from different levels, then act on the urgent and weak factors.
2. **Tell me about a risk you identified early.**
   State the cause, event and effect. Explain what you tested, what changed and what remained.
3. **Who should accept a risk?**
   The person who owns the consequence and has the authority. Architects explain and recommend. They should not silently accept business risk.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. The level of risk that remains after mitigation is called:
   A) Initial risk  B) Residual risk  C) Readiness  D) Impact
   **Answer: B.**
2. The Business Transformation Readiness Assessment mainly evaluates:
   A) Server capacity
   B) The organization's readiness to undergo change
   C) Source code quality
   D) Vendor finances
   **Answer: B.**
3. **Scenario.** The assessment shows strong vision and funding, but very low capacity in the business units that must take part. The sponsor wants to begin at once. What is the best advice?
   A) Begin, since funding is available
   B) Present the finding, propose actions such as extra staff or smaller steps, and reflect them in the plan
   C) Cancel the transformation
   D) Assign the work to IT only
   **Best answer: B.**

## 15. Practical exercise

1. Rate the twelve factors for a real programme. Ask one manager and one team member to do the same.
2. Compare the answers. Discuss the largest difference.
3. Rewrite three entries from an existing risk list as *because, there is a risk that, which would lead to*.
4. Add a warning sign and an owner to each.
5. Name the risk that nobody mentions, and find a neutral way to write it.

**Check:** can each owner tell you, without looking, that they own the risk?

## 16. Summary and key takeaways

- Readiness concerns the organization. Risk concerns uncertainty.
- State the cause, event and effect.
- Show initial *and* residual levels.
- An assessment that changes nothing has no value.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*
- [Integrating Risk and Security within a TOGAF Enterprise Architecture (G152)](https://publications.opengroup.org/guides/togaf/g152)
- [Digital Technology Adoption: Readiness Assessment and Roadmap (G212)](https://publications.opengroup.org/guides/togaf/g212)
