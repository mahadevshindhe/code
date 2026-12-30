# Deciding and Planning

Previous: [Readiness and risk](03-readiness-and-risk.md) | [Module index](README.md)

## 1. Topic overview

Three techniques turn analysis into action: **trade-off analysis** selects between options, **architecture partitioning** divides the work, and **migration planning** puts change in a safe order.

## 2. Why it matters

There is rarely a perfect option. Good architects make the cost of each choice visible, so that the right people can decide knowingly. The same decision, badly explained, will be reopened every few months.

## 3. Key concepts

- **Constraint:** a condition an option must meet. If it fails, it is out.
- **Criterion:** a quality on which options are compared.
- **Weight:** how much a criterion matters.
- **Sensitivity:** whether the answer changes when the weights change a little.
- **Partition:** a part of the architecture with its own scope and owner.

**Check constraints first, and score afterwards.** An average can hide a failure that is not acceptable.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture alternatives and trade-offs | A technique for developing and comparing options with stakeholders | [TOGAF], covered in the 10th Edition's *ADM Techniques* **[Verify]** |
| Architecture partitioning | Dividing the architecture so that it can be developed and governed by different teams | [TOGAF] |
| Implementation Factor catalog | Factors that affect the migration plan, such as risks, assumptions and dependencies | [TOGAF] |
| Consolidated Gaps, Solutions and Dependencies matrix | Groups gaps, with possible solutions and dependencies | [TOGAF] |
| Architecture Definition Increments table | Shows what each transition will deliver | [TOGAF] |
| Transition Architecture State Evolution table | Shows how building blocks change across transitions | [TOGAF] |

## 5. Detailed explanation

### Trade-off analysis

1. State the decision, and who will make it.
2. List the constraints.
3. Create at least three real options, including "do nothing" or "keep it simple".
4. Remove options that fail a constraint.
5. Agree the criteria and weights **before** scoring.
6. Score with evidence.
7. Test the sensitivity.
8. Recommend, and record the reasons and the conditions for review.

If you set the weights after seeing the scores, you are justifying a choice you already made.

### Architecture partitioning

You partition because one team cannot develop the whole architecture, or because different parts change at different speeds. Common ways to divide:

| By | Example | Watch for |
|---|---|---|
| Business area | Policy, Claims | Shared capabilities between areas |
| Domain | Data, Technology | Poor links between domains |
| Level of detail | Strategic, segment, capability | Conflicts between levels |
| Time | Transition 1, target | Different assumptions |

Every partition needs an **owner**, a **boundary**, the **rules it inherits** and a **way to resolve conflicts** with its neighbours. The boundaries need more attention than the contents, because problems appear there.

### Migration planning techniques

| Technique | Use it to |
|---|---|
| Implementation Factor catalog | Collect everything that influences the order |
| Consolidated gaps matrix | Turn gaps into packages |
| Increments table | Show what each transition delivers |
| State evolution table | Follow each building block over time |
| Business value assessment | Compare packages by value and risk |

The last three are easy for business readers to understand, so they are useful in planning meetings.

## 6. Architecture diagrams

```mermaid
flowchart TB
    Q["Decision and<br/>decision-maker"] --> O["At least three<br/>real options"]
    O --> K{"Meets every<br/>constraint?"}
    K -->|No| X["Remove, and<br/>record why"]
    K -->|Yes| S["Score against<br/>agreed criteria"]
    S --> T{"Same answer when<br/>weights change?"}
    T -->|Yes| R["Recommend"]
    T -->|No| H["Discuss what<br/>matters most"]
    H --> R
    R --> D["Record in an ADR"]
```

## 7. Real-world enterprise example

### Trade-off: how to move Northway's policies

**Options**
- **A.** Move all policies in one weekend.
- **B.** Move in groups, by product and region.
- **C.** Keep both systems, with one combined view on top.

**Scores**, from 1 (poor) to 5 (good). For risk and cost, a high score means low risk or low cost.

| Criterion | Weight | A: one weekend | B: groups | C: keep both |
|---|---|---|---|---|
| Low risk to customers | 30% | 1 | 4 | 5 |
| Business value | 25% | 5 | 4 | 2 |
| Low cost | 20% | 4 | 3 | 2 |
| Speed | 15% | 5 | 2 | 4 |
| Simple to operate | 10% | 4 | 3 | 1 |
| **Weighted total** | | **3.50** | **3.40** | **3.10** |

**The highest score was the wrong choice.** Two further checks showed why:

1. **Constraint.** The board had stated that no customer may be without confirmed cover. Option A had no tested way back if the weekend failed. It should have been removed before scoring.
2. **Sensitivity.** When the weight of risk rose to 40% and value fell to 15%, A fell to 3.10, while B and C tied at 3.40.

The tie was settled by the goal, not by the numbers. Option C keeps two motor operations forever, so it never delivers the single operation agreed in Phase B. Meridian chose B. The score table was still useful: it showed that B would be slower, so the sponsor accepted that openly.

### Partitions

| Partition | Owner | Inherits | Shared boundary |
|---|---|---|---|
| Enterprise | Central EA team | Company strategy | Principles, identifiers, platform |
| Policy and Product | Policy domain architect | Enterprise rules | Policy events |
| Claims | Claims domain architect | Enterprise rules | Cover and customer events |
| Platform | Platform architect | Enterprise rules | Service tiers |

One gap appeared at once: *nobody* owned the format of events that crossed domains. It was assigned to the central team, with a representative from each domain.

### State evolution table

| Building block | Baseline | Transition 1 | Transition 2 | Target |
|---|---|---|---|---|
| Customer record | Four partial copies | Customer Service, copied to PolicyCore | Same | Customer Service only |
| Product rules | In code | In code | Product Service | Product Service |
| Claims data | Shared Oracle | Shared Oracle | Claims database | Claims database |
| Motor policies | Two systems | Two systems | Two systems | One system |
| PolicyCore runtime | Unsupported | Supported | Supported | Supported, reduced |

Read **across** for the story of one block. Read **down** to see everything true at one moment. The second reading showed that Transition 1 still had claims in the shared database, so the database account for ClaimsDesk had to stay until Transition 2.

## 8. Java/Spring Boot implementation perspective

Test sensitivity with a few lines instead of arguing about weights:

```java
final class TradeOff {

    /** Weights must add up to 100. Scores run from 1 to 5. */
    static BigDecimal total(int[] weights, int[] scores) {
        if (weights.length != scores.length) {
            throw new IllegalArgumentException("One score is needed for each weight");
        }
        if (IntStream.of(weights).sum() != 100) {
            throw new IllegalArgumentException("Weights must add up to 100");
        }
        int sum = IntStream.range(0, weights.length)
                .map(i -> weights[i] * scores[i])
                .sum();
        return BigDecimal.valueOf(sum, 2);
    }
}
```

If a small change of weight changes the winner, the options are nearly equal. Then choose the one that is **easier to reverse**.

### Common trade-offs for Java teams

| Choice | Main question |
|---|---|
| Virtual threads or reactive | Do you need streaming with backpressure, or simply many waiting calls? |
| JPA or plain SQL | Complex object changes, or mainly queries and bulk work? |
| Native image or JVM | Is startup time worth longer builds and library limits? |
| Orchestration or choreography | Must the business see and control the flow? |

## 9. Azure/cloud implementation perspective

| Topic | Advice |
|---|---|
| Comparing services | Include operating effort and exit cost, not only price |
| Constraints | Check region, compliance and quotas before scoring |
| Partitioning | Let subscriptions follow architecture ownership |
| Migration order | Move groups of applications that communicate heavily together |

Splitting two "chatty" systems between the cloud and a data centre adds delay to every call. Use dependency data to choose the groups.

## 10. Architecture decisions and trade-offs

About the techniques themselves:

| Decision | Trade-off |
|---|---|
| Weighted scores or discussion | Visible reasoning against false precision |
| Many criteria or few | Complete against clear. Five to seven are usually enough **[Practice]** |
| Large or small partitions | Fewer boundaries against clearer ownership |
| Detailed plan now or later | Confidence against wasted work |

For a small, reversible decision, skip the table. Choose, write two sentences, and continue.

## 11. Common mistakes

- Comparing one real option with two weak ones.
- Letting an average hide an unacceptable result.
- Adjusting weights until the favourite wins.
- Scoring alone.
- Partitioning without deciding who owns the boundary.
- Leaving out the cost of doing nothing.

## 12. Best practices

- Separate constraints from criteria.
- Agree weights before discussing options.
- State what you give up, not only what you gain.
- Choose the reversible option when scores are close.
- Record when the decision should be reviewed.
- Use the state evolution table to check that each transition is consistent.

## 13. Interview questions

1. **How do you make a difficult architecture decision?**
   Define the decision-maker, constraints and real options. Remove those that fail, compare the rest with evidence, test the sensitivity, and record the reasons and conditions for change.
2. **The scoring shows one option, but your experience prefers another. What do you do?**
   Find out what the table does not include. It may be a missing criterion or constraint, or it may be my own bias. I make it explicit before recommending.
3. **How do you divide architecture work between teams?**
   Usually by business area, with a small enterprise layer for shared rules. I give every boundary an owner and a way to settle conflicts.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which technique shows how building blocks change across Transition Architectures?
   A) Stakeholder map
   B) Transition Architecture State Evolution table
   C) Principles catalog
   D) Compliance review checklist
   **Answer: B.**
2. A main reason for partitioning an architecture is to:
   A) Reduce the number of stakeholders
   B) Allow different teams to develop and govern parts of it
   C) Avoid governance
   D) Eliminate Transition Architectures
   **Answer: B.**
3. **Scenario.** Two architecture teams have defined different targets for the same customer data. Both have been approved locally. What is the best action?
   A) Allow both, and integrate later
   B) Clarify the partition boundary and ownership, then resolve the conflict through architecture governance
   C) Choose the target finished first
   D) Merge the teams
   **Best answer: B.**

## 15. Practical exercise

1. Choose a real decision with at least three options.
2. Separate constraints from criteria. Did any option fail?
3. Agree weights with two other people before scoring.
4. Raise and lower the top weight by 10 points. Does the winner change?
5. Build a state evolution table with five building blocks and two transitions. Read it down as well as across.

**Check:** what does the recommended option make *worse*? If you cannot answer, the analysis is not finished.

## 16. Summary and key takeaways

- Constraints come before scores.
- A total supports judgement, but does not replace it.
- Partition boundaries need owners.
- State tables show whether each transition really works.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques* and *Applying the ADM*
- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- This guide: [Phase E](../03-Architecture-Development-Method/Phase-E-Opportunities-Solutions/README.md) and [Phase F](../03-Architecture-Development-Method/Phase-F-Migration-Planning/README.md)
