# 10. TOGAF and Modern Software Architecture

[Back to the guide](../README.md) | [Roadmap, Level 5](../00-Learning-Roadmap/README.md)

TOGAF does not choose an architecture style for you. It helps you state the need, compare options and govern the result. The styles in this module are possible *answers*.

1. [Structuring applications](01-structuring-applications.md): monolith, modular monolith, microservices, SOA, Domain-Driven Design, hexagonal and clean architecture.
2. [Connecting systems](02-connecting-systems.md): enterprise integration, API-led connectivity, event-driven architecture and distributed systems.
3. [Platforms and security](03-platforms-and-security.md): cloud-native, serverless, platform engineering and Zero Trust.
4. [Data and AI architectures](04-data-and-ai.md): data mesh, RAG, AI and agentic AI.

## These styles answer different questions

A common mistake is to treat them as competitors. Most can be combined.

| Question | Styles |
|---|---|
| How many deployable units? | Monolith, modular monolith, microservices |
| Where are the business boundaries? | Domain-Driven Design |
| How is the code inside one unit arranged? | Hexagonal, clean |
| How do units communicate? | SOA, API-led, event-driven, enterprise integration |
| Where and how does it run? | Cloud-native, serverless |
| Who provides the common tools? | Platform engineering |
| Whom do we trust? | Zero Trust |
| Who owns analytical data? | Data mesh |
| How do we use language models safely? | RAG, agentic AI |

For example, Meridian's Claims Service is a *microservice*, with a boundary found through *DDD*, *hexagonal* inside, publishing *events*, running *cloud-native* on a shared *platform*.

## Where each style has most effect

**Bold** means that this domain usually changes most. The notes explain each row.

| Style | Business | Data | Application | Technology |
|---|---|---|---|---|
| Monolith | One release rhythm | One shared model | **One unit** | Simple |
| Modular monolith | Teams own modules | Ownership per module | **Boundaries inside one unit** | Simple |
| Microservices | **Independent teams** | A store per service | **Many units** | **Needs a strong platform** |
| SOA | Shared business services | Common message formats | **Reusable services** | Often an integration bus |
| Domain-Driven Design | **Shared language, subdomains** | Meaning per context | Context boundaries | Little direct effect |
| Hexagonal, clean | Rules easy to find | Storage hidden | **Code structure** | Easier to replace |
| Enterprise integration | Processes cross systems | Translation of formats | **Connections** | Brokers, gateways |
| API-led | Capabilities offered to partners | Data through contracts | **Layers of APIs** | Gateway |
| Event-driven | Work continues without waiting | **Copies, history, delay** | Loose coupling | Broker |
| Distributed systems | Must accept some delay | **Consistency choices** | Handling partial failure | Network, time |
| Cloud-native | Faster change | Managed stores | Stateless, disposable | **Containers, automation** |
| Serverless | Cost follows use | External state | Small functions | **Run by the provider** |
| Platform engineering | **A platform team with customers** | Self-service stores | Templates | **Internal platform** |
| Zero Trust | Roles and risk | Protection by sensitivity | Every call is checked | **Identity, segmentation** |
| Data mesh | **Domains own data products** | **Decentralized** | Products published | Self-service data platform |
| RAG | Faster access to knowledge | **Prepared, permitted content** | Search plus model | Index, model hosting |
| Agentic AI | **Who is accountable?** | Context and records | Tools with limits | Model hosting, monitoring |

This mapping is practical interpretation **[Practice]**, not official TOGAF content.
