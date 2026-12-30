# Phase G: Implementation Governance

Previous: [Phase F: Migration Planning](../Phase-F-Migration-Planning/README.md) | [ADM overview](../README.md) | Next: [Phase H: Architecture Change Management](../Phase-H-Change-Management/README.md)

## 1. Topic overview

Phase G provides architectural oversight while solutions are built. It makes sure delivery follows the agreed architecture, and that sensible departures are handled openly.

This note covers the *phase*. Module 6 will cover governance bodies and processes in depth.

## 2. Why it matters

An architecture changes through thousands of small delivery decisions. Without attention, the result drifts. With too much control, teams slow down or work around you. Phase G is the skill of protecting what matters and leaving the rest alone.

## 3. Key concepts

- **Conformance:** how closely the solution matches the architecture.
- **Architecture Contract:** an agreement between those who set the architecture and those who deliver or use it.
- **Dispensation:** permission to depart from the architecture, normally for a limited time.
- **Drift:** gradual, unrecorded movement away from what was agreed.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Contract | A joint agreement on the deliverables, quality and fitness for purpose of an architecture | [TOGAF] |
| Architecture Compliance Review | An examination of a project against established architecture criteria | [TOGAF] |
| Compliance Assessment | The recorded result of a review | [TOGAF] |
| Dispensation | Approved non-conformance, for a period and under conditions | [TOGAF] |
| Exception, waiver | Common company words for a dispensation | [Practice] |

### Levels of conformance

TOGAF defines specific terms for how an implementation relates to a specification **[TOGAF]**:

| Term | Simplified meaning |
|---|---|
| **Irrelevant** | Nothing in common with the specification |
| **Consistent** | Shared features match, but some specified features are missing and some extra features are not covered |
| **Compliant** | Everything built is covered and correct, but some specified features are missing |
| **Conformant** | Every specified feature is built correctly, and there are additional features not covered |
| **Fully conformant** | Specification and implementation match completely |
| **Non-conformant** | Some specified feature is built in a way that breaks the specification |

A frequent exam trap: *compliant* means that something is **missing**, while *conformant* means that something is **extra**.

## 5. Detailed explanation

### Objectives

1. Make sure implementation projects conform to the Target Architecture.
2. Perform governance for the solution, and for architecture change requests that arise during implementation.

### Activities

1. Confirm scope and priorities with delivery management.
2. Identify the resources and skills needed.
3. Guide the development of solutions.
4. Perform architecture compliance reviews.
5. Put business and IT operations into service.
6. Carry out a post-implementation review and close.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Final Architecture Definition Document | Signed Architecture Contracts |
| Final Architecture Requirements Specification | Compliance Assessments |
| Architecture Roadmap | Change Requests |
| Implementation Governance Model | Solutions deployed in line with the architecture |
| Implementation and Migration Plan | Updated repository, including reusable building blocks |

### Governance and project management

| | Project management | Implementation governance |
|---|---|---|
| Asks | Are we on time and on budget? | Are we building what we agreed, and does it still make sense? |
| Protects | The project's success | The enterprise's long-term outcome |
| Reports on | Progress | Conformance, risk and exceptions |

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Delivery teams | Fast, clear and fair decisions |
| Architecture Board | Significant risks and exceptions |
| Project managers | Few late surprises |
| Security and compliance | Evidence |
| Operations | Readiness to support |

### Artifacts

Phase G mostly *uses* earlier artifacts. Its own products are contracts, compliance assessments, dispensations and lessons learned.

### Decisions made

- Does this design conform?
- Is a departure acceptable, and until when?
- Is a problem in the solution, or in the architecture itself?
- Is the solution ready for operation?

### Questions to ask

1. Which three things in this architecture must not be broken?
2. What has the team learned that we did not know?
3. Could this check be automated?
4. If we allow this exception, how does it end?
5. What are we approving simply because it is already built?

## 6. Architecture diagrams

```mermaid
flowchart TB
    C["Architecture Contract<br/>agreed at the start"] --> B["Team designs and builds"]
    B --> A{"Automated checks<br/>pass?"}
    A -->|No| B
    A -->|Yes| R{"High impact or<br/>hard to reverse?"}
    R -->|No| D["Release"]
    R -->|Yes| V["Compliance review"]
    V -->|"conforms"| D
    V -->|"departs"| X{"Justified?"}
    X -->|No| B
    X -->|"Yes, temporary"| E["Dispensation with<br/>owner and end date"]
    X -->|"Yes, architecture is wrong"| H["Change Request<br/>to Phase H"]
    E --> D
```

Most work should take the short path. If most of it reaches a review, the checks or the rules need attention.

## 7. Real-world enterprise example

### The contract for WP5, Claims independence

| Subject | Agreement |
|---|---|
| Must hold | Claims reads customer and policy data only through APIs or events |
| Quality | Online claim submission available 99.9% monthly |
| Freedom | Internal design, frameworks from the approved list |
| Evidence | Automated boundary tests, database access report, load test |
| Architects' duties | Answer questions within two working days |

The last row matters. A contract that binds only one side is an order.

### A difficult review

Six weeks before release, the review found that Claims still read one PolicyCore table directly. The policy API lacked historical cover dates, and the Policy team could not add them for two months.

| Option | Effect |
|---|---|
| Refuse the release | Protects the rule, delays online claims, and does not fix the API |
| Allow it without conditions | The direct access becomes permanent |
| **Dispensation** | Release on time, with limited risk and a planned end |

The board approved a 90-day dispensation:

- read-only access, to one table, through one adapter class
- the Policy team commits to an API date
- the database account expires automatically on day 90
- owner: the Claims product manager

The expiring account made it credible. A date in a document is easily forgotten, but an account that stops working is not.

The board also asked why the gap was found so late. The contract had not listed historical dates as a need, so the template was improved.

## 8. Java/Spring Boot implementation perspective

Automate every rule that a machine can judge.

| Rule | Check |
|---|---|
| Module boundaries | ArchUnit or Spring Modulith verification |
| Supported Java version and approved dependencies | Maven Enforcer |
| Compatible APIs | OpenAPI comparison or contract tests |
| Known vulnerabilities | Dependency scanning |
| No direct access to another schema | Database permissions, plus an access report |

Maven Enforcer example:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-enforcer-plugin</artifactId>
  <executions>
    <execution>
      <goals><goal>enforce</goal></goals>
      <configuration>
        <rules>
          <requireJavaVersion>
            <version>[21,)</version>
          </requireJavaVersion>
          <bannedDependencies>
            <excludes>
              <exclude>com.meridian:policycore-entities</exclude>
            </excludes>
            <message>Use the Policy API, not PolicyCore's entities (see ADR-012).</message>
          </bannedDependencies>
        </rules>
      </configuration>
    </execution>
  </executions>
</plugin>
```

The message explains what to do instead and where to find the reason. A failed build with no explanation creates resentment. In a real project, manage the plugin version in the parent POM.

## 9. Azure/cloud implementation perspective

| Rule | Control |
|---|---|
| Approved regions and services | Azure Policy |
| Infrastructure created only from code | Limited human write access in production |
| Security posture | Microsoft Defender for Cloud |
| Workload quality | Well-Architected review |
| Cost within agreed limits | Budgets and alerts |

An alert informs you, while a *deny* policy prevents. Use prevention for the few rules that must never be broken, and information for the rest.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Early design review or final review | Early finds cheap problems but lacks detail. Final finds detail, too late |
| Strict rules or judgement | Predictable against adaptable |
| Architect in the team or outside it | Fast, informed help against independence |
| Automate or review | Scales well, but cannot judge purpose |

Several short conversations during design usually achieve more than one formal review at the end. **[Practice]**

## 11. Common mistakes

- Reviewing for the first time just before release.
- Reviewing personal style instead of agreed criteria.
- Granting exceptions without an end date.
- Treating a team that requests an exception as a problem. The ones that do *not* ask are the risk.
- Assuming the architecture is right whenever the two disagree.
- Skipping the post-implementation review.

## 12. Best practices

- Agree a few non-negotiable points at the start.
- Publish the review criteria before the design begins.
- Give decisions quickly, in writing, with reasons.
- Link every dispensation to an owner, an end date and a technical control.
- Count repeated exceptions, because they show which rule to change.

## 13. Interview questions

1. **A team breaks a standard to meet a deadline. What do you do?**
   Understand the reason and the risk. If it can be accepted, grant a limited exception with an owner and an end. If not, explain the harm and help find another route. Then ask why it was discovered late.
2. **How do you govern many teams without slowing them down?**
   Provide a standard platform, automate checks, review only high-impact decisions, and join the design conversation early.
3. **How do you know that governance is working?**
   Fewer late surprises, shorter decision times, exceptions closed on time, and teams that ask for advice voluntarily.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. A solution implements every specified feature correctly, and adds features that the specification does not cover. It is:
   A) Compliant  B) Consistent  C) Conformant  D) Non-conformant
   **Answer: C.**
2. A solution implements only part of the specification, but everything it implements is covered and correct. It is:
   A) Compliant  B) Conformant  C) Fully conformant  D) Irrelevant
   **Answer: A.**
3. **Scenario.** A project cannot meet one architecture requirement before a legal deadline. It can comply three months later. What is the best action?
   A) Stop the project
   B) Ignore the requirement, because the law has priority
   C) Assess the risk and seek a time-limited dispensation from the Architecture Board, with a plan to conform
   D) Change the Target Architecture to match the solution
   **Best answer: C.** D would make a temporary problem permanent.

## 15. Practical exercise

1. Write a one-page Architecture Contract for a current project, with duties for both sides.
2. Choose ten review criteria, and mark which could be automated.
3. Automate one of them.
4. Write a dispensation for a real departure, including a technical control that ends it.

**Check:** give the criteria to a team that has not started design. If they are surprised by any of them, publish the criteria earlier.

## 16. Summary and key takeaways

- Governance protects the few things that matter most.
- Contracts create duties for both sides.
- Exceptions are normal, but endless exceptions are not.
- A departure may show that the architecture itself needs to change.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase G, and *Enterprise Architecture Capability and Governance*
- [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
- [Maven Enforcer Plugin rules](https://maven.apache.org/enforcer/enforcer-rules/)
