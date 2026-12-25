# Traffic Splitting

## 1. What is the concept?

Dividing requests for one route among several backends by weight or by attribute.

## 2. Why is it required?

Deploying and releasing are different acts. Splitting lets new code run in production while its exposure is controlled.

## 3. Business problem it solves

Release risk becomes proportional: a fault at 1% exposure affects 1% of customers and can be reversed in seconds.

## 4. Architecture and design

| Split by | Property | Use |
|---|---|---|
| Random weight | Users may alternate between versions | Stateless APIs |
| Hash of user or cookie | Stable per user | UI and multi-step flows |
| Header or claim | Explicit opt-in | Testers, beta partners |
| Mirror | Copy, response discarded | Comparing versions with real load |

Mirroring is dangerous for writes: the shadow must not send emails or move money.

## 5. How it works internally

Spring Cloud Gateway groups routes with the `Weight` predicate: `Weight=orders, 95` and `Weight=orders, 5` share a group, and a random number selects one. APISIX offers the `traffic-split` plugin; its documentation notes that ratios are approximate. Kong uses target weights in an upstream. Traefik uses weighted services defined through its file provider or Kubernetes resources.

At low volume, percentages mislead: 5% of 100 requests is 5, with wide variance.

## 6. Real-world enterprise example

A payments team mirrored authorisation traffic to a rewritten service with the acquirer stubbed, compared decisions for two weeks, and found 14 rounding differences before a single customer was affected.

## 7. Architecture diagram

```mermaid
flowchart LR
  C["Clients"] --> G{"Route: orders"}
  G -->|"header X-Beta: true"| V2["Order v2"]
  G -->|"95%"| V1["Order v1"]
  G -->|"5%"| V2
  G -.->|"mirror, response ignored"| V3["Order v3 shadow"]
```

## 8. Advantages and disadvantages

**Advantages**

- Small, reversible exposure
- Production evidence before full release

**Disadvantages**

- Two versions must work with one database schema
- Metrics must be separated by version

## 9. Design considerations

- Label metrics, logs and traces with the version.
- Choose stable assignment if users would notice switching.
- Apply expand-and-contract migrations so both versions work.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Random split for a multi-step journey | Users alternate between versions; hash on user |
| Splitting without version labels | You cannot tell which version fails |
| Mirroring writes to live systems | Duplicate side effects; stub dependencies |

## 11. When to use and when not to use

**Good fit**

- Risky changes and rewrites on a route with enough traffic

**Poor fit or caution**

- Very low traffic, where targeted testers tell you more
- Incompatible schema changes

## 12. Related practical labs

- [Lab 06 – Apache APISIX](../../labs/06-apisix-api-gateway/README.md)
- [Lab 09 – Canary and Blue-Green](../../labs/09-canary-and-blue-green/README.md)

## 13. Interview questions

1. **How do you keep a user on one version?**<br/>Hash a stable identifier or set a cookie.
2. **How much traffic does a canary need?**<br/>Enough to detect the error-rate change you care about; estimate the sample size.
3. **What must be true of the database?**<br/>Backward and forward compatible for the duration of the split.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
