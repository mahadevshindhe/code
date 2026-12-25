# North-South vs East-West Traffic

## 1. What is the concept?

**North-south** traffic crosses the trust boundary between clients and the platform. **East-west** traffic flows between services inside it. They differ in trust, volume, latency budget and rate of change.

## 2. Why is it required?

One external call often fans out into 5 to 20 internal calls. Sending those back through the edge gateway multiplies its load and makes it a dependency of every internal interaction.

## 3. Business problem it solves

Separating the two protects external availability from internal chatter, and it lets security apply consumer policy at the edge and workload identity inside.

## 4. Architecture and design

| Aspect | North-south | East-west |
|---|---|---|
| Caller | User, partner, device | Known workload |
| Identity | OAuth2 token, API key | mTLS or workload identity, plus propagated user token |
| Main controls | Quotas, WAF, schema validation | Timeouts, retries, least-privilege authorisation |
| Tooling | API gateway | Client library, service mesh, or internal gateway per domain |

An **internal gateway** at a domain boundary is reasonable; hairpinning every call through the edge is not.

## 5. How it works internally

In a direct east-west call the caller resolves the callee through DNS or a registry, balances client-side and applies its own deadline. A sidecar mesh moves that into a local proxy. An ambient or node-level mesh shares the proxy. In all cases the user context must be propagated explicitly, because network identity says which *service* is calling, not for which *user*.

## 6. Real-world enterprise example

An e-commerce checkout called inventory, pricing and fraud through the public gateway "for consistent logging". On sale day the internal calls consumed the gateway's connection pool and external browsing failed. Internal calls moved to direct HTTP with OpenTelemetry providing the consistent visibility.

## 7. Architecture diagram

```mermaid
flowchart TB
  C["Client"] ==>|"north-south"| G["Edge gateway"]
  subgraph Platform
    G --> O["Order service"]
    O -->|"east-west"| I["Inventory service"]
    O -->|"east-west"| P["Payment service"]
    P -->|"east-west"| F["Fraud service"]
  end
  O -. "avoid: hairpin" .-> G
```

## 8. Advantages and disadvantages

**Advantages**

- Each path gets controls matched to its risk
- Smaller blast radius for edge incidents

**Disadvantages**

- Two sets of tooling to learn
- Policy can drift between edge and interior

## 9. Design considerations

- Propagate W3C `traceparent` on both paths so a trace spans the boundary.
- Decide the internal token model: pass the user token on, or exchange it for a narrower one (OAuth2 token exchange).
- Treat the internal network as untrusted by default.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Hairpinning internal calls | Added latency and a shared failure domain; call directly |
| Trusting any internal caller | One compromised pod reaches everything; authenticate workloads |
| Adopting a mesh for a handful of services | High operating cost; start with library-level timeouts and retries |

## 11. When to use and when not to use

**Good fit**

- Edge gateway for all north-south traffic
- Mesh when many services in several languages need uniform mTLS and telemetry

**Poor fit or caution**

- No mesh when fewer than roughly ten services share one stack
- No edge gateway for internal batch or event traffic

## 12. Related practical labs

- [Lab 01 – Spring Cloud Gateway](../../labs/01-spring-cloud-gateway/README.md)
- [Lab 11 – Distributed Tracing](../../labs/11-distributed-tracing/README.md)

## 13. Interview questions

1. **Should service A call service B through the gateway?**<br/>Not the edge gateway. Use a direct call, or a domain gateway if B belongs to another bounded context with a published contract.
2. **Gateway or mesh?**<br/>Usually both at scale: gateway for consumers, mesh for workloads.
3. **How is user identity carried east-west?**<br/>Propagated or exchanged tokens validated by each service, alongside mTLS for workload identity.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
