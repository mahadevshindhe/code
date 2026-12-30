# Moving a Java Application to Azure with the ADM

Previous: [Resilience, security and hybrid cloud](03-resilience-security-hybrid.md) | [Module index](README.md)

## 1. Topic overview

This note joins the parts. It explains the **cloud migration strategies** and then follows an enterprise Java application through every ADM phase.

## 2. Why it matters

Most migrations that fail do so for ordinary reasons: nobody knew all the dependencies, the old system was never switched off, or the application worked but cost twice as much. The ADM is a good defence because it asks about business, data, transition and governance, and not only about servers.

## 3. Key concepts

- **Wave:** a group of applications that move together.
- **Dependency:** anything the application needs, or that needs it.
- **Cutover:** the moment real use moves.
- **Point of no return:** after it, going back costs more than going forward.
- **Parallel running:** old and new both operate.

## 4. TOGAF terminology

| Migration idea | TOGAF element | Label |
|---|---|---|
| Wave plan | Implementation and Migration Plan | [TOGAF] |
| State between old and new | Transition Architecture | [TOGAF] |
| Migration factory, wave | Industry terms | [Practice] |
| The "R" strategies | Industry terms, not TOGAF | [Practice] |

## 5. Detailed explanation

### Migration strategies

| Strategy | Meaning | Typical Java example | Choose when |
|---|---|---|---|
| **Retire** | Switch off | Unused reporting tool | Nobody needs it |
| **Retain** | Leave for now | Vendor package | No benefit yet |
| **Rehost** | Move unchanged | Virtual machine with the same server | A date matters most |
| **Replatform** | Small changes | Application server to App Service or a container | Easy operational gain |
| **Refactor** | Improve code, same behaviour | Java 8 to 21, remove server-specific code | Long life ahead |
| **Rearchitect** | Change the structure | Separate Claims from the monolith | Structure blocks a goal |
| **Rebuild** | Write again | New self-service portal | Old one cannot meet the need |
| **Replace** | Buy | Standard HR service | It does not make you different |

Names vary between sources. Agree on *your* list. Ask *retire* first, because it is the cheapest migration of all.

### What makes Java applications difficult to move

| Finding | Why it matters |
|---|---|
| Server features: EJB, JNDI, distributed transactions | Need replacement |
| Files on local disk | Lost when a container restarts |
| Sessions in memory | Users lose work when an instance stops |
| Fixed addresses and passwords | Break, and are unsafe |
| Stored procedures | Business rules hidden in the database |
| Many small database calls | Very slow across a hybrid link |
| Libraries without support | May not run on a newer Java version |

## 6. Architecture diagrams

### Choosing a strategy

```mermaid
flowchart TB
    A{"Still needed?"} -->|"No"| R1["Retire"]
    A -->|"Yes"| B{"Makes the business<br/>different?"}
    B -->|"No"| C{"Good product<br/>available?"}
    C -->|"Yes"| R2["Replace"]
    C -->|"No"| D{"Structure blocks<br/>a goal?"}
    B -->|"Yes"| D
    D -->|"Yes"| R3["Rearchitect<br/>or rebuild"]
    D -->|"No"| E{"Unsupported or<br/>costly to run?"}
    E -->|"Yes"| R4["Refactor or<br/>replatform"]
    E -->|"No"| R5["Retain, or rehost<br/>if a date requires it"]
```

### The ADM as a migration path

```mermaid
flowchart LR
    P["Preliminary, A<br/>why and who"] --> B["B, C, D<br/>dependencies,<br/>target, gaps"]
    B --> E["E, F<br/>strategy, waves,<br/>transitions"]
    E --> G["G<br/>govern each<br/>release"]
    G --> H["H<br/>measure and<br/>learn"]
    H --> E
```

## 7. Real-world enterprise example

### Strategies across Meridian

| Application | Strategy | When |
|---|---|---|
| BrokerPortal | Refactor to a supported Spring Boot version, replatform to App Service | First, with WP1 |
| PolicyCore | Refactor its runtime, then shrink | WP3, and later packages |
| ClaimsDesk | Rearchitect | WP5 |
| CustomerWeb | Rebuild as self-service | WP2 and WP5 |
| ReportMart | Rehost the jobs, then move to a new source | After Transition 1 |
| Northway Motor | Migrate data, then retire | WP6, WP7 |
| BillingHub | Retain | |

### BrokerPortal through the ADM

BrokerPortal was chosen as the first real workload because it is useful, moderately simple and has a team that wants to learn. A failure would be noticed but would not stop the business.

| Phase | Question | Result |
|---|---|---|
| **Preliminary** | Which rules apply? | Existing principles, 11 guardrails |
| **A** | Why move it? | Test the platform with real users, remove an unsupported framework |
| **B** | Who is affected? | 600 brokers, who are busiest from 08:00 to 10:00 |
| **C, data** | What data does it hold? | Broker accounts and saved quotes. *Unexpected:* scanned identity documents on a local disk |
| **C, application** | What does it depend on? | PolicyCore's private API, an email server, one nightly job nobody remembered |
| **D** | What platform? | App Service in three zones, PostgreSQL, private link to PolicyCore |
| **E** | Which strategy? | Refactor and replatform. Not a redesign |
| **F** | When, and in what order? | 20 brokers, then 150, then all. Not in January |
| **G** | How do we check? | Guardrails, load test, access review |
| **H** | Was it worth it? | Releases from monthly to weekly. Cost 15% above estimate, because logs were kept too long |

The scanned documents changed the plan. They were personal data without encryption or retention rules. They moved to protected storage with a deletion date, and 70% were deleted, since the law no longer allowed keeping them. **A migration is a good time to stop carrying data you should not have.**

### Cutover plan

| Step | Go or stop measure | Way back |
|---|---|---|
| 1. Copy data, keep it updated | Counts and samples match | Delete the copy |
| 2. 20 brokers for one week | Errors below 0.5% | Send them to the old portal |
| 3. 150 brokers for one week | 95% of pages within 1 second | Same |
| 4. All brokers, 07:00 on a Tuesday | Same measures | Same, for two weeks |
| 5. Old portal read-only for 30 days | No use | Turn on again |
| 6. Delete, end licences | Owner signs | None. *Point of no return* |

Going back after step 2 needs new quotes to be copied to the old database. This copy was built and tested. Without it, "way back" would have meant "lose the quotes".

## 8. Java/Spring Boot implementation perspective

### Work order for an old Java application

1. Inventory: frameworks, server features, files, jobs, connections.
2. Tests around important behaviour, before you change it.
3. Upgrade Java and libraries in steps, for example 8, 17, then 21 or 25.
4. Move `javax` to `jakarta`, with Spring Boot 3 or later.
5. Move configuration and secrets out.
6. Move files and sessions out of the instance.
7. Add health checks, metrics and traces.
8. Package as an executable archive or image, and automate deployment.

OpenRewrite can automate much of steps 3 and 4. Review its changes as you would a colleague's.

### Finding server dependencies

```bash
grep -rlE 'import (javax|jakarta)\.(ejb|jms|resource)\b|InitialContext|UserTransaction' \
  --include='*.java' src
```

Every result is a question: *What replaces this?* Microsoft and others offer more complete assessment tools for Java applications.

### Where sessions go

| Choice | Effect |
|---|---|
| Stateless with tokens | Best for APIs |
| Spring Session with Redis | Few code changes in an older web application |
| Sticky sessions | Temporary only. An instance failure still loses work |

## 9. Azure/cloud implementation perspective

| Task | Azure option |
|---|---|
| Discover servers and dependencies | Azure Migrate |
| Assess Java code | Azure Migrate application and code assessment **[Verify]** current name |
| Oracle to PostgreSQL | Schema conversion with ora2pg, plus manual work on procedures |
| Copy data with little downtime | Azure Database Migration Service, or change data capture. Check support for your source |
| Move traffic in steps | App Service deployment slots, Front Door weights |
| Compare cost | Azure Pricing Calculator, Cost Management |

Azure Spring Apps, once a common target for Spring Boot, is being retired. Do not choose it for new work, and check the final date if you already use it **[Verify]**.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Move first or improve first | Quick exit against carrying old problems, at cloud prices |
| Small or large waves | Learning against speed |
| Change the database at the same time or later | One disruption against two risks at once |
| Parallel running, long or short | Safety against cost |

Prefer to change one large thing at a time. If you change the runtime, database and structure together and something fails, you will not know which one caused it.

## 11. Common mistakes

- Choosing one strategy for every application.
- Trusting an old dependency diagram.
- Moving an application without its data, or the opposite.
- Declaring success before the old system is off.
- Sizing the cloud like the old servers.
- Starting with the most critical system, or with one nobody cares about.

## 12. Best practices

- Discover dependencies from real traffic for at least one month-end.
- Choose a first workload that is useful and safe.
- Write the way back before the way forward.
- Rehearse with production-sized data.
- Put switching off in the plan and the budget.
- Compare actual with estimated cost after 30 and 90 days.

## 13. Interview questions

1. **How would you plan the migration of 200 applications?**
   Group them by business capability and dependency, retire what is unused, give each a strategy, prove the platform with one or two, then move in waves with a review after each.
2. **How does each ADM phase help?**
   A gives the reason. B to D find dependencies, targets and gaps. E and F choose strategies and transitions. G checks each release. H measures the result.
3. **When is rehosting right?**
   When a date dominates, such as the end of a data centre contract, or when the application will be retired soon. I plan what happens after.
4. **What would you do about business rules in stored procedures?**
   List them, find who understands them, write tests that record the behaviour, then decide which to move, keep or drop.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Where is the overall Implementation and Migration Strategy first developed?
   A) Phase A  B) Phase D  C) Phase E  D) Phase H
   **Answer: C.**
2. In which phase is the Implementation and Migration Plan finalized?
   A) Phase C  B) Phase F  C) Phase G  D) Preliminary Phase
   **Answer: B.**
3. **Scenario.** Halfway through a migration, a new law requires stricter data location rules. What should happen?
   A) Finish first, and look at the law later
   B) Assess the impact through requirements management and change control, and update the affected architecture and plan
   C) Restart the whole ADM without analysis
   D) Ask each team to decide alone
   **Best answer: B.**

## 15. Practical exercise

1. Choose one Java application. List its server features, files, sessions, jobs and connections.
2. Select a strategy with the decision diagram, and write why the second choice lost.
3. Complete the ten-row ADM table for it.
4. Write a cutover plan with measures and a way back.
5. Mark the point of no return.

**Check:** can you go back at each step *without losing data entered since*? If not, change the plan.

## 16. Summary and key takeaways

- Ask first whether the application is needed at all.
- Choose a strategy for each application.
- The ADM finds what a server inventory cannot.
- A way back that loses data is not a way back.
- A migration ends when the old system is off.

## 17. Further reading and official references

- [CAF: migration strategies](https://learn.microsoft.com/azure/cloud-adoption-framework/plan/select-cloud-migration-strategy)
- [Azure Migrate](https://learn.microsoft.com/azure/migrate/migrate-services-overview)
- [Java on Azure documentation](https://learn.microsoft.com/azure/developer/java/)
- [OpenRewrite](https://docs.openrewrite.org/)
- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220)
- This guide: [Phase E](../03-Architecture-Development-Method/Phase-E-Opportunities-Solutions/README.md) and [Phase F](../03-Architecture-Development-Method/Phase-F-Migration-Planning/README.md)
