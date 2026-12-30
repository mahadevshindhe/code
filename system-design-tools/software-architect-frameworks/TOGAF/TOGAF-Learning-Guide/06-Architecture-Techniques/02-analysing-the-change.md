# Analysing the Change

Previous: [Understanding the need](01-understanding-the-need.md) | [Module index](README.md) | Next: [Readiness and risk](03-readiness-and-risk.md)

## 1. Topic overview

Four techniques show what must change and how the parts must fit: **business capability assessment**, **gap analysis**, **architecture patterns** and **interoperability requirements**.

## 2. Why it matters

Modernizations rarely fail because of what the team planned. They fail because of what nobody listed: a report, a yearly job, an interface to a partner. Gap analysis exists to find the forgotten item *before* the old system is switched off.

## 3. Key concepts

| Technique | Question |
|---|---|
| **Capability assessment** | How well do we do this now, and how well must we? |
| **Gap analysis** | What is new, changed, kept or removed? |
| **Patterns** | Which known solution fits this context? |
| **Interoperability** | How closely must these parts work together? |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Capability Assessment | A deliverable covering business, IT and architecture maturity, and transformation readiness | [TOGAF] |
| Gap | A statement of difference between two states | [TOGAF] |
| Gap analysis matrix | A grid comparing baseline and target building blocks, with *New* and *Eliminated* | [TOGAF] |
| Pattern | An idea that has been useful in one practical context and will probably be useful in others | [TOGAF] |
| Interoperability | The ability to share information and services | [TOGAF] |

## 5. Detailed explanation

### Business capability assessment

Rate each important capability on several dimensions, not one overall score:

| Dimension | Question |
|---|---|
| People | Do we have enough people with the right skills? |
| Process | Is the work consistent and effective? |
| Information | Is the data available and trusted? |
| Technology | Does the system support the need? |

The *lowest* dimension usually limits the result. A new system does not help a capability held back by missing skills.

### Gap analysis, step by step

1. List baseline building blocks as rows, and add a final row called **New**.
2. List target building blocks as columns, and add a final column called **Eliminated**.
3. Where a block exists in both, mark it *included*, or describe the change.
4. A baseline block with no match in the target goes under *Eliminated*. Decide whether that was **intended or a mistake**.
5. A target block with no match in the baseline goes in the *New* row. It must be built, bought or obtained.

Step 4 is the point of the whole technique.

### Architecture patterns

A pattern description usually includes a name, problem, context, forces, solution and resulting context. **Forces** and **resulting context** matter most: they tell you when the pattern fits, and what new problems it brings.

| Pattern | Solves | Brings |
|---|---|---|
| Strangler fig | Risky full replacement | Two systems for a time |
| Anti-corruption layer | Old model spreading into the new | Translation code to maintain |
| Transactional outbox | Lost events | A publisher, and possible duplicates |
| Saga | Business steps across services | Compensation logic |
| Branch by abstraction | Large change inside one codebase | A temporary abstraction |

TOGAF describes how to use patterns, but it does not supply a catalogue of software patterns like these. **[Practice]**

### Interoperability requirements

"Integrated" can mean many things. TOGAF's guidance describes increasing degrees of information exchange **[TOGAF]**:

| Degree | Meaning (simplified) | Example |
|---|---|---|
| 1. Unstructured data exchange | People interpret it | Emailed document |
| 2. Structured data exchange | People interpret agreed formats, or handle parts by hand | Uploaded spreadsheet |
| 3. Seamless sharing of data | Systems exchange data through a common model | API or event |
| 4. Seamless sharing of information | Meaning is shared, and applications cooperate | Coordinated process across companies |

Agree the degree for each relationship. Higher degrees cost more, and not every relationship needs them.

Look at interoperability in three aspects: **business** (do the processes fit?), **information** (does the data mean the same?) and **technical** (can the systems connect?). Teams often solve the third and discover the second later.

## 6. Architecture diagrams

```mermaid
flowchart TB
    B["Each baseline item"] --> Q{"Is it in<br/>the target?"}
    Q -->|"Yes, same"| K["Keep"]
    Q -->|"Yes, different"| C["Change"]
    Q -->|"No"| I{"Did we intend<br/>to remove it?"}
    I -->|"Yes"| E["Eliminate<br/>with a retirement plan"]
    I -->|"No, forgotten"| F["Add to target"]
    T["Each target item<br/>with no baseline"] --> N["New: build,<br/>buy or obtain"]
```

## 7. Real-world enterprise example

### Capability assessment: Claims Intake

Scale 1 (poor) to 5 (excellent):

| Dimension | Now | Needed | Gap |
|---|---|---|---|
| People | 4 | 4 | 0 |
| Process | 2 | 4 | 2 |
| Information | 2 | 4 | 2 |
| Technology | 1 | 4 | 3 |

### Gap matrix: claims application functions

| Baseline ↓ / Target → | Online intake | Assessment | Claim events | Eliminated |
|---|---|---|---|---|
| **Phone intake screen** | Changed: calls the same service | | | |
| **Assessment screens** | | Included | | |
| **Nightly claims extract** | | | Replaced by events | |
| **Manual re-entry** | | | | Intended |
| **Yearly regulator file** | | | | **Not intended** |
| **New** | Build | | Build | |

The yearly regulator file was in no interview and no diagram. One scheduled job created it each February. Because the team insisted that every item in the baseline receive a decision, they found it. Had it been missed, nobody would have noticed until the legal deadline.

### Interoperability decisions

| Relationship | Degree | Reason |
|---|---|---|
| Claims and Policy | 3 | Automatic cover checks |
| Claims and repair garages | 2 | 300 small firms, with no capacity for APIs |
| Claims and the regulator | 2 | The file format is fixed by law |

Someone proposed an API for all garages. The assessment showed that most would not use it. A simple upload page met the need.

## 8. Java/Spring Boot implementation perspective

Gap analysis can be partly automated. Compare the scheduled jobs, endpoints or tables found in the old system with those that have a decision:

```java
final class GapAnalysis {

    record Result(Set<String> kept, Set<String> added,
                  Set<String> eliminated, Set<String> undecided) {}

    static Result compare(Set<String> baseline, Set<String> target,
                          Set<String> approvedRemovals) {
        Set<String> kept = new TreeSet<>(baseline);
        kept.retainAll(target);

        Set<String> added = new TreeSet<>(target);
        added.removeAll(baseline);

        Set<String> missing = new TreeSet<>(baseline);
        missing.removeAll(target);

        Set<String> eliminated = new TreeSet<>(missing);
        eliminated.retainAll(approvedRemovals);

        Set<String> undecided = new TreeSet<>(missing);
        undecided.removeAll(approvedRemovals);
        return new Result(kept, added, eliminated, undecided);
    }
}
```

Do not switch off the old system while `undecided` contains anything.

### Where to find the baseline of a Java monolith

| Look for | Finds |
|---|---|
| `@Scheduled`, Quartz tables, operating system schedules | Hidden jobs |
| Servlet mappings and controllers | Entry points |
| JMS listeners | Asynchronous work |
| Database triggers and stored procedures | Logic outside the code |
| Mail and file output code | Undocumented outputs |
| Access logs for 13 months | Yearly use |

Thirteen months covers a full year with some overlap.

## 9. Azure/cloud implementation perspective

| Technique | Cloud application |
|---|---|
| Gap analysis | Compare what the data centre provides *implicitly*: backup, batch scheduling, file shares, mail relay, certificates, time service |
| Interoperability | Plan identity, name resolution and network between cloud and on-premises |
| Patterns | The Azure Architecture Center publishes cloud design patterns with their trade-offs |
| Capability assessment | Include cloud operations as a capability, with its own skill gap |

Implicit services are the most common cloud gap. Nobody lists the mail relay until messages stop arriving.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Detailed or high-level gap list | Fewer surprises against longer analysis. Go deep where removal is irreversible |
| Known pattern or custom design | Proven and familiar against an exact fit |
| Higher degree of interoperability | Automation against cost and mutual dependence |
| Assess all capabilities or those in scope | Better comparison against speed |

## 11. Common mistakes

- Listing only new items, and forgetting eliminated ones.
- Accepting "not used" without evidence.
- Observing usage for one month only.
- Applying a pattern because it is popular.
- Solving technical connection and ignoring different meanings.
- Giving one overall score that hides the real weakness.

## 12. Best practices

- Require a decision for every baseline item.
- Confirm removals with a named business owner.
- Switch off suspected unused items reversibly first, and wait.
- Record which pattern was used and which forces justified it.
- Ask, "What does this field mean to you?" on both sides of an interface.

## 13. Interview questions

1. **How do you do gap analysis?**
   Compare baseline and target item by item. Classify each as kept, changed, new or eliminated. Then challenge every elimination, because accidental ones cause the greatest harm.
2. **How do you know that a legacy feature is unused?**
   Use logs over a full business cycle, ask the owner, disable it reversibly, wait, and only then remove it.
3. **How do you choose an architecture pattern?**
   Match its context and forces to my problem, consider the new problems it brings, and prefer something simpler if that is enough.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. In a gap analysis matrix, a baseline building block missing from the target should be:
   A) Ignored
   B) Reviewed to decide whether it was intentionally or accidentally eliminated
   C) Always added to the target
   D) Moved to the *New* row
   **Answer: B.**
2. In the *New* row, a target building block with no baseline match indicates:
   A) An error in the matrix
   B) Something to be developed or procured
   C) An item to be removed
   D) A stakeholder conflict
   **Answer: B.**
3. **Scenario.** Two merging companies both use the word "client", with different meanings. Their systems already exchange files successfully. Reports are wrong. What type of interoperability is missing?
   A) Technical  B) Information  C) None  D) Network
   **Best answer: B.** The exchange works, but the meaning is not shared.

## 15. Practical exercise

1. Assess one capability on the four dimensions. Which limits it most?
2. List 15 functions of an existing system, using code and logs as well as interviews.
3. Build a gap matrix against a planned replacement.
4. For each eliminated item, name the person who approved it.
5. Choose the degree of interoperability for three interfaces, with reasons.

**Check:** if step 2 produced no surprise, look again at schedules and stored procedures.

## 16. Summary and key takeaways

- The *Eliminated* column is the most valuable part of a gap matrix.
- The weakest dimension limits a capability.
- A pattern brings new problems as well as a solution.
- Shared connection is not shared meaning.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*
- [Business Capabilities, Version 2 (G211)](https://publications.opengroup.org/guides/togaf/g211)
- [Business Capability Planning (G233)](https://publications.opengroup.org/guides/togaf/g233)
- [Azure cloud design patterns](https://learn.microsoft.com/azure/architecture/patterns/)
