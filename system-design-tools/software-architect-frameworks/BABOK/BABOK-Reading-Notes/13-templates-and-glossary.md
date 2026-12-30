# 13. Templates and Glossary

Previous: [Certification](12-certification.md) | [Index](README.md)

The templates are **[Practice]**. Copy what helps, and delete what does not. For architecture documents, use the [TOGAF guide templates](../../TOGAF/TOGAF-Learning-Guide/17-Templates-and-Checklists/README.md).

## Templates

### One-page change summary

```markdown
# <Change name>
Owner: | Sponsor: | Date: | Version:

## Need
Who has the problem, what happens today, and what does it cost?

## Evidence
| Source | Finding | Confirmed by |
|---|---|---|

## Objectives
| Measure | Today | Target | Date | Owner |
|---|---|---|---|---|

## Scope
In:
Out:

## Options
| Option | Value | Cost | Main risk |
|---|---|---|---|
| Do nothing | | | |

## Recommendation
We recommend ... because ... Its main disadvantage is ...

## Decision needed
Who decides what, by when?
```

### Interview notes

```markdown
Person and role: | Date: | Goal of the interview:

Last time you did this, what happened?
What takes the longest?
What goes wrong, and how often?
What would happen if we changed nothing?
Who else should I speak to?

Facts:
Opinions:
Assumptions to check:
Sent for confirmation on: | Confirmed on:
```

### Requirement

```markdown
ID: | Type: business / stakeholder / functional / non-functional / transition
Statement:
Reason (which objective?):
Source: | Owner: | Priority:
Acceptance criteria:
  Given ... when ... then ...
  What must not happen:
Verified: yes / no | Validated: yes / no | Approved by and date:
```

### Change assessment

```markdown
Change: | Requested by: | Date:
Benefit:
Cost:
Impact (requirements, systems, teams, data):
Schedule:
Urgency:
Recommendation: accept / reject / postpone, because ...
Decided by: | Date:
```

### Evaluation review

```markdown
Review date: | Time since launch:
| Objective | Before | Target | Now |
|---|---|---|---|

Other causes that could explain the result:
Solution limitations:
Enterprise limitations:
Recommended actions, with owner and date:
Next review:
```

## Checklists

### Before structural design starts

- [ ] The need is written without naming a product
- [ ] Each objective has a starting value
- [ ] Exclusions are written down
- [ ] Load, availability, recovery, security and data location have numbers or clear rules
- [ ] Operations, security and data protection were consulted
- [ ] Transition requirements exist
- [ ] At least three options were compared

### Is this requirement good?

- [ ] It says one thing
- [ ] Two readers understand it the same way
- [ ] Someone could write a test for it now
- [ ] It does not contradict another requirement
- [ ] It is possible within the constraints
- [ ] It supports an objective

## Glossary

Meanings are paraphrased.

| Term | Meaning |
|---|---|
| **Acceptance criteria** | Conditions that must be met for a result to be accepted |
| **Assumption** | Something believed true, but not confirmed |
| **BACCM** | Business Analysis Core Concept Model: change, need, solution, stakeholder, value, context |
| **Business analysis** | Enabling change by defining needs and recommending solutions that deliver value |
| **Business need** | A problem or opportunity of strategic or tactical importance |
| **Business objective** | A measurable result that shows progress toward a goal |
| **Business requirement** | A goal, objective or outcome that explains why a change was started |
| **Business rule** | A specific, testable directive that the business controls |
| **Capability** | What an organization is able to do |
| **Change strategy** | The chosen way to move from current to future state |
| **Constraint** | A limit that cannot be changed by the team |
| **Design** | A usable representation of a solution |
| **Elicitation** | Drawing out information from people and other sources |
| **Enterprise** | One or more organizations and their solutions, working toward shared goals |
| **Enterprise limitation** | Something outside the solution that reduces its value |
| **Functional requirement** | What the solution must do |
| **Knowledge area** | A group of related business analysis tasks |
| **Non-functional requirement** | How well the solution must work, also called quality of service |
| **Perspective** | A way of applying business analysis in a particular context |
| **Requirement** | A usable representation of a need |
| **Requirements architecture** | The structure that makes requirements work together as a whole |
| **Solution** | A way of satisfying one or more needs in a context |
| **Solution limitation** | Something inside the solution that reduces its value |
| **Solution scope** | The boundary of what the solution will include |
| **Stakeholder** | A person or group with a relationship to the change, need or solution |
| **Task** | A piece of business analysis work with a purpose, inputs and outputs |
| **Technique** | A way of performing a task |
| **Traceability** | Links between needs, requirements, designs, tests and results |
| **Transition requirement** | A temporary requirement, needed only to move to the future state |
| **Validate** | Check that a requirement gives the intended value |
| **Value** | Worth, importance or usefulness to a stakeholder, in a context |
| **Verify** | Check that a requirement is well written and usable |

## Similar words in BABOK and TOGAF

| BABOK | TOGAF | Warning |
|---|---|---|
| Requirements architecture | Architecture Requirements Specification | Not the same. One is a structure of requirements, the other a deliverable |
| Solution | Solution Building Block | A BABOK solution may contain no technology |
| Business Architecture | Business Architecture | A perspective in BABOK, a domain in TOGAF |
| Stakeholder | Stakeholder | Nearly the same |

## Further reading

- [BABOK Guide, IIBA](https://www.iiba.org/knowledgehub/business-analysis-body-of-knowledge-babok-guide/)
- *Software Requirements*, Karl Wiegers and Joy Beatty: writing better requirements
- *User Story Mapping*, Jeff Patton: seeing the whole product
- *Impact Mapping*, Gojko Adzic: connecting goals to features
- *Specification by Example*, Gojko Adzic: requirements as tests
