# Managing Reusable Assets

Previous: [The Enterprise Continuum](02-enterprise-continuum.md) | [Module index](README.md)

## 1. Topic overview

This note explains how architects find, create, support and retire reusable architecture assets, such as patterns, templates, building blocks and shared services.

## 2. Why it matters

Reuse is one of the oldest promises of Enterprise Architecture, and one of the most often broken. Assets are published, announced and forgotten. The reason is usually not technical. Reusing something means *depending on other people*, so teams need a good reason to accept that.

## 3. Key concepts

| Kind of reuse | Example | Dependence between teams |
|---|---|---|
| **Knowledge** | Pattern, ADR, checklist | None |
| **Copy** | Project template | None after copying |
| **Library** | Spring Boot starter | Version upgrades |
| **Service** | Shared notification service | Constant, at runtime |

The further down the table, the greater the saving *and* the dependence. Choose the lowest dependence that gives the benefit.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Building block | A potentially reusable component of enterprise capability | [TOGAF] |
| Reference Library | The repository part that holds reusable reference material | [TOGAF] |
| Reference architecture | A proven design used as a starting point | [Practice] |
| Paved road, golden path | A supported standard route for teams | [Practice] |
| Inner source | Using open-source ways of working within a company | [Practice] |

## 5. Detailed explanation

### The life of an asset

1. **Notice** that two or more teams have the same need.
2. **Extract** the common part from something that already works.
3. **Prove** it with a second team.
4. **Publish** it, with an owner, examples and a support promise.
5. **Support** and improve it.
6. **Retire** it, with notice and a way forward.

Skipping step 3 is the most common reason for unused assets.

### What a reusable asset needs

| Element | Why |
|---|---|
| Clear purpose, and when *not* to use it | People can choose quickly |
| Working example | Faster than documentation |
| Named owner | Someone will answer |
| Version and change notes | Upgrades can be planned |
| Support promise | Teams can depend on it |
| Way to contribute | It improves with use |

### Should this be shared?

| Question | Points to sharing | Points to separate copies |
|---|---|---|
| Is the need really the same? | Yes, including the reasons for change | It only looks similar today |
| How often will it change? | Rarely | Often, differently for each team |
| What if it is wrong? | One correction helps all | One error harms all |
| Is there an owner with time? | Yes | No |

Some duplication is cheaper than the wrong shared component. Two pieces of code that look alike but change for different reasons should stay apart.

### Encouraging use

| Works | Rarely works |
|---|---|
| It is the fastest way to finish the task | A policy that demands it |
| Good examples and quick help | A presentation |
| Early users helped to shape it | Built in isolation |
| Easy to leave if it does not fit | Closed and all-inclusive |

### Measuring

Measure **teams using it**, **time saved** and **share on a current version**. Do not measure the number of assets published, because that rewards producing things nobody wants.

## 6. Architecture diagrams

```mermaid
flowchart LR
    N["Need appears<br/>in a second team"] --> X["Extract from<br/>working code"]
    X --> P{"Second team<br/>successful?"}
    P -->|"No"| L["Leave separate"]
    P -->|"Yes"| U["Publish with owner<br/>and example"]
    U --> S["Support and<br/>improve"]
    S --> Q{"Still used and<br/>useful?"}
    Q -->|"Yes"| S
    Q -->|"No"| R["Retire with notice"]
```

## 7. Real-world enterprise example

### Meridian's reference library after one year

| Asset | Kind | Teams using it | Outcome |
|---|---|---|---|
| Service template | Copy | 14 | New service in production in two days, from four weeks |
| Web starter: security, errors, tracing | Library | 16 | Supported |
| Outbox pattern with example | Knowledge | 6 | Each team adapted it |
| Idempotency library | Library | 5 | Extracted from Claims |
| Shared customer model library | Library | 7, then 0 | **Withdrawn** |
| Document storage service | Service | 4 | Supported |

### Why the customer model library was withdrawn

It looked like an obvious candidate, since seven services had a `Customer` class. In practice:

- Claims needed a contact address, and Policy needed a risk address.
- Each new field needed agreement from seven teams.
- One release of the library caused seven releases of services.

The classes had the same *name* but different *meanings* and reasons to change. The library was replaced with an agreed **event contract**. Each service then kept its own small model.

### Why the service template succeeded

Nobody was required to use it. It provided a pipeline, monitoring, security and a tested deployment on the first day, and it passed the standards checks automatically. The easy way and the correct way were the same.

## 8. Java/Spring Boot implementation perspective

A good shared starter gives a sensible default and lets a team replace it:

```java
/** Limits for calls to other services. */
public record RemoteCallLimits(Duration connect, Duration response) {}
```

```java
@AutoConfiguration
public class RemoteCallAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    RemoteCallLimits standardRemoteCallLimits() {
        return new RemoteCallLimits(Duration.ofSeconds(1), Duration.ofSeconds(3));
    }
}
```

`@ConditionalOnMissingBean` is the technical form of a good governance idea: *a safe default, with room for a justified exception*. If a team defines its own `RemoteCallLimits`, the starter steps aside.

To activate it, list the class in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.

### Advice for shared libraries

- Keep them small, with one purpose each.
- Include technical concerns, and avoid business concepts.
- Limit the dependencies you bring, since every user receives them.
- Support the current and previous version, and say when support ends.
- Automate upgrades, for example with OpenRewrite recipes and dependency update tools.

## 9. Azure/cloud implementation perspective

| Asset | Reuse form |
|---|---|
| Infrastructure modules | Bicep or Terraform, with versions |
| Landing zone | Automated creation of subscriptions |
| Policy set | Assigned at management group level |
| Pipeline templates | Shared, with versions |
| Container base image | Maintained, scanned and rebuilt often |

Use versions for shared infrastructure modules exactly as for code. A change without a version that affects every environment at once is a serious risk.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Shared service | One implementation, quick correction | Runtime dependence, needs a team |
| Shared library | No network call | Several versions in use |
| Template to copy | Teams remain independent | Later improvements do not arrive |
| Pattern only | Complete freedom | Repeated work and variation |

Templates and libraries work well together: the template sets up the project, and the library carries the parts that must be updated.

## 11. Common mistakes

- Building for reuse before any second need.
- Sharing business models between domains.
- Publishing without an owner.
- Forcing upgrades with no migration help.
- Counting published assets as success.
- Keeping unused assets because of the effort already spent.

## 12. Best practices

- Extract from working solutions.
- Ask the second user to help with the design.
- Write "when not to use this" first.
- Make adoption quicker than building.
- Allow a justified way out.
- Review usage each quarter, and withdraw openly.

## 13. Interview questions

1. **How do you promote reuse across teams?**
   Find repeated needs, extract something proven, make it the fastest option, give it support and measure its use. I avoid mandates except for security and legal needs.
2. **When is duplication better than reuse?**
   When the needs change for different reasons, when sharing would link release schedules, or when nobody can own the shared part.
3. **Tell me about a reuse attempt that failed.**
   Describe the expectation, what linked the teams together, how you noticed and what replaced it. An honest failure shows more understanding than a perfect story.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Where would you expect to find reusable templates and patterns in the Architecture Repository?
   A) Governance Repository
   B) Reference Library
   C) Architecture Capability
   D) Requirements Repository
   **Answer: B.**
2. Which is a characteristic of a good building block?
   A) Known to only one team
   B) Has a defined boundary, and can be reused or replaced
   C) Depends on every other building block
   D) Must be a purchased product
   **Answer: B.**
3. **Scenario.** Several projects have built similar solutions to one problem. An architect is planning the next project, which has the same need. What is the best action?
   A) Let the project build its own version
   B) Assess the existing solutions, and develop a suitable one as a reusable building block for the repository
   C) Combine all versions into one large product
   D) Stop the project
   **Best answer: B.**

## 15. Practical exercise

1. Find three things that at least two teams have built separately.
2. Apply the four sharing questions to each.
3. Choose one, and decide between knowledge, copy, library and service.
4. Write a one-page asset description that begins with "Do not use this when".
5. Find one shared asset nobody uses, and plan its retirement.

**Check:** ask a second team to use your asset without your help. Where they stop is what you should improve.

## 16. Summary and key takeaways

- Reuse creates dependence, so it must earn its place.
- Extract from what works, and prove it with a second team.
- Provide a safe default with room for exceptions.
- Similar code is not always the same concept.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- [Spring Boot: creating your own auto-configuration](https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html)
- [InnerSource Commons](https://innersourcecommons.org/)

---

**You have finished Level 4.** Return to the [roadmap](../00-Learning-Roadmap/README.md) and try the exit check: run a mock review, and issue a written decision that a team could act on. The [worked board review](../07-Architecture-Governance/04-worked-board-review.md) is a good model.
