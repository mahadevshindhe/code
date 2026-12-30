# Facilitating, Negotiating and Deciding

Previous: [Leading and communicating](01-leading-and-communicating.md) | [Module index](README.md) | Next: [Evaluating, estimating and measuring](03-evaluating-estimating-measuring.md)

## 1. Topic overview

This note covers **facilitation**, **negotiation and conflict resolution**, **decision-making** and **business and technical trade-offs**.

## 2. Why it matters

Enterprise architecture sits where goals conflict: speed against control, local against shared, this year against next. Conflict is not a sign that something is wrong. It is the reason the role exists.

## 3. Key concepts

- **Facilitator:** responsible for the process of a discussion, and neutral about its result.
- **Position:** what someone demands.
- **Interest:** why they want it.
- **BATNA:** the best alternative if no agreement is reached.
- **Reversible decision:** easy to change later.
- **Disagree and commit:** object openly, then support the decision.

## 4. TOGAF terminology

| Topic | Relation to TOGAF | Label |
|---|---|---|
| Architecture alternatives and trade-offs | Method for comparing options | [TOGAF] |
| Business scenarios | Structured way to discover needs, often in workshops | [TOGAF] |
| Architecture Board | Resolves conflicts and escalations | [TOGAF] |
| Interest-based negotiation | From *Getting to Yes*, Fisher and Ury | [Practice] |

## 5. Detailed explanation

### Facilitation

| Step | Do |
|---|---|
| Purpose | Write one sentence: "At the end we will have decided..." |
| People | Only those who decide, know or must do it |
| Start | Rules, time and how the decision will be made |
| Collect | Let everyone write silently first. Then the loudest voice does not set the direction |
| Discuss | Separate facts, assumptions and preferences |
| Close | Say the decision aloud, with owner and date |

**You cannot be neutral and also defend your proposal.** If you have a strong opinion, ask someone else to facilitate, or say clearly when you change role.

### Negotiation

1. Separate the person from the problem.
2. Look for interests behind positions.
3. Create several options before you choose.
4. Use fair criteria that both accept.
5. Know your alternative, and theirs.

| Position | Interest | Possible option |
|---|---|---|
| "We need our own database" | Not to wait for another team | Own schema and release, on the shared platform |
| "No cloud" | Fear of losing control of data | Approved regions, own keys, audit rights |
| "Release before June" | A promise to one partner | Deliver only the partner's function by June |

### Conflict

| Kind | Sign | Response |
|---|---|---|
| **Facts** | Different numbers | Find the source together |
| **Goals** | Both are right for their department | Bring it to the person who owns both goals |
| **Method** | Same goal, different ways | Test, or let the responsible team choose |
| **Relationship** | Old stories appear | Talk privately, first with each person |

Many "technical" conflicts are about goals. No benchmark can solve those.

### Deciding

| | Easy to reverse | Hard to reverse |
|---|---|---|
| **Low impact** | Team decides, today | Team decides, with an ADR |
| **High impact** | Try it, measure, adjust | Options, evidence, right people, ADR |

**Ways of deciding:** one person after advice, consent ("no serious objection"), majority, or complete agreement. Say which one *before* the discussion starts.

### Traps

| Trap | Protection |
|---|---|
| Looking only for support for our idea | Ask someone to argue against it |
| Money already spent | Ask, "Would we start this today?" |
| First number heard | Write estimates before you speak |
| Agreement with the senior person | They speak last |
| Endless analysis | Agree on what evidence would be enough |

## 6. Architecture diagrams

```mermaid
flowchart TB
    D["Disagreement"] --> F{"Do we agree<br/>on the facts?"}
    F -->|"No"| F1["Find data together"]
    F1 --> F
    F -->|"Yes"| G{"Do we want the<br/>same result?"}
    G -->|"No"| G1["Take the goal conflict<br/>to the person who owns both"]
    G -->|"Yes"| M{"Easy to<br/>reverse?"}
    M -->|"Yes"| T["Try one, and measure"]
    M -->|"No"| O["Compare options with<br/>agreed criteria"]
    O --> R["Decide, record objections,<br/>commit"]
    T --> R
```

## 7. Real-world enterprise example

### Two teams, one customer record

Sales wanted to add fields to the customer record whenever it needed them. Claims wanted no change without its approval, because a change had once stopped payments.

**Positions:** "We need freedom." "We need a veto."

The architect met each team alone first, and then together with one question: *What are you afraid will happen?*

| | Interest | Fear |
|---|---|---|
| Sales | Launch a campaign in days | Waiting for a committee |
| Claims | Payments never stop | A surprise change |

**Agreement:**

- Additions that do not affect others need no approval, and are announced.
- Removing or changing a field needs two weeks and a passed contract test.
- The Customer team decides if there is doubt.

Sales got speed, and Claims got safety. Neither got what it had demanded. The agreement became an automated API check, which has settled the matter ever since.

### A decision made without full agreement

The security lead objected to a pilot with real customer data, even with protection. The sponsor heard both sides, reduced the pilot to 200 volunteers with consent, and decided to continue. The objection was recorded with its reason. When the pilot was extended, the record led to one more control that the lead had asked for.

**A recorded objection is not a defeat.** It is information for later.

## 8. Java/Spring Boot implementation perspective

Common team disagreements, and how to move them forward:

| Dispute | Useful question | Way to settle |
|---|---|---|
| JPA or SQL | Which queries, and how complex? | Two real queries in each style |
| Reactive or virtual threads | Which measured limit do we have? | A load test of the current design first |
| Monorepo or many repositories | What do we change together? | Look at three months of commits |
| 80% coverage or less | Which failures hurt us? | Review the last ten incidents |
| Tabs or spaces | Does anyone outside care? | Use an automatic formatter, and never discuss it again |

Limit an experiment to a day or two, and write down *before* it which result leads to which choice.

## 9. Azure/cloud implementation perspective

| Conflict | Interests | Common agreement |
|---|---|---|
| Teams want admin rights, security refuses | Speed against exposure | Self-service with guardrails, time-limited rights |
| Finance wants fixed cost, teams want elastic | Predictability against flexibility | Budget range, alerts, monthly forecast |
| One cloud or two | Skill and price against dependence | One by default, tested exit for critical data |

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Fast or inclusive | Speed against support |
| Compromise or clear choice | Peace against coherence |
| Escalate or continue talking | Progress against relationship |
| Decide now or gather evidence | Momentum against certainty |

A compromise can be worse than either option. Half of one platform and half of another may give you the costs of both.

## 11. Common mistakes

- Facilitating while pushing your own answer.
- Negotiating about positions.
- Solving a goal conflict with a technical comparison.
- Splitting the difference to finish the meeting.
- Leaving without a stated decision.
- Escalating without telling the other side.

## 12. Best practices

- Speak with the main people before a difficult meeting.
- State the other side's case until they say, "Yes, that is it."
- Agree on criteria before you score options.
- Escalate *together*, with one shared description.
- Record objections.
- Review important decisions after six months.

## 13. Interview questions

1. **Two senior stakeholders want opposite things. What do you do?**
   Understand each interest separately, check facts, look for options that serve both, and if the goals truly conflict, bring a fair description and a recommendation to the person who owns both.
2. **Tell me about a decision that you disagreed with.**
   Show that you objected openly with reasons, then supported it honestly, and what you learned from the result.
3. **How do you prevent endless architecture debates?**
   Classify the decision, set a date and a decider, agree which evidence would settle it, and choose the reversible option when we are uncertain.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. What is the main purpose of comparing architecture alternatives?
   A) To prove that the first idea was right
   B) To find an option that best addresses stakeholder concerns, with understood trade-offs
   C) To delay the decision
   D) To select the cheapest option automatically
   **Answer: B.**
2. A conflict between two domains cannot be solved by the architects involved. In TOGAF governance, where should it normally go?
   A) To the software vendor
   B) To the Architecture Board
   C) To the test team
   D) It should be ignored
   **Answer: B.**
3. **Scenario.** During Phase B, two business units describe different target processes for one shared capability. What should the architect do?
   A) Model both, and decide later without telling them
   B) Bring both together to examine the underlying needs, and let the accountable business owner decide on common and different parts
   C) Choose the simpler process
   D) Continue with Phase C
   **Best answer: B.**

## 15. Practical exercise

1. Take a present conflict. Write positions and interests for each side.
2. Classify it: facts, goals, method or relationship.
3. Create three options that nobody has proposed yet.
4. Facilitate a meeting on a subject in which you have no interest.
5. Classify five recent decisions in the reversible grid. Which took too long?

**Check:** could each side sign your description of *its* interests?

## 16. Summary and key takeaways

- Look behind positions for interests.
- Know which kind of conflict you have.
- Match the effort to how hard the decision is to reverse.
- Say how you will decide before you discuss.
- Record objections, and then commit.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*
- [Business Scenarios (G176)](https://publications.opengroup.org/guides/togaf/g176)
- [Program on Negotiation, Harvard Law School](https://www.pon.harvard.edu/)
- This guide: [Trade-off analysis](../06-Architecture-Techniques/04-deciding-and-planning.md)
