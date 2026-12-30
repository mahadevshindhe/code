# Leading and Communicating

[Module index](README.md) | Next: [Facilitating, negotiating and deciding](02-facilitating-negotiating-deciding.md)

## 1. Topic overview

This note covers **architecture leadership**, **stakeholder communication**, **documentation** for readers, **presentations** and **review meetings**.

## 2. Why it matters

An architecture has effect only through other people. A correct design that nobody follows changes nothing. An adequate design that everyone understands can change a company.

## 3. Key concepts

- **Influence:** changing what people do without the right to order it.
- **Trust:** the result of being competent, reliable and honest over time.
- **Concern:** what matters to a stakeholder.
- **Answer first:** begin with the conclusion, then give the support.
- **Commander's intent:** explain the purpose, so that people can decide well when you are not there.

## 4. TOGAF terminology

| Topic | Relation to TOGAF | Label |
|---|---|---|
| Stakeholder management, Stakeholder Map | ADM technique | [TOGAF] |
| Communications Plan | Deliverable, begun in Phase A | [TOGAF] |
| Architecture view | Shows the architecture to answer particular concerns | [TOGAF] |
| Architecture Skills Framework | Guidance on roles and skills. **[Verify]** where the 10th Edition places it | [Series Guide] |

## 5. Detailed explanation

### Leading without authority

| Behaviour | What people learn from it |
|---|---|
| Explains reasons | "I can use this in other cases" |
| Admits uncertainty | "When they are sure, it means something" |
| Gives credit | "It is safe to bring ideas" |
| Changes with evidence | "It is worth arguing" |
| Keeps small promises | "They will keep large ones" |
| Accepts responsibility for a poor decision | "Mistakes can be discussed" |

### Speak to the concern

One fact, four audiences. The fact: *Claims will no longer read PolicyCore's tables.*

| Audience | What to say |
|---|---|
| **CEO** | "Customers can report claims at any hour, even when our old system is down" |
| **CFO** | "This is a condition for switching off 2.2 million a year of duplicate systems. It does not save money by itself" |
| **Head of Claims** | "Your releases will no longer wait for Policy. Some claims will turn out not to be covered, and your team will see them in a queue" |
| **Developers** | "Use the cover events. Direct access ends on 15 November, and the database account will expire" |

All four are true. Notice that two of them include something uncomfortable. If you leave that out, people will find it later and trust you less.

### A presentation for decisions

| Part | Time |
|---|---|
| The decision needed today | 1 minute |
| Why now, and what happens if we wait | 2 |
| Options and recommendation | 4 |
| Main risk, and what we do about it | 2 |
| Questions | At least half of the meeting |

One idea on each slide. Put the message in the title: not "Integration architecture" but "Six systems change customer data, so nobody can correct it".

### A document that is read

1. Decision or answer
2. Reason
3. Options that were not chosen
4. Consequences
5. Details, in links

### Review meetings

| Before | During | After |
|---|---|---|
| Send four pages, three days ahead | Begin with purpose and strengths | Decision published within one day |
| Speak privately about large problems | Ask questions before you give opinions | Actions with owner and date |
| Agree what is to be decided | Separate *must*, *should* and *preference* | Ask the team how it felt |

When someone presents their work, they are exposed. Criticize the design, never the person, and do it as you would like it done to you.

## 6. Architecture diagrams

```mermaid
flowchart TB
    A["Who must act<br/>or decide?"] --> B["What do they<br/>worry about?"]
    B --> C["What do I need<br/>from them?"]
    C --> D{"Kind of<br/>message?"}
    D -->|"Decision"| E["Short paper<br/>and meeting"]
    D -->|"Difficult news"| F["In person,<br/>early"]
    D -->|"Information"| G["Written,<br/>one page"]
    E --> H["Check: can they<br/>repeat it?"]
    F --> H
    G --> H
    H -->|"No"| B
```

## 7. Real-world enterprise example

### The presentation that failed

Meridian's lead architect first presented the target architecture to the executive team with 42 slides. After ten minutes the COO asked, "So what do you want from us?" The answer was on slide 38.

### The second attempt

One page and three sentences:

> *New products take nine months, because every change waits for one large release. We ask for 4.7 million to complete the first step by April 2028, which gives us one customer record and a supported platform. If the evidence is not good, you can stop there, and we will have lost nothing we need.*

The rest of the hour was used for questions. The first step was approved.

The amount covers WP1, WP2 and WP3: 1.4 + 2.1 + 1.2.

### A conversation that mattered more

The head of Northway had said little in every meeting. The architect asked for a private talk, and mostly listened. The concern was not technical: "In two years, will there still be a Northway?" The architect could not promise that, and said so. They could promise that the agreed-value product would be protected in the requirements, and that Northway staff would help to define it. From then on, Northway's experts took part.

**Silence is not agreement.** Often it is the most important signal in the room.

## 8. Java/Spring Boot implementation perspective

Influence among developers comes from being useful:

| Do | Rather than |
|---|---|
| Send a working example | Send a rule |
| Review a pull request with questions | Review it with orders |
| Join an incident, and listen | Ask for a report afterwards |
| Fix a problem in the shared template | Ask 15 teams to fix it |
| Write a small prototype and throw it away | Argue about performance |

A comment such as "What happens here if Policy takes 30 seconds to answer?" teaches more than "Add a timeout".

Keep writing some code. It keeps your judgement honest. Avoid owning code that a team is waiting for, because you will be in a meeting when it breaks.

## 9. Azure/cloud implementation perspective

Translate cloud topics for business people:

| Technical | Business |
|---|---|
| Zone redundancy | "One building can fail, and customers will not notice" |
| Autoscaling | "We pay for storm capacity only when there is a storm" |
| Landing zone | "A new team can start safely in two days, not ten weeks" |
| Reserved capacity | "A lower price if we promise to stay for three years" |
| Managed service | "The provider does the night work. We do what is special to us" |

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Simple or complete message | Understood against precise |
| Early or finished communication | Influence and correction against confidence |
| Direct or careful criticism | Clarity against relationship |
| Present everywhere or selected places | Known against effective |

If you simplify, say what you left out: "This is the simple version. There are two exceptions, and they are on page 3."

## 11. Common mistakes

- Beginning with history.
- Using one presentation for every audience.
- Hiding bad news in the middle.
- Answering a question that was not asked, to show knowledge.
- Taking silence for agreement.
- Being right in a way that makes others lose face.

## 12. Best practices

- Write the decision in one sentence before you prepare slides.
- Meet important stakeholders before the meeting.
- Ask people to explain it back.
- Tell bad news early, with options.
- Ask for feedback on yourself, and thank people for it.

## 13. Interview questions

1. **How do you influence people who do not report to you?**
   I understand their goals, show what they gain and what it costs them, involve them early, and keep my promises. I use escalation rarely and openly.
2. **Explain microservices to a CEO.**
   "Today everything is built as one block, so a small change moves the whole block. We want a few separate parts, so that teams can improve one without stopping the others. It costs more to operate, so we separate only where speed matters."
3. **Describe a time when your communication failed.**
   Choose a real example. Explain what the audience needed, what you gave them, and what you do differently now.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. When should stakeholder identification begin?
   A) Phase G  B) Early, in the Preliminary Phase and Phase A  C) Phase F  D) After release
   **Answer: B.**
2. What is the main reason for producing different views of one architecture?
   A) To increase the number of documents
   B) To address the concerns of different stakeholders
   C) To hide problems
   D) To replace the architecture
   **Answer: B.**
3. **Scenario.** A powerful stakeholder with little interest in architecture begins to block decisions. What is the best action?
   A) Continue without them
   B) Find out their concerns, provide views that address these, and adjust the engagement plan
   C) Send them the complete documentation
   D) Ask the sponsor to remove them
   **Best answer: B.**

## 15. Practical exercise

1. Write one technical decision for four audiences.
2. Include one uncomfortable truth in each.
3. Reduce your last presentation to one page.
4. Present it to someone outside IT, and ask them to repeat it.
5. Speak with the quietest stakeholder in your project.

**Check:** if they repeat something different from what you meant, change the message and not the listener.

## 16. Summary and key takeaways

- Influence is built before it is needed.
- Speak to the concern, and tell the uncomfortable part too.
- Decision first, detail last.
- Silence is not agreement.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*, stakeholder management
- [The TOGAF Leader's Guide (G184)](https://publications.opengroup.org/guides/togaf/g184)
- [The Architect Elevator, Gregor Hohpe](https://architectelevator.com/)
- This guide: [Stakeholders, viewpoints and views](../09-Architecture-Views-and-Modelling/01-stakeholders-viewpoints-views.md)
