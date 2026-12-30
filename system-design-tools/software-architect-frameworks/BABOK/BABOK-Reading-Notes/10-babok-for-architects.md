# 10. BABOK for Architects

Previous: [Techniques](09-techniques.md) | [Index](README.md) | Next: [Worked Case Study](11-case-study.md)

This whole note is **[Practice]**. It shows how to use BABOK in modern software work, and is not part of the BABOK Guide.

## BABOK and TOGAF together

| Question | BABOK | TOGAF |
|---|---|---|
| Focus | Needs, requirements, value | Structure, roadmap, governance |
| Typical scope | One change, or an enterprise | An enterprise, or a large part of it |
| Shape | Tasks to choose from | A repeatable cycle (ADM) |

| ADM phase | Helpful BABOK area |
|---|---|
| Preliminary | Planning and Monitoring |
| A: Vision | Strategy Analysis, Elicitation |
| B: Business Architecture | Strategy Analysis, Business Architecture perspective |
| C and D: Data, Application, Technology | Requirements Analysis and Design Definition |
| E and F: Solutions and Migration | Change strategy, design options, prioritization |
| G: Implementation Governance | Life Cycle Management (changes, approval) |
| H: Change Management | Solution Evaluation |
| Requirements Management | Requirements Life Cycle Management |

They overlap most in requirements. Keep **one** list of requirements, not one for each framework.

## From requirement to architecture decision

| Requirement | Decision it may lead to |
|---|---|
| Accept claims while PolicyCore is down | Asynchronous messaging, own data store |
| Launch a product without a release | Rules or product data outside the code |
| Keep a record of who changed a claim | Audit events that cannot be edited |
| Delete personal data on request | Know every copy. Fewer copies, simpler deletion |
| One team releases without waiting for another | Separate modules or services |
| 20 internal users, office hours | A simple application, probably without Kubernetes |

The last row matters. Requirements should also stop you from building too much. If no requirement needs independent scaling or release, a modular monolith is probably enough.

## Agile and DevOps

| BABOK idea | In a Scrum team |
|---|---|
| Elicitation | Refinement sessions, user interviews |
| Requirements architecture | Story map |
| Approval | Product owner accepts the story as ready |
| Validation | Sprint review with real users |
| Traceability | Story ID in commit, test and release notes |
| Solution evaluation | Product analytics, feature flags, A/B tests |

Three habits keep agile analysis healthy:

1. Every epic states its **objective and starting value**.
2. Non-functional requirements are automated checks in the pipeline, not a forgotten page.
3. An item is finished when its value was **checked**, not when it was deployed.

## Legacy Java modernization

| Step | BABOK task | What you do |
|---|---|---|
| 1 | Analyze Current State | Find used functions, jobs, interfaces and rules |
| 2 | Validate Requirements | Ask which are still wanted |
| 3 | Define Future State | Set measurable goals, not "move to Java 21" |
| 4 | Assess Risks | Hidden consumers, data quality, lost knowledge |
| 5 | Define Change Strategy | Move one capability at a time |
| 6 | Specify and Model Requirements | Include transition requirements |
| 7 | Measure Solution Performance | Compare old and new |

"Same as the old system" is a dangerous requirement. Nobody knows all that it includes, it copies unused features, and it cannot be tested as written. Replace it with a checked list of behaviours, and capture current behaviour with automated tests.

## Azure and cloud

Cloud makes these questions important early:

| Ask | Leads to |
|---|---|
| Where may the data be stored? | Region choice |
| How long can the business wait after a failure? How much data may it lose? | RTO, RPO, zones and a second region |
| Who may access it, and from where? | Microsoft Entra ID, private networking |
| How does load change during the day and year? | Autoscaling or fixed size |
| What may it cost each month, and who watches? | Budget, tags, alerts |
| How would we leave? | Data export, portable components |

Ask for downtime in business words. "How long can claims stop on a storm Monday?" gets a better answer than "What is your RTO?"

## AI and agents

AI features need the same analysis, with some extra questions:

| Area | Question |
|---|---|
| Need | Would a rule or a search solve this more simply? |
| Error | What does a wrong answer cost, and who is harmed? |
| Quality | What accuracy is enough, measured on which examples? |
| Authority | What may the agent do alone, and what needs a person? |
| Data | May this data be sent to a model? Who can see the answers? |
| Explanation | Must we explain the result to a customer or regulator? |
| Fallback | What happens when it does not know, or is unavailable? |

Requirements for AI use **thresholds**, because output varies:

> On an agreed set of 500 past claims, the assistant selects the correct claim type in at least 95% of cases. When its confidence is low, it sends the claim to a handler. It never declines a claim.

Three parts: a measured quality, a fallback and a forbidden action. Define "low confidence" by testing, because a model's own confidence score is not always reliable.

For document search with RAG, add: which sources are allowed, how fresh they must be, that each answer shows its source, and that users see only documents they already have permission to read.

## Interview questions

1. **How do you handle a stakeholder who asks for a specific technology?**
   Ask what it will improve. Record the need separately from the proposal. Then assess the proposal as one option among others.
2. **How do you get useful non-functional requirements?**
   Ask about consequences: cost of an hour of downtime, busiest day, legal duties. Offer a draft number, because people correct a number more easily than they invent one.
3. **Two stakeholders want opposite things. What do you do?**
   Find the need behind each position, compare with the agreed objective, and look for an option that meets both. If none exists, show the trade-off to the person with authority to decide.
4. **How do you know a project succeeded?**
   Compare the agreed objective with its starting value, some months after release, and check for other causes.
5. **When is documentation enough?**
   When the next person can make the next decision correctly, and an auditor can see what must be shown.

## Remember

- BABOK asks *why* and *did it work*. TOGAF asks *how does it all fit*.
- Good requirements also tell you what not to build.
- AI, cloud and agile change the questions, not the need for them.
