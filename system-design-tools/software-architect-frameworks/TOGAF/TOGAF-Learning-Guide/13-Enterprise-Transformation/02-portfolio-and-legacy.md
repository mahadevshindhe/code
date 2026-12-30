# Portfolio and Legacy Decisions

Previous: [From strategy to roadmap](01-strategy-to-roadmap.md) | [Module index](README.md) | Next: [Value, cost and risk](03-value-cost-and-risk.md)

## 1. Topic overview

This note covers decisions about many systems at once: **application portfolio rationalization**, **build or buy**, **legacy modernization** and **technology lifecycle management**.

## 2. Why it matters

In most enterprises, the largest part of the IT budget keeps existing systems running. Each unnecessary system uses money and attention that could support change. Yet systems are easily added and rarely removed, because adding has a sponsor and removing has only a reason.

## 3. Key concepts

- **Portfolio:** all applications, viewed together as investments.
- **Rationalization:** deciding what to keep, improve, move or remove.
- **Business fit:** how well an application supports the need.
- **Technical fit:** how healthy it is to run and change.
- **Legacy:** a system that still gives value, but is hard to change safely.
- **Total cost of ownership:** all costs over the lifetime, including leaving.

Legacy does not mean *old*. A three-year-old system without tests or owners can be more of a legacy than COBOL that has a skilled team.

## 4. TOGAF terminology

| Topic | Relation to TOGAF | Label |
|---|---|---|
| Application Portfolio catalog | An artifact of the Application Architecture | [TOGAF] |
| Technology Portfolio catalog | An artifact of the Technology Architecture | [TOGAF] |
| Standards lifecycle | Trial, active, deprecated, obsolete | [TOGAF] |
| Building block selection | Series Guide G248 | [Series Guide] |
| TIME model: Tolerate, Invest, Migrate, Eliminate | Created by Gartner | [Practice] |
| Pace layering | Created by Gartner | [Practice] |

## 5. Detailed explanation

### Rationalization in five steps

1. **List** applications with owner, users, cost and capability. Accept 80% accuracy at first.
2. **Score** business fit with *business* people, and technical fit with *technical* people.
3. **Place** them in the grid.
4. **Look for patterns:** two systems for one capability, or none.
5. **Decide**, with an owner, a date and money for removal.

| | Low technical fit | High technical fit |
|---|---|---|
| **High business fit** | **Migrate:** the value is real, the technology is a risk | **Invest** |
| **Low business fit** | **Eliminate** | **Tolerate:** cheap to keep, do not extend |

The grid begins a conversation. A system may be placed under *eliminate* and still be the only one that produces a legal report.

### Build or buy

| Question | Points to build | Points to buy |
|---|---|---|
| Does it make us different? | Yes | No |
| Does a good product exist? | No | Yes |
| Would we change our process to fit it? | No | Yes |
| Can we keep a team for years? | Yes | No |
| Do we need it quickly? | | Yes |
| Can we leave later? | | Only if data and interfaces are open |

There is a third option, **assemble**: buy or reuse common parts and build only what is special. It is often the best.

Costs that are forgotten:

| When building | When buying |
|---|---|
| Support for years | Integration |
| Security updates | Data migration |
| Replacing people who leave | Customization at each upgrade |
| Documentation, training | Price rise at renewal, and exit |

### Legacy modernization

First ask *what hurts*:

| Problem | First response |
|---|---|
| Unsupported runtime | Upgrade or isolate |
| Slow to change | Tests, automated release, then modules |
| Only one person understands it | Pair, record behaviour with tests |
| Cannot connect | Add an API or events at the edge |
| Structure blocks a goal | Separate the part that matters |
| Nothing hurts | Leave it, and watch the dates |

A complete rewrite looks attractive because the old problems are visible and the new ones are not. Prefer it only when the system is small, or when most of its behaviour is no longer wanted.

### Technology lifecycle

| Stage | Action |
|---|---|
| **Assess, trial** | Limited use, with a decision date |
| **Standard** | Use freely |
| **Contain** | No new use |
| **Retire** | Remove by a date |

Keep a calendar of support dates for runtimes, databases, frameworks and cloud services. Start planning well before the end. For a critical system, two years is not early.

## 6. Architecture diagrams

```mermaid
quadrantChart
    title Meridian applications, assessed in workshops
    x-axis Low technical fit --> High technical fit
    y-axis Low business fit --> High business fit
    quadrant-1 Invest
    quadrant-2 Migrate
    quadrant-3 Eliminate
    quadrant-4 Tolerate
    PolicyCore: [0.20, 0.85]
    ClaimsDesk: [0.30, 0.70]
    CustomerWeb: [0.18, 0.28]
    BrokerPortal: [0.75, 0.80]
    BillingHub: [0.62, 0.45]
    ReportMart: [0.35, 0.60]
    Northway Motor: [0.42, 0.40]
```

Positions are judgements from a workshop, not measurements.

## 7. Real-world enterprise example

### Meridian's surprise

The seven main applications were known. The survey found **34 more**: small databases, spreadsheets with macros and unused tools.

| Finding | Count | Action |
|---|---|---|
| Nobody uses it | 11 | Switched off after 30 days without access |
| Duplicates a main system | 9 | Users moved, then removed |
| Useful and small | 10 | Tolerated, with an owner |
| Critical and unknown | 4 | Moved to proper support |

One of the four was a spreadsheet on a single laptop. It calculated the amount reserved for large claims, and the finance report depended on it. No architecture diagram had ever shown it.

### Build or buy, three times

| Need | Decision | Reason |
|---|---|---|
| Customer matching | **Buy** the matching engine, build the review process | Matching is common. Meridian's review rules are not |
| Product configuration | **Build** | Central to G1, and it makes Meridian different |
| Letter creation | **Buy** as a service | Common need. See the cost comparison in the [next note](03-value-cost-and-risk.md) |

### Why PolicyCore was not rewritten

An estimate for a complete rewrite was 30 months. During that time every legal change would have been made twice. The architects also sampled the renewal rules. Of 212 rules, 48 no longer applied to any policy, and 9 were known to nobody. A rewrite would have copied the first group and missed the second.

## 8. Java/Spring Boot implementation perspective

### Is a Java system healthy?

| Sign | How to measure |
|---|---|
| Runtime supported | Version against vendor dates |
| Safe to change | Tests around important behaviour, change failure rate |
| Understood | More than two people changed it this year |
| Dependencies current | Age of libraries, known vulnerabilities |
| Repeatable release | Can a new person deploy it from the instructions? |

### Characterization tests

Before changing old code, record what it does *now*, including odd results:

```java
final class RenewalPremium {

    /** Old rule: rounds down to whole euros, then adds the fee. */
    static int calculate(double lastPremium, int claims) {
        double increased = lastPremium * (1 + 0.05 * claims);
        return (int) increased + 12;
    }
}
```

A new developer might "correct" the rounding. A test built from 5,000 real renewals would show the difference immediately. Then a *business* person can decide whether it is an error or a rule.

| Need | Tool |
|---|---|
| Runtime and framework upgrades | OpenRewrite |
| Structure analysis | jdeps, ArchUnit, jQAssistant |
| Record old behaviour | ApprovalTests |
| Find unused code | Usage logging in production for a complete business year |

The last row matters. Code that runs only at year-end looks unused in June.

## 9. Azure/cloud implementation perspective

| Need | Option |
|---|---|
| Discover servers and applications | Azure Migrate |
| Find unused resources | Azure Advisor, cost analysis, metrics |
| Service retirement dates | Azure Service Health and Azure Updates |
| Isolate an unsupported system | Separate network, private access, extra monitoring |

A cloud service also has a lifecycle, and *the provider* chooses its dates. Put them in the same calendar as your own.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| One system for each capability, or several | Low cost against local fit |
| Modernize or isolate | Lasting solution against quick risk reduction |
| Package or custom | Shared cost against exact fit |
| Early or late upgrade | Constant small effort against occasional large risk |

## 11. Common mistakes

- Making rationalization an IT exercise with no business owner.
- Scoring without checking use.
- Saving only on paper, because systems are never switched off.
- Customizing a package until it is custom software.
- Rewriting without knowing the present behaviour.
- Learning support dates from the auditor.

## 12. Best practices

- Name a person and a budget for each removal.
- Require one removal to be considered with each addition.
- Test the exit before you sign for a product.
- Record behaviour before you change it.
- Review lifecycle dates each quarter.

## 13. Interview questions

1. **How would you rationalize 400 applications?**
   Begin with cost, use and capability. Remove unused ones quickly to build trust. Then examine duplicate capabilities with business owners, and fund removals. I would report systems *switched off*, not systems analysed.
2. **When would you build something that you could buy?**
   When it is central to what makes the company different, or when products would force a worse process. I would still buy the common parts.
3. **How do you convince leaders to modernize a system that works?**
   With the cost of change, risk dates and blocked goals. If I cannot show any of these, perhaps it should be left alone.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which artifact lists the applications of an enterprise?
   A) Application Portfolio catalog
   B) Value Chain diagram
   C) Requirements catalog
   D) Process/Event/Control/Product catalog
   **Answer: A.**
2. Lifecycle status for standards mainly helps an organization to:
   A) Measure the performance of employees
   B) Know which technologies to use, avoid and replace
   C) Choose stakeholders
   D) Write principles
   **Answer: B.**
3. **Scenario.** Two divisions use different systems for the same capability. Each says its own is better. What should the architect do first?
   A) Choose the newer one
   B) Assess both against agreed business and technical criteria, with both divisions, including real differences in need
   C) Buy a third
   D) Leave both, because agreement is difficult
   **Best answer: B.**

## 15. Practical exercise

1. List 15 applications, with owner, cost and users.
2. Score business and technical fit with two different people.
3. Place them in the grid, and choose one to switch off.
4. Compare build and buy for one need, using the forgotten costs.
5. Create a calendar of ten support dates.

**Check:** has the application from step 3 actually been switched off three months later?

## 16. Summary and key takeaways

- Treat applications as investments with an end.
- Build what makes you different, and buy what is common.
- Ask what hurts before you modernize.
- Record old behaviour before you change it.
- Savings exist only when something is switched off.

## 17. Further reading and official references

- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Patterns of Legacy Displacement](https://martinfowler.com/articles/patterns-legacy-displacement/)
- [endoflife.date](https://endoflife.date/), a community list of support dates. Confirm with the vendor
